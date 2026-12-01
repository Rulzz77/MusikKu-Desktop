package id.musikku.desktop.settings

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class DesktopPreferencesRepositoryTest {
    @Test fun returnsDefaultsWhenNoSettingsFileExists() {
        val directory = Files.createTempDirectory("musikku-preferences-default")
        try {
            assertEquals(DesktopPreferences(), DesktopPreferencesRepository(directory.resolve("preferences.json")).load())
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun persistsAllPreferencesAcrossRepositoryInstances() {
        val directory = Files.createTempDirectory("musikku-preferences-roundtrip")
        try {
            val file = directory.resolve("preferences.json")
            val expected = DesktopPreferences(0.42f, false, false, true)
            DesktopPreferencesRepository(file).save(expected)
            assertEquals(expected, DesktopPreferencesRepository(file).load())
            assertFalse(Files.exists(directory.resolve("preferences.json.tmp")))
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun rejectsInvalidVolumeAndUnsupportedSchema() {
        val directory = Files.createTempDirectory("musikku-preferences-invalid")
        try {
            val file = directory.resolve("preferences.json")
            assertFailsWith<IllegalArgumentException> {
                DesktopPreferencesRepository(file).save(DesktopPreferences(volume = 1.5f))
            }
            Files.writeString(file, """{"schemaVersion":77,"volume":0.4}""")
            assertFailsWith<IllegalArgumentException> { DesktopPreferencesRepository(file).load() }
        } finally { directory.toFile().deleteRecursively() }
    }

    @Test fun rejectsOutOfRangeVolumeFromDisk() {
        val directory = Files.createTempDirectory("musikku-preferences-volume")
        try {
            val file = directory.resolve("preferences.json")
            Files.writeString(file, """{"schemaVersion":1,"volume":-0.1}""")
            assertFailsWith<IllegalArgumentException> { DesktopPreferencesRepository(file).load() }
        } finally { directory.toFile().deleteRecursively() }
    }
}
