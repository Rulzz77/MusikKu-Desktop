package id.musikku.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopAudioOutputDeviceTest {
    @Test
    fun readsMpvDeviceIdsAndReadableDescriptions() {
        val properties = mapOf(
            "audio-device-list/0/name" to "wasapi/{0.0.0.00000000}.{a1b2}",
            "audio-device-list/0/description" to "USB DAC (USB Audio Device)",
            "audio-device-list/1/name" to "wasapi/{0.0.0.00000000}.{c3d4}",
            "audio-device-list/1/description" to "Speakers (Realtek Audio)",
        )

        val devices = DesktopAudioOutputDevice.read(properties::get)

        assertEquals(
            listOf(
                DesktopAudioOutputDevice.DEFAULT_ID,
                "wasapi/{0.0.0.00000000}.{a1b2}",
                "wasapi/{0.0.0.00000000}.{c3d4}",
            ),
            devices.map { it.id },
        )
        assertEquals("USB DAC (USB Audio Device)", devices[1].description)
        assertEquals("Speakers (Realtek Audio)", devices[2].displayName)
    }

    @Test
    fun insertsSystemDefaultEvenIfMpvDoesNotListIt() {
        val devices = DesktopAudioOutputDevice.read { path ->
            when (path) {
                "audio-device-list/0/name" -> "wasapi/{USB-DAC}"
                "audio-device-list/0/description" -> "USB DAC"
                else -> null
            }
        }

        assertEquals(DesktopAudioOutputDevice.DEFAULT_ID, devices.first().id)
        assertEquals("System default", devices.first().displayName)
    }

    @Test
    fun usesIdWhenDescriptionIsMissingAndStopsAtFirstGap() {
        val devices = DesktopAudioOutputDevice.read { path ->
            when (path) {
                "audio-device-list/0/name" -> "wasapi/{USB-DAC}"
                "audio-device-list/0/description" -> ""
                "audio-device-list/2/name" -> "wasapi/{later-device}"
                "audio-device-list/2/description" -> "Later device"
                else -> null
            }
        }

        assertEquals(2, devices.size)
        assertEquals("wasapi/{USB-DAC}", devices[1].description)
        assertTrue(devices.none { it.id == "wasapi/{later-device}" })
    }

    @Test
    fun normalizesDuplicateIdsWithoutChangingTheExactEndpointToken() {
        val devices = DesktopAudioOutputDevice.read { path ->
            when (path) {
                "audio-device-list/0/name" -> "wasapi/{USB-DAC}"
                "audio-device-list/0/description" -> "USB DAC"
                "audio-device-list/1/name" -> "wasapi/{USB-DAC}"
                "audio-device-list/1/description" -> "Duplicate label"
                else -> null
            }
        }

        assertEquals(2, devices.size)
        assertEquals("USB DAC", devices.last().description)
    }

    @Test
    fun defaultsToSystemOutputWhenNoNativeEndpointsAreReported() {
        val devices = DesktopAudioOutputDevice.read { null }

        assertEquals(1, devices.size)
        assertEquals(DesktopAudioOutputDevice.DEFAULT_ID, devices.single().id)
    }
    @Test
    fun supportsJsonFormattedMpvDeviceListsWhenIndexedPathsAreUnavailable() {
        val json = """[
            {"name":"wasapi/{USB-DAC}","description":"USB DAC"},
            {"name":"wasapi/{HDMI}","description":"HDMI Output"}
        ]""".trimIndent()

        val devices = DesktopAudioOutputDevice.read { path ->
            if (path == "audio-device-list") json else null
        }

        assertEquals(
            listOf(
                DesktopAudioOutputDevice.DEFAULT_ID,
                "wasapi/{USB-DAC}",
                "wasapi/{HDMI}",
            ),
            devices.map { it.id },
        )
    }

}
