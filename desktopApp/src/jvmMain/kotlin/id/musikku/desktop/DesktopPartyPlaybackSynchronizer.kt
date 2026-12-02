package id.musikku.desktop

import id.musikku.desktop.party.DesktopPartyClient
import id.musikku.desktop.party.DesktopPartyState
import id.musikku.desktop.party.PartyTrack
import id.musikku.desktop.playback.PlaybackQueueItem
import id.musikku.desktop.playback.PlaybackSource
import id.musikku.desktop.playback.YouTubeMusicStreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.isMediaLoaded

internal const val PARTY_SYNC_DRIFT_LIMIT_MS = 1_200L
private const val PARTY_STREAM_LOAD_TIMEOUT_MS = 30_000L
private const val PARTY_START_POLL_MS = 80L

internal fun partySyncRequiresSeek(driftMs: Long): Boolean =
    driftMs > PARTY_SYNC_DRIFT_LIMIT_MS || driftMs < -PARTY_SYNC_DRIFT_LIMIT_MS

internal fun partySyncMayStart(
    isPlaying: Boolean,
    clockSynced: Boolean,
    msUntilStart: Long,
): Boolean = isPlaying && clockSynced && msUntilStart <= 0L

internal fun partyTrackMatchesLocalItem(
    track: PartyTrack,
    item: PlaybackQueueItem?,
): Boolean =
    item != null &&
        item.source == PlaybackSource.YOUTUBE_MUSIC &&
        item.sourceId == track.videoId

internal fun partyTrackSyncKey(
    track: PartyTrack?,
    queueIndex: Int,
    startedBy: String?,
): String? = track?.let {
    "${it.videoId}|$queueIndex|${startedBy.orEmpty()}"
}

/**
 * Applies the server-anchored party playhead to this computer's local player.
 *
 * The party server never supplies an audio URL. Each device resolves the
 * shared YouTube Music video ID independently and prepares it paused before
 * applying the shared clock. This class deliberately leaves local playlists
 * and their queue controller untouched.
 */
