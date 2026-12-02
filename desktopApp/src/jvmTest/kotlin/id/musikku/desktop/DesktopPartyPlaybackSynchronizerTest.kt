package id.musikku.desktop

import id.musikku.desktop.party.PartyTrack
import id.musikku.desktop.playback.PlaybackQueueItem
import id.musikku.desktop.playback.PlaybackSource
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPartyPlaybackSynchronizerTest {
    @Test
    fun driftCorrectionIgnoresSmallClockNoise() {
        assertFalse(partySyncRequiresSeek(1_199L))
        assertFalse(partySyncRequiresSeek(-1_200L))
        assertTrue(partySyncRequiresSeek(1_201L))
        assertTrue(partySyncRequiresSeek(-1_201L))
    }

    @Test
    fun partyTrackCanReuseOnlyMatchingYoutubeMusicQueueItem() {
        val partyTrack = PartyTrack(videoId = "video-123")
        val matching = PlaybackQueueItem(
            id = "youtube:video-123",
            title = "Example",
            artist = "Artist",
            durationText = null,
            source = PlaybackSource.YOUTUBE_MUSIC,
            sourceId = "video-123",
        )
        val differentVideo = matching.copy(sourceId = "another-video")
        val localFile = matching.copy(
            id = "file:example",
            source = PlaybackSource.LOCAL_FILE,
            sourceId = "C:/Music/example.mp3",
        )

        assertTrue(partyTrackMatchesLocalItem(partyTrack, matching))
        assertFalse(partyTrackMatchesLocalItem(partyTrack, differentVideo))
        assertFalse(partyTrackMatchesLocalItem(partyTrack, localFile))
        assertFalse(partyTrackMatchesLocalItem(partyTrack, null))
    }

    @Test
    fun repeatedTrackOccurrenceHasDifferentSyncKey() {
        val track = PartyTrack(videoId = "video-123")
        val first = partyTrackSyncKey(track, queueIndex = 1, startedBy = "host")
        val repeated = partyTrackSyncKey(track, queueIndex = 4, startedBy = "host")
        val firstByAnotherMember = partyTrackSyncKey(track, queueIndex = 1, startedBy = "member-2")

        assertTrue(first != repeated)
        assertTrue(first != firstByAnotherMember)
    }

    @Test
    fun scheduledResumeIsNotAllowedBeforeClockSyncOrSharedStart() {
        assertFalse(partySyncMayStart(isPlaying = true, clockSynced = false, msUntilStart = 0L))
        assertFalse(partySyncMayStart(isPlaying = true, clockSynced = true, msUntilStart = 250L))
        assertFalse(partySyncMayStart(isPlaying = false, clockSynced = true, msUntilStart = 0L))
        assertTrue(partySyncMayStart(isPlaying = true, clockSynced = true, msUntilStart = 0L))
    }
}
