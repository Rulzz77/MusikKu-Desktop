package id.musikku.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopEqualizerTest {
    @Test
    fun definesTenOctaveSpacedBandsFromSubBassToHighTreble() {
        assertEquals(10, DesktopEqualizer.BAND_COUNT)
        assertEquals(
            listOf(31.5f, 63f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f),
            DesktopEqualizer.FREQUENCIES_HZ,
        )
    }

    @Test
    fun validatesGainCountRangeAndFiniteValues() {
        assertEquals(
            DesktopEqualizer.FLAT_GAINS,
            DesktopEqualizer.validate(List(10) { 0f }),
        )
        assertFailsWith<IllegalArgumentException> {
            DesktopEqualizer.validate(List(9) { 0f })
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopEqualizer.validate(List(10) { 12.5f })
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopEqualizer.validate(List(10) { Float.NaN })
        }
        assertFailsWith<IllegalArgumentException> {
            DesktopEqualizer.validate(List(10) { Float.POSITIVE_INFINITY })
        }
    }

    @Test
    fun flatEqualizerDoesNotAddAnAudioFilter() {
        assertNull(DesktopEqualizer.filterArgument(DesktopEqualizer.FLAT_GAINS))
    }

    @Test
    fun buildsOneLabeledLavfiGraphAndSkipsFlatBands() {
        val gains = listOf(4f, 0f, -2.5f, 0f, 0f, 0f, 0f, 1.5f, 0f, 0f)
        val argument = DesktopEqualizer.filterArgument(gains)!!

        assertTrue(argument.startsWith("@musikku_eq:lavfi=["))
        assertEquals(
            "@musikku_eq:lavfi=[equalizer=f=31.5:t=o:w=1:g=4,equalizer=f=125:t=o:w=1:g=-2.5,equalizer=f=4000:t=o:w=1:g=1.5]",
            argument,
        )
    }

    @Test
    fun presetsHaveTenValidBandsAndDoNotMutateTheFlatPreset() {
        assertTrue(DesktopEqualizer.PRESETS.values.all { it.size == 10 })
        DesktopEqualizer.PRESETS.values.forEach { DesktopEqualizer.validate(it) }
        assertEquals(DesktopEqualizer.FLAT_GAINS, DesktopEqualizer.PRESETS.getValue("Flat"))
    }
}
