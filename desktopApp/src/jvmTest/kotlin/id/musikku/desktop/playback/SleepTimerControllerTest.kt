package id.musikku.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepTimerControllerTest {
    private class FakeClock(var now: Long = 1_000L) {
        fun advance(millis: Long) { now += millis }
    }

    @Test
    fun startUsesMonotonicDeadlineAndReportsRemainingTime() {
        val clock = FakeClock()
        val timer = SleepTimerController { clock.now }

        timer.start(15)

        assertEquals(15 * 60_000L, timer.remainingMs())
        assertEquals(15, timer.snapshot().minutes)
        assertTrue(timer.snapshot().isRunning)

        clock.advance(30_000L)
        assertEquals(14 * 60_000L + 30_000L, timer.remainingMs())
    }

    @Test
    fun countdownExpiresAtZeroAndDoesNotBecomeNegative() {
        val clock = FakeClock()
        val timer = SleepTimerController { clock.now }
        timer.start(5)

        clock.advance(5 * 60_000L + 10_000L)

        assertEquals(0L, timer.remainingMs())
        assertTrue(timer.snapshot().isRunning)
    }

    @Test
    fun afterTrackHasNoDeadlineAndCanBeCancelled() {
        val timer = SleepTimerController { 1_000L }
        timer.startAfterTrack()

        assertTrue(timer.snapshot().afterTrack)
        assertTrue(timer.snapshot().isRunning)
        assertNull(timer.remainingMs())

        timer.cancel()
        assertFalse(timer.snapshot().isRunning)
        assertNull(timer.snapshot().minutes)
    }

    @Test
    fun presetsAndCustomDurationsAreBoundedToFiveMinuteSteps() {
        val timer = SleepTimerController { 0L }
        assertEquals(5, timer.minutesAt(-0.5f))
        assertEquals(720, timer.minutesAt(1.5f))
        for (minutes in 5..720 step 5) {
            assertEquals(minutes, timer.minutesAt(timer.fractionOf(minutes)))
        }
    }

    @Test
    fun rejectsZeroNegativeOutOfRangeAndNonFiveMinuteDurations() {
        val timer = SleepTimerController { 0L }
        listOf(0, -5, 3, 721, 725).forEach { minutes ->
            kotlin.test.assertFailsWith<IllegalArgumentException> { timer.start(minutes) }
        }
    }

    @Test
    fun fadeOutIsLinearDuringFinalThirtySeconds() {
        assertEquals(1f, SleepTimerController.calculateFadeVolume(45_000L), 0.001f)
        assertEquals(1f, SleepTimerController.calculateFadeVolume(30_000L), 0.001f)
        assertEquals(0.5f, SleepTimerController.calculateFadeVolume(15_000L), 0.001f)
        assertEquals(0f, SleepTimerController.calculateFadeVolume(0L), 0.001f)
        assertEquals(0f, SleepTimerController.calculateFadeVolume(-1L), 0.001f)
        assertEquals(1f, SleepTimerController.calculateFadeVolume(10_000L, fadeEnabled = false), 0.001f)
    }
}