internal class DesktopPartyPlaybackSynchronizer(
    private val scope: CoroutineScope,
    private val partyClient: DesktopPartyClient,
    private val audioEngine: DesktopAudioEngine,
    private val currentLocalTrack: () -> PlaybackQueueItem?,
    private val isLocalFileOverride: () -> Boolean = { false },
    private val onNotice: (String?) -> Unit = {},
) {
    private var partyCode: String? = null
    private var requestedTrackKey: String? = null
    private var activeTrackKey: String? = null
    private var activeTrackVideoId: String? = null
    private var lastObservedPlaybackSeq: Long? = null
    private var awaitingScheduledStart = false
    private var loadJob: Job? = null
    private var reconcileJob: Job? = null
    private val stateJob = scope.launch {
        partyClient.state.collect(::onPartyState)
    }

    private fun onPartyState(state: DesktopPartyState) {
        if (!state.inParty) {
            if (partyCode != null) {
                partyCode = null
                requestedTrackKey = null
                activeTrackKey = null
                activeTrackVideoId = null
                lastObservedPlaybackSeq = null
                awaitingScheduledStart = false
                loadJob?.cancel()
                loadJob = null
                reconcileJob?.cancel()
                reconcileJob = null
            }
            return
        }

        if (partyCode != state.code) {
            partyCode = state.code
            requestedTrackKey = null
            activeTrackKey = null
            activeTrackVideoId = null
            lastObservedPlaybackSeq = null
            awaitingScheduledStart = false
            loadJob?.cancel()
            loadJob = null
            reconcileJob?.cancel()
            reconcileJob = null
        }

        // Android treats device-local files as a separate playback context:
        // joining a room must not replace a file the user deliberately opened.
        // Do not even apply sequence-driven pauses to this private playback.
        if (isLocalFileOverride()) return

        // A new server sequence may represent a scheduled play/seek even when
        // the video ID and queue slot are unchanged. Pause at once, then wait
        // for the new server anchor after the clock is synchronized.
        val previousSeq = lastObservedPlaybackSeq
        lastObservedPlaybackSeq = state.playback.seq
        val sequenceChanged = previousSeq != null && previousSeq != state.playback.seq
        if (sequenceChanged && state.playback.isPlaying) {
            awaitingScheduledStart = true
            if (audioEngine.player.state.value.playWhenReady) audioEngine.player.pause()
        }

        val track = state.playback.track
        val key = partyTrackSyncKey(
            track = track,
            queueIndex = state.playback.queueIndex,
            startedBy = state.playback.startedBy,
        ) ?: return

        if (key != activeTrackKey && key != requestedTrackKey) {
            startTrackLoad(state, track!!, key, forcePosition = sequenceChanged)
            return
        }

        // Do not cancel a stream lookup just because a clock sample or heartbeat
        // arrived. The load path always reconciles against the freshest state
        // after the decoder is ready.
        if (key == activeTrackKey && loadJob?.isActive != true) {
            reconcileJob?.cancel()
            reconcileJob = scope.launch {
                reconcilePlayback(state.code, key, forcePosition = sequenceChanged)
            }
        }
    }

    private fun startTrackLoad(
        state: DesktopPartyState,
        track: PartyTrack,
        key: String,
        forcePosition: Boolean,
    ) {
        loadJob?.cancel()
        reconcileJob?.cancel()
        requestedTrackKey = key
        activeTrackKey = null
        awaitingScheduledStart = true
        // Stop any previous local/crossfade audio immediately. Otherwise a slow
        // stream lookup could leave the old song audible after the room advanced.
        audioEngine.abortCrossfade()
        if (audioEngine.player.state.value.playWhenReady) {
            audioEngine.player.pause()
        }
        loadJob = scope.launch {
            try {
                val matchingLocalItem = currentLocalTrack()
                val playerAlreadyLoaded = audioEngine.player.state.value.isMediaLoaded
                val samePartyTrackAlreadyLoaded =
                    activeTrackVideoId == track.videoId && playerAlreadyLoaded
                val canReuseCurrentAudio =
                    samePartyTrackAlreadyLoaded ||
                        (partyTrackMatchesLocalItem(track, matchingLocalItem) && playerAlreadyLoaded)

                if (!canReuseCurrentAudio) {
                    var lastFailure: Exception? = null
                    for (attempt in 0..1) {
                        try {
                            val stream = YouTubeMusicStreamResolver.resolve(track.videoId)
                            audioEngine.openRemoteStream(
                                url = stream.url,
                                headers = stream.headers,
                                playWhenReady = false,
                            )
                            lastFailure = null
                            break
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            lastFailure = failure
                            YouTubeMusicStreamResolver.invalidate(track.videoId)
                        }
                    }
                    lastFailure?.let { throw it }

                    val readyState = withTimeout(PARTY_STREAM_LOAD_TIMEOUT_MS) {
                        audioEngine.player.state.first { playerState ->
                            playerState.isMediaLoaded || playerState.mediaStatus is MediaStatus.Error
                        }
                    }
                    if (readyState.mediaStatus is MediaStatus.Error) {
                        throw IllegalStateException("Audio room tidak dapat dimuat di perangkat ini.")
                    }
                }

                if (partyClient.state.value.code != state.code) return@launch
                if (requestedTrackKey != key) return@launch

                activeTrackKey = key
                activeTrackVideoId = track.videoId
                requestedTrackKey = null
                val latestSequence = partyClient.state.value.playback.seq
                reconcilePlayback(
                    state.code,
                    key,
                    forcePosition = forcePosition ||
                        latestSequence != state.playback.seq ||
                        !partyTrackMatchesLocalItem(track, matchingLocalItem) ||
                        samePartyTrackAlreadyLoaded,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (requestedTrackKey == key) requestedTrackKey = null
                onNotice(failure.message ?: "Lagu dari room tidak dapat diputar di perangkat ini.")
            }
        }
    }

    private suspend fun reconcilePlayback(
        expectedCode: String?,
        expectedTrackKey: String,
        forcePosition: Boolean,
    ) {
        val latest = partyClient.state.value
        if (expectedCode == null || latest.code != expectedCode) return
        if (!latest.inParty) return

        val playback = latest.playback
        val trackKey = partyTrackSyncKey(
            track = playback.track,
            queueIndex = playback.queueIndex,
            startedBy = playback.startedBy,
        )
        if (trackKey != expectedTrackKey || activeTrackKey != expectedTrackKey) return

        val player = audioEngine.player
        if (!player.state.value.isMediaLoaded) return

        // A pause is authoritative even while the socket is resampling its
        // clock. The position is only sought after the first trustworthy pong.
        if (!playback.isPlaying) {
            awaitingScheduledStart = false
            if (player.state.value.playWhenReady) player.pause()
            if (latest.clockSynced) {
                val target = partyClient.partyPositionMs() ?: return
                val current = player.currentPositionMillis.value
                if (forcePosition || partySyncRequiresSeek(target - current)) {
                    audioEngine.seekTo(target)
                }
            }
            return
        }

        // A playing snapshot may have an old anchor. Never seek to that guess;
        // the first ping/pong turns it into a position on this device's clock.
        if (!latest.clockSynced) {
            if (awaitingScheduledStart && player.state.value.playWhenReady) player.pause()
            return
        }

        val target = partyClient.partyPositionMs() ?: return
        val current = player.currentPositionMillis.value
        if (forcePosition || partySyncRequiresSeek(target - current)) {
            audioEngine.seekTo(target)
        }

        if (awaitingScheduledStart || !player.state.value.playWhenReady) {
            if (player.state.value.playWhenReady) player.pause()
            // The server schedules resumes slightly ahead. Keep this device
            // paused until that shared instant rather than starting on packet arrival.
            while (true) {
                val newest = partyClient.state.value
                if (newest.code != expectedCode) return
                val newestKey = partyTrackSyncKey(
                    newest.playback.track,
                    newest.playback.queueIndex,
                    newest.playback.startedBy,
                )
                if (newestKey != expectedTrackKey || !newest.playback.isPlaying) return
                if (!newest.clockSynced) return

                val remaining = partyClient.msUntilStart()
                if (partySyncMayStart(
                        isPlaying = newest.playback.isPlaying,
                        clockSynced = newest.clockSynced,
                        msUntilStart = remaining,
                    )
                ) break
                delay(remaining.coerceAtMost(PARTY_START_POLL_MS))
            }

            val finalState = partyClient.state.value
            if (finalState.code != expectedCode || !finalState.playback.isPlaying || !finalState.clockSynced) return
            val finalKey = partyTrackSyncKey(
                finalState.playback.track,
                finalState.playback.queueIndex,
                finalState.playback.startedBy,
            )
            if (finalKey != expectedTrackKey) return
            player.play()
            awaitingScheduledStart = false
        }
    }

    fun refresh() {
        onPartyState(partyClient.state.value)
    }

    fun close() {
        stateJob.cancel()
        loadJob?.cancel()
        reconcileJob?.cancel()
        loadJob = null
        reconcileJob = null
        requestedTrackKey = null
        activeTrackKey = null
        activeTrackVideoId = null
        lastObservedPlaybackSeq = null
        awaitingScheduledStart = false
        partyCode = null
    }
}
