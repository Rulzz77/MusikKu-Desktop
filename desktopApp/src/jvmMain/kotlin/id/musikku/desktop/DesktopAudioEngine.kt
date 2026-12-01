package id.musikku.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.compose.rememberMediampPlayer
import org.openani.mediamp.features.AudioLevelController
import org.openani.mediamp.playUri
import org.openani.mediamp.source.UriMediaData
import org.openani.mediamp.togglePlayWhenReady
import java.io.File

/**
 * Windows playback adapter. The UI depends on this small surface rather than
 * on MPV implementation details, so the transport can be replaced later
 * without rewriting the player screens.
 */
internal class DesktopAudioEngine(
    val player: MediampPlayer,
) {
    val audioLevel: AudioLevelController? = player.features[AudioLevelController]

    suspend fun openLocalFile(file: File) {
        require(file.isFile) { "File audio tidak ditemukan." }
        require(file.canRead()) { "File audio tidak dapat dibaca." }
        player.playUri(file.toURI().toString(), playWhenReady = true)
    }

    suspend fun openRemoteStream(url: String, headers: Map<String, String>) {
        require(url.startsWith("https://")) { "Stream audio harus menggunakan HTTPS." }
        require(url.length <= 16_384) { "Alamat stream terlalu panjang." }
        require(headers.size <= 24) { "Header stream tidak valid." }
        player.setMediaData(
            UriMediaData(url, headers),
            playWhenReady = true,
        )
    }

    fun togglePlayback() = player.togglePlayWhenReady()

    fun seekTo(positionMillis: Long) = player.seekTo(positionMillis.coerceAtLeast(0L))

    fun setVolume(volume: Float) {
        audioLevel?.setVolume(volume.coerceIn(0f, audioLevel.maxVolume))
    }

    fun stop() = player.stopPlayback()
}

@Composable
internal fun rememberDesktopAudioEngine(): DesktopAudioEngine {
    val player = rememberMediampPlayer()
    return remember(player) { DesktopAudioEngine(player) }
}
