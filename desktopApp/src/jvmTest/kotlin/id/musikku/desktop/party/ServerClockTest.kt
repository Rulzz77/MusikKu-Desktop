package id.musikku.desktop.party

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerClockTest {
    private var localTimeMs = 1_000L
    private val clock = ServerClock { localTimeMs }

    @Test
    fun choosesTheRecentSampleWithLowestRoundTrip() {
        clock.record(sentAtLocalMs = 100L, serverMs = 1_100L, receivedAtLocalMs = 120L)
        clock.record(sentAtLocalMs = 130L, serverMs = 1_135L, receivedAtLocalMs = 140L)

        assertEquals(1_000L, clock.offsetMs)
        assertEquals(10L, clock.roundTripMs)
        assertEquals(2_000L, clock.serverNowMs())
    }

    @Test
    fun discardsOldSamplesWhenARecentSampleArrives() {
        clock.record(sentAtLocalMs = 100L, serverMs = 1_100L, receivedAtLocalMs = 120L)
        clock.record(sentAtLocalMs = 200_000L, serverMs = 202_050L, receivedAtLocalMs = 200_100L)

        assertEquals(2_000L, clock.offsetMs)
        assertEquals(100L, clock.roundTripMs)
    }

    @Test
    fun remainsUnsyncedUntilAClockSampleArrives() {
        assertFalse(clock.synced)
        assertNull(clock.serverNowMs())

        clock.record(sentAtLocalMs = 100L, serverMs = 1_100L, receivedAtLocalMs = 120L)

        assertTrue(clock.synced)
    }

    @Test
    fun resetClearsTheClockEstimate() {
        clock.record(sentAtLocalMs = 100L, serverMs = 1_100L, receivedAtLocalMs = 120L)
        clock.reset()

        assertFalse(clock.synced)
        assertNull(clock.offsetMs)
        assertEquals(0L, clock.roundTripMs)
    }
}
