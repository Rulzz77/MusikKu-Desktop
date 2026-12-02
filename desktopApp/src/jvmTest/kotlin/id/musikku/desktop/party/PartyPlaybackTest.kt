package id.musikku.desktop.party

import kotlin.test.Test
import kotlin.test.assertEquals

class PartyPlaybackTest {
    @Test
    fun advancesPlayheadFromServerAnchor() {
        val playback = PartyPlayback(
            track = PartyTrack(videoId = "track-1", durationMs = 90_000L),
            isPlaying = true,
            positionMs = 30_000L,
            anchorMs = 10_000L,
        )

        assertEquals(35_000L, playback.positionAt(serverNowMs = 15_000L))
    }

    @Test
    fun scheduledFutureAnchorDoesNotRunThePlayheadBackwards() {
        val playback = PartyPlayback(
            isPlaying = true,
            positionMs = 8_000L,
            anchorMs = 20_000L,
        )

        assertEquals(8_000L, playback.positionAt(serverNowMs = 19_000L))
    }

    @Test
    fun pausedPlaybackDoesNotAdvance() {
        val playback = PartyPlayback(
            isPlaying = false,
            positionMs = 12_345L,
            anchorMs = 1_000L,
        )

        assertEquals(12_345L, playback.positionAt(serverNowMs = 90_000L))
    }

    @Test
    fun playheadIsClampedToTrackDuration() {
        val playback = PartyPlayback(
            track = PartyTrack(videoId = "track-1", durationMs = 60_000L),
            isPlaying = true,
            positionMs = 58_000L,
            anchorMs = 10_000L,
        )

        assertEquals(60_000L, playback.positionAt(serverNowMs = 20_000L))
    }
}
