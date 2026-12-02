package id.musikku.desktop.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopAutoMixMathTest {
    @Test
    fun startsCrossfadeOnlyWhenTrackHasRoomForTheSelectedDuration() {
        assertEquals(174_000L, DesktopAutoMixMath.startPositionMillis(180_000L, 6))
        assertNull(DesktopAutoMixMath.startPositionMillis(5_000L, 6))
        assertNull(DesktopAutoMixMath.startPositionMillis(180_000L, 0))
        assertNull(DesktopAutoMixMath.startPositionMillis(180_000L, 13))
    }

    @Test
    fun mapsPositionToBoundedCrossfadeProgress() {
        assertEquals(0f, DesktopAutoMixMath.progress(173_000L, 180_000L, 6))
        assertEquals(0f, DesktopAutoMixMath.progress(174_000L, 180_000L, 6))
        assertEquals(0.5f, DesktopAutoMixMath.progress(177_000L, 180_000L, 6))
        assertEquals(1f, DesktopAutoMixMath.progress(180_000L, 180_000L, 6))
        assertEquals(0f, DesktopAutoMixMath.progress(10_000L, 0L, 6))
    }

    @Test
    fun equalPowerGainsAreBalancedAtTheMidpoint() {
        val midpoint = DesktopAutoMixMath.gains(0.5f)
        assertEquals(midpoint.outgoing, midpoint.incoming, 0.0001f)
        assertEquals(0.7071f, midpoint.outgoing, 0.001f)
    }

    @Test
    fun crossfadeGainsHaveCorrectEndpoints() {
        val start = DesktopAutoMixMath.gains(0f)
        val end = DesktopAutoMixMath.gains(1f)
        assertEquals(1f, start.outgoing, 0.0001f)
        assertEquals(0f, start.incoming, 0.0001f)
        assertEquals(0f, end.outgoing, 0.0001f)
        assertEquals(1f, end.incoming, 0.0001f)
    }

    @Test
    fun gainCalculationClampsOutOfRangeProgress() {
        assertEquals(DesktopAutoMixMath.gains(0f), DesktopAutoMixMath.gains(-1f))
        assertEquals(DesktopAutoMixMath.gains(1f), DesktopAutoMixMath.gains(2f))
    }
}
