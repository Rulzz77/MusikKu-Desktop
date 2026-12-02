package id.musikku.desktop.settings

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class DesktopSettingsRepositoryTest {
    @Test
    fun newInstallUsesSafeDefaultPreferences() {
        val directory = Files.createTempDirectory("musikku-settings-defaults")
        try {
            val repository = DesktopSettingsRepository(directory.resolve("settings.json"))

            assertEquals(DesktopSettings(), repository.load())
            assertFalse(Files.exists(directory.resolve("settings.json")))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun savesAndRestoresAllSupportedPreferences() {
        val directory = Files.createTempDirectory("musikku-settings-roundtrip")
        try {
            val file = directory.resolve("settings.json")
            val repository = DesktopSettingsRepository(file)
            val expected = DesktopSettings(
                preferredVolume = 0.42f,
                startDestination = "Library",
                autoPlayNext = false,
                theme = DesktopSettings.LIGHT_THEME,
                language = DesktopSettings.ENGLISH_LANGUAGE,
            )

            repository.save(expected)

            assertEquals(expected, DesktopSettingsRepository(file).load())
            assertFalse(Files.exists(directory.resolve("settings.json.tmp")))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsInvalidVolumeAndUnsupportedStartPageWhenSaving() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-invalid").resolve("settings.json"),
        )

        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(preferredVolume = Float.NaN))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(preferredVolume = 1.1f))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(startDestination = "Spotify"))
        }
    }

    @Test
    fun loadsOlderSettingsWithoutThemeAsDark() {
        val directory = Files.createTempDirectory("musikku-settings-legacy")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Search","autoPlayNext":false}""",
            )

            assertEquals(
                DesktopSettings(
                    preferredVolume = 0.7f,
                    startDestination = "Search",
                    autoPlayNext = false,
                    theme = DesktopSettings.DARK_THEME,
                ),
                DesktopSettingsRepository(file).load(),
            )
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsupportedThemeWhenSaving() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-theme").resolve("settings.json"),
        )
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(theme = "Purple"))
        }
    }

    @Test
    fun rejectsUnsupportedLanguageWhenSaving() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-language").resolve("settings.json"),
        )
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(language = "fr"))
        }
    }

    @Test
    fun loadsExistingSettingsWithoutLanguageAsIndonesian() {
        val directory = Files.createTempDirectory("musikku-settings-legacy-language")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Search","autoPlayNext":false,"theme":"Light"}""",
            )

            assertEquals(
                DesktopSettings(
                    preferredVolume = 0.7f,
                    startDestination = "Search",
                    autoPlayNext = false,
                    theme = DesktopSettings.LIGHT_THEME,
                    language = DesktopSettings.INDONESIAN_LANGUAGE,
                ),
                DesktopSettingsRepository(file).load(),
            )
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsUnsupportedSchemaInsteadOfSilentlyResettingPreferences() {
        val directory = Files.createTempDirectory("musikku-settings-schema")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":99,"preferredVolume":1.0,"startDestination":"Home","autoPlayNext":true}""",
            )

            assertFailsWith<IllegalArgumentException> {
                DesktopSettingsRepository(file).load()
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
