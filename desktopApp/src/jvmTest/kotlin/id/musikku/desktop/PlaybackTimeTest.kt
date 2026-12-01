package id.musikku.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackTimeTest {
    @Test
    fun formatsZeroAndNegativePositions() {
        assertEquals("0:00", formatPlaybackTime(0L))
        assertEquals("0:00", formatPlaybackTime(-5_000L))
    }

    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("3:07", formatPlaybackTime(187_000L))
        assertEquals("61:01", formatPlaybackTime(3_661_000L - 60_000L))
    }

    @Test
    fun formatsHoursWhenNeeded() {
        assertEquals("1:00:00", formatPlaybackTime(3_600_000L))
        assertEquals("1:01:01", formatPlaybackTime(3_661_000L))
    }
}
