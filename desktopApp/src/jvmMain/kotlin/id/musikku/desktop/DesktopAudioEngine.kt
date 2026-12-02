package id.musikku.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.compose.rememberMediampPlayer
import org.openani.mediamp.features.AudioLevelController
import org.openani.mediamp.mpv.MPVHandle
import org.openani.mediamp.playUri
import org.openani.mediamp.source.UriMediaData
import org.openani.mediamp.togglePlayWhenReady
import id.musikku.desktop.playback.DesktopAutoMixMath
import java.io.File

/**
 * Windows playback adapter with an optional second player for gapless crossfade.
 *
 * The active player is observable by Compose and can be swapped with the prepared
 * player after the incoming track reaches full gain. The standby MPV is kept idle
 * unless AutoMix prepares the next item.
 */
@Stable
internal class DesktopAudioEngine(
    initialPlayer: MediampPlayer,
    initialStandbyPlayer: MediampPlayer,
) {
    private val activePlayerState = mutableStateOf(initialPlayer)
    private val standbyPlayerState = mutableStateOf(initialStandbyPlayer)

    var player: MediampPlayer
        get() = activePlayerState.value
        private set(value) {
            activePlayerState.value = value
        }

    private var standbyPlayer: MediampPlayer
        get() = standbyPlayerState.value
        set(value) {
            standbyPlayerState.value = value
        }

    private var preferredVolume = 1f
    private var crossfadeProgress = 0f
    private var crossfadeActive by mutableStateOf(false)
    private var appliedEqualizerEnabled = false
    private var appliedEqualizerBands = DesktopEqualizer.FLAT_GAINS

    val audioLevel: AudioLevelController?
        get() = player.features[AudioLevelController]

    val canCrossfade: Boolean
        get() = player.features[AudioLevelController] != null &&
            standbyPlayer.features[AudioLevelController] != null

    /**
     * Read the real MPV endpoint IDs rather than Java Sound mixer labels. These
     * IDs are the values MPV requires for WASAPI/Windows audio output routing.
     */
    fun availableAudioOutputDevices(): List<DesktopAudioOutputDevice> {
        val handle = player.impl as? MPVHandle
            ?: error("Backend audio Desktop tidak menyediakan kontrol perangkat MPV.")
        return DesktopAudioOutputDevice.read(handle::getPropertyString)
    }

    fun selectedAudioOutputDevice(): String =
        (player.impl as? MPVHandle)?.getPropertyString("audio-device")
            ?.takeIf(String::isNotBlank)
            ?: DesktopAudioOutputDevice.DEFAULT_ID

    /**
     * Update only the labelled MusikKu EQ filter; other MPV audio filters stay
     * intact. Both players are updated so AutoMix swaps never lose the curve.
     * If one player rejects the change, restore the previous curve on both.
     */
    fun setEqualizer(enabled: Boolean, gains: List<Float>) {
        val normalized = DesktopEqualizer.validate(gains)
        val nextEnabled = enabled && normalized.any { it != 0f }
        val nextArgument = if (nextEnabled) DesktopEqualizer.filterArgument(normalized) else null
        val previousEnabled = appliedEqualizerEnabled
        val previousGains = appliedEqualizerBands

        if (crossfadeActive) abortCrossfade()

        val handles = listOf(player, standbyPlayer)
            .map { mediampPlayer ->
                mediampPlayer.impl as? MPVHandle
                    ?: error("Backend audio Desktop tidak menyediakan kontrol equalizer MPV.")
            }
            .distinct()

        try {
            handles.forEach { handle ->
                applyEqualizerFilter(handle, nextArgument)
            }
            appliedEqualizerEnabled = nextEnabled
            appliedEqualizerBands = normalized
        } catch (failure: Exception) {
            val previousArgument = if (previousEnabled) {
                DesktopEqualizer.filterArgument(previousGains)
            } else {
                null
            }
            handles.forEach { handle ->
                runCatching { applyEqualizerFilter(handle, previousArgument) }
            }
            throw IllegalStateException(
                "Equalizer tidak dapat diterapkan ke kedua pemutar.",
                failure,
            )
        }
    }

    private fun applyEqualizerFilter(handle: MPVHandle, filterArgument: String?) {
        // A missing label is normal on first launch. MPV returns false when
        // there is nothing to remove, so only the add operation is mandatory.
        handle.command("af", "remove", DesktopEqualizer.FILTER_LABEL)
        if (filterArgument != null) {
            check(handle.command("af", "add", filterArgument)) {
                "MPV menolak filter equalizer."
            }
        }
    }

    /**
     * Apply the same endpoint to both MPV instances so a prepared AutoMix
     * standby track cannot unexpectedly crossfade to the old output device.
     * Roll back already-updated players if either MPV rejects the change.
     */
    fun setAudioOutputDevice(deviceId: String) {
        require(deviceId.isNotBlank() && deviceId.length <= 4_096) {
            "Identitas perangkat audio tidak valid."
        }
        val available = availableAudioOutputDevices()
        require(available.any { it.id == deviceId }) {
            "Perangkat audio yang dipilih tidak lagi tersedia. Muat ulang daftar perangkat."
        }

        // Changing the endpoint while the second player is fading in can split
        // the outgoing/incoming audio across different Windows devices.
        if (crossfadeActive) abortCrossfade()

        val handles = listOf(player, standbyPlayer)
            .map { mediampPlayer ->
                mediampPlayer.impl as? MPVHandle
                    ?: error("Backend audio Desktop tidak menyediakan kontrol perangkat MPV.")
            }
            .distinct()
        val previous = handles.map { it.getPropertyString("audio-device") ?: DesktopAudioOutputDevice.DEFAULT_ID }
        var applied = 0
        try {
            handles.forEach { handle ->
                check(handle.setPropertyString("audio-device", deviceId)) {
                    "MPV menolak perangkat output audio yang dipilih."
                }
                applied++
            }
        } catch (failure: Exception) {
            for (index in 0 until applied) {
                runCatching { handles[index].setPropertyString("audio-device", previous[index]) }
            }
            throw IllegalStateException(
                "Perangkat audio tidak dapat diterapkan pada kedua pemutar.",
                failure,
            )
        }
    }

    val isCrossfading: Boolean
        get() = crossfadeActive

    val standbyReady: Boolean
        get() = standbyPlayer.state.value.mediaStatus == MediaStatus.Ready

    val standbyFailed: Boolean
        get() = standbyPlayer.state.value.mediaStatus is MediaStatus.Error

    val standbyDurationMillis: Long?
        get() = standbyPlayer.mediaProperties.value?.durationMillis

    suspend fun openLocalFile(file: File) {
        abortCrossfade()
        require(file.isFile) { "File audio tidak ditemukan." }
        require(file.canRead()) { "File audio tidak dapat dibaca." }
        player.playUri(file.toURI().toString(), playWhenReady = true)
    }

    suspend fun openRemoteStream(
        url: String,
        headers: Map<String, String>,
        playWhenReady: Boolean = true,
    ) {
        abortCrossfade()
        require(url.startsWith("https://")) { "Stream audio harus menggunakan HTTPS." }
        require(url.length <= 16_384) { "Alamat stream terlalu panjang." }
        require(headers.size <= 24) { "Header stream tidak valid." }
        player.setMediaData(
            UriMediaData(url, headers),
            playWhenReady = playWhenReady,
        )
    }

    suspend fun prepareStandbyLocalFile(file: File) {
        require(file.isFile && file.canRead()) { "File audio berikutnya tidak dapat dibaca." }
        cancelPreparedStandby()
        standbyPlayer.setMediaData(
            UriMediaData(file.toURI().toString(), emptyMap()),
            playWhenReady = false,
        )
        setStandbyVolume(0f)
    }

    suspend fun prepareStandbyRemoteStream(url: String, headers: Map<String, String>) {
        require(url.startsWith("https://")) { "Stream audio harus menggunakan HTTPS." }
        require(url.length <= 16_384 && headers.size <= 24) { "Alamat atau header stream tidak valid." }
        cancelPreparedStandby()
        standbyPlayer.setMediaData(
            UriMediaData(url, headers),
            playWhenReady = false,
        )
        setStandbyVolume(0f)
    }

    fun beginCrossfade(): Boolean {
        if (!canCrossfade || !standbyReady || standbyFailed || crossfadeActive) return false
        crossfadeActive = true
        crossfadeProgress = 0f
        applyVolumes()
        standbyPlayer.play()
        return true
    }

    fun updateCrossfade(progress: Float) {
        if (!crossfadeActive) return
        crossfadeProgress = progress.coerceIn(0f, 1f)
        applyVolumes()
    }

    fun setCrossfadePlayback(playing: Boolean) {
        if (!crossfadeActive) return
        if (playing) {
            if (!standbyPlayer.state.value.playWhenReady) standbyPlayer.play()
        } else {
            if (standbyPlayer.state.value.playWhenReady) standbyPlayer.pause()
        }
    }

    fun completeCrossfade(): Boolean {
        if (!crossfadeActive || standbyFailed || !standbyReady) return false
        val outgoingPlayer = player
        player = standbyPlayer
        standbyPlayer = outgoingPlayer
        crossfadeActive = false
        crossfadeProgress = 0f
        standbyPlayer.stopPlayback()
        applyVolumes()
        return true
    }

    fun abortCrossfade() {
        crossfadeActive = false
        crossfadeProgress = 0f
        standbyPlayer.pause()
        standbyPlayer.stopPlayback()
        applyVolumes()
    }

    fun cancelPreparedStandby() {
        if (crossfadeActive) {
            abortCrossfade()
        } else {
            standbyPlayer.pause()
            standbyPlayer.stopPlayback()
            setStandbyVolume(0f)
        }
    }

    fun togglePlayback() {
        if (crossfadeActive) {
            if (player.state.value.playWhenReady) {
                player.pause()
                standbyPlayer.pause()
            } else {
                player.play()
                standbyPlayer.play()
            }
        } else {
            player.togglePlayWhenReady()
        }
    }

    fun seekTo(positionMillis: Long) {
        if (crossfadeActive) abortCrossfade()
        player.seekTo(positionMillis.coerceAtLeast(0L))
    }

    fun setVolume(volume: Float) {
        preferredVolume = volume.coerceIn(0f, player.features[AudioLevelController]?.maxVolume ?: 1f)
        applyVolumes()
    }

    fun stop() {
        abortCrossfade()
        player.stopPlayback()
        standbyPlayer.stopPlayback()
    }

    private fun setStandbyVolume(volume: Float) {
        standbyPlayer.features[AudioLevelController]?.let { controller ->
            controller.setVolume(volume.coerceIn(0f, controller.maxVolume))
        }
    }

    private fun applyVolumes() {
        if (crossfadeActive) {
            val gains = DesktopAutoMixMath.gains(crossfadeProgress)
            player.features[AudioLevelController]?.let { controller ->
                controller.setVolume((preferredVolume * gains.outgoing).coerceIn(0f, controller.maxVolume))
            }
            standbyPlayer.features[AudioLevelController]?.let { controller ->
                controller.setVolume((preferredVolume * gains.incoming).coerceIn(0f, controller.maxVolume))
            }
        } else {
            player.features[AudioLevelController]?.let { controller ->
                controller.setVolume(preferredVolume.coerceIn(0f, controller.maxVolume))
            }
            setStandbyVolume(0f)
        }
    }
}

@Composable
internal fun rememberDesktopAudioEngine(): DesktopAudioEngine {
    val player = rememberMediampPlayer()
    val standbyPlayer = rememberMediampPlayer()
    return remember(player, standbyPlayer) { DesktopAudioEngine(player, standbyPlayer) }
}
