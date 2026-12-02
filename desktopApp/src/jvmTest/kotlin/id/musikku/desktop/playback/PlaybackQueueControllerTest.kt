package id.musikku.desktop.playback

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackQueueControllerTest {
    @Test
    fun enqueueRejectsDuplicateItemsAndKeepsFirstItemAsUpcoming() {
        val controller = PlaybackQueueController()
        val first = track("first")

        assertTrue(controller.enqueue(first))
        assertFalse(controller.enqueue(first))
        assertNull(controller.snapshot().current)
        assertEquals(listOf(first), controller.snapshot().upcoming)
    }

    @Test
    fun playMovesSelectedTrackToCurrentAndPreservesOtherUpcomingTracks() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        val third = track("third")
        controller.enqueue(first)
        controller.enqueue(second)
        controller.enqueue(third)

        assertEquals(second, controller.playAt(1))
        assertEquals(second, controller.snapshot().current)
        assertEquals(listOf(first, third), controller.snapshot().upcoming)
    }

    @Test
    fun nextAndPreviousMoveBetweenQueueAndHistory() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        val third = track("third")
        controller.play(first)
        controller.enqueue(second)
        controller.enqueue(third)

        assertEquals(second, controller.next(autoAdvance = false))
        assertEquals(first, controller.snapshot().history.last())
        assertEquals(first, controller.previous())
        assertEquals(first, controller.snapshot().current)
        assertEquals(second, controller.next(autoAdvance = false))
        assertEquals(second, controller.snapshot().current)
    }

    @Test
    fun shuffleSelectsAnUpcomingTrackWithoutDroppingTheOthers() {
        val controller = PlaybackQueueController(Random(3))
        val first = track("first")
        val second = track("second")
        val third = track("third")
        val fourth = track("fourth")
        controller.play(first)
        controller.enqueue(second)
        controller.enqueue(third)
        controller.enqueue(fourth)
        controller.toggleShuffle()

        val next = assertNotNull(controller.next(autoAdvance = false))
        assertTrue(next.id in setOf(second.id, third.id, fourth.id))
        assertEquals(2, controller.snapshot().upcoming.size)
        assertEquals(next, controller.snapshot().current)
    }

    @Test
    fun repeatOneOnlyRepeatsDuringAutomaticAdvance() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        controller.play(first)
        controller.enqueue(second)
        controller.cycleRepeatMode()
        controller.cycleRepeatMode()

        assertEquals(PlaybackRepeatMode.ONE, controller.snapshot().repeatMode)
        assertEquals(first, controller.next(autoAdvance = true))
        assertEquals(second, controller.next(autoAdvance = false))
    }

    @Test
    fun repeatAllRestartsFromPlaybackHistoryWhenQueueEnds() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        controller.play(first)
        controller.enqueue(second)
        controller.cycleRepeatMode()

        assertEquals(second, controller.next(autoAdvance = true))
        assertEquals(first, controller.next(autoAdvance = true))
        assertEquals(first, controller.snapshot().current)
    }

    @Test
    fun repeatAllRepeatsTheOnlyTrackInTheQueue() {
        val controller = PlaybackQueueController()
        val onlyTrack = track("only")
        controller.play(onlyTrack)
        controller.cycleRepeatMode()

        assertEquals(PlaybackRepeatMode.ALL, controller.snapshot().repeatMode)
        assertEquals(onlyTrack, controller.next(autoAdvance = true))
        assertEquals(onlyTrack, controller.snapshot().current)
        assertTrue(controller.snapshot().history.isEmpty())
    }

    @Test
    fun crossfadePreviewDoesNotMutateQueueAndReturnsDeterministicNextTrack() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        val third = track("third")
        controller.play(first)
        controller.enqueue(second)
        controller.enqueue(third)

        assertEquals(second, controller.nextForCrossfadePreview())
        assertEquals(first, controller.snapshot().current)
        assertEquals(listOf(second, third), controller.snapshot().upcoming)
        assertEquals(second, controller.advanceToCrossfadeItem(second.id))
        assertEquals(second, controller.snapshot().current)
    }

    @Test
    fun shuffledCrossfadeCommitsTheExactPreparedTrackAndKeepsOtherUpcomingItems() {
        val controller = PlaybackQueueController(Random(17))
        val first = track("first")
        val second = track("second")
        val third = track("third")
        val fourth = track("fourth")
        controller.play(first)
        controller.enqueue(second)
        controller.enqueue(third)
        controller.enqueue(fourth)
        controller.toggleShuffle()

        val prepared = assertNotNull(controller.nextForCrossfadePreview())
        assertTrue(prepared.id in setOf(second.id, third.id, fourth.id))
        assertEquals(first, controller.snapshot().current)
        assertEquals(setOf(second, third, fourth), controller.snapshot().upcoming.toSet())

        assertEquals(prepared, controller.advanceToCrossfadeItem(prepared.id))
        assertEquals(prepared, controller.snapshot().current)
        assertEquals(setOf(second, third, fourth) - prepared, controller.snapshot().upcoming.toSet())
    }

    @Test
    fun crossfadePreviewHonorsRepeatAllHistoryWithoutRepeatingCurrent() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        controller.play(first)
        controller.enqueue(second)
        controller.cycleRepeatMode()

        assertEquals(second, controller.advanceToCrossfadeItem(second.id))
        val preparedFromHistory = assertNotNull(controller.nextForCrossfadePreview())
        assertEquals(first, preparedFromHistory)
        assertEquals(first, controller.advanceToCrossfadeItem(preparedFromHistory.id))
        assertEquals(first, controller.snapshot().current)
    }

    @Test
    fun crossfadePreviewSkipsRepeatOneAndSingleTrackLoops() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        controller.play(first)
        controller.enqueue(second)
        controller.cycleRepeatMode()
        controller.cycleRepeatMode()
        assertEquals(PlaybackRepeatMode.ONE, controller.snapshot().repeatMode)
        assertNull(controller.nextForCrossfadePreview())

        val singleTrackController = PlaybackQueueController()
        singleTrackController.play(first)
        singleTrackController.cycleRepeatMode()
        assertEquals(PlaybackRepeatMode.ALL, singleTrackController.snapshot().repeatMode)
        assertNull(singleTrackController.nextForCrossfadePreview())
    }

    @Test
    fun savedLocalFileTrackConvertsToLocalPlaybackQueueItem() {
        val file = java.nio.file.Files.createTempFile("musikku-queue-local", ".flac").toFile()
        try {
            val saved = id.musikku.desktop.library.DesktopSavedTrack(
                localPath = file.canonicalPath,
                title = "Local Track",
                artist = "File lokal",
                durationText = null,
                addedAtEpochMillis = 1L,
            )

            val item = saved.toPlaybackQueueItem()

            assertEquals(PlaybackSource.LOCAL_FILE, item.source)
            assertEquals("Local Track", item.title)
            assertEquals(file.canonicalPath, item.sourceId)
        } finally {
            file.delete()
        }
    }

    @Test
    fun currentTrackCannotBeRemovedButUpcomingCanBeCleared() {
        val controller = PlaybackQueueController()
        val first = track("first")
        val second = track("second")
        val third = track("third")
        controller.play(first)
        controller.enqueue(second)
        controller.enqueue(third)

        assertFalse(controller.removeUpcoming(first.id))
        assertTrue(controller.removeUpcoming(second.id))
        controller.enqueue(second)
        controller.clearUpcoming()

        assertEquals(first, controller.snapshot().current)
        assertTrue(controller.snapshot().upcoming.isEmpty())
    }

    @Test
    fun manualNextAtEndDoesNotStopCurrentTrack() {
        val controller = PlaybackQueueController()
        val first = track("first")
        controller.play(first)

        assertNull(controller.next(autoAdvance = false))
        assertEquals(first, controller.snapshot().current)
    }

    private fun track(id: String) = PlaybackQueueItem(
        id = id,
        title = id,
        artist = "Artist",
        durationText = "3:00",
        source = PlaybackSource.YOUTUBE_MUSIC,
        sourceId = id,
    )
}
