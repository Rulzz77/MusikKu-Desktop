package id.musikku.desktop.settings

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import id.musikku.desktop.DesktopAudioOutputDevice
import id.musikku.desktop.DesktopEqualizer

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
                autoMixEnabled = true,
                crossfadeSeconds = 9,
                audioOutputDevice = "wasapi/{0.0.0.00000000}.{a1b2}",
                equalizerEnabled = true,
                equalizerBands = listOf(4f, 2f, 1f, 0f, -1f, -2f, -1f, 0f, 2f, 3f),
                reduceMotion = true,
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
    fun rejectsCrossfadeDurationsOutsideTheSupportedRange() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-crossfade").resolve("settings.json"),
        )
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(crossfadeSeconds = 2))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(crossfadeSeconds = 13))
        }
    }

    @Test
    fun legacySettingsKeepAutoMixDisabledByDefault() {
        val directory = Files.createTempDirectory("musikku-settings-legacy-automix")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Search","autoPlayNext":true,"theme":"Dark","language":"id"}""",
            )
            val loaded = DesktopSettingsRepository(file).load()
            assertEquals(false, loaded.autoMixEnabled)
            assertEquals(6, loaded.crossfadeSeconds)
        } finally {
            directory.toFile().deleteRecursively()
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
    fun rejectsInvalidAudioOutputDeviceIdsWhenSaving() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-audio-output").resolve("settings.json"),
        )

        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(audioOutputDevice = ""))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(
                DesktopSettings(audioOutputDevice = "x".repeat(DesktopSettings.MAX_AUDIO_OUTPUT_DEVICE_ID_LENGTH + 1)),
            )
        }
    }

    @Test
    fun legacySettingsUseSystemDefaultAudioOutput() {
        val directory = Files.createTempDirectory("musikku-settings-legacy-audio")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Home","autoPlayNext":true}""",
            )

            assertEquals(
                DesktopAudioOutputDevice.DEFAULT_ID,
                DesktopSettingsRepository(file).load().audioOutputDevice,
            )
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun rejectsInvalidEqualizerBandCountAndGainValues() {
        val repository = DesktopSettingsRepository(
            Files.createTempDirectory("musikku-settings-invalid-equalizer").resolve("settings.json"),
        )

        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(equalizerBands = List(9) { 0f }))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(equalizerBands = List(10) { 12.5f }))
        }
        assertFailsWith<IllegalArgumentException> {
            repository.save(DesktopSettings(equalizerBands = List(10) { Float.NaN }))
        }
    }

    @Test
    fun legacySettingsUseDisabledFlatEqualizerByDefault() {
        val directory = Files.createTempDirectory("musikku-settings-legacy-equalizer")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Home","autoPlayNext":true}""",
            )

            val loaded = DesktopSettingsRepository(file).load()
            assertFalse(loaded.equalizerEnabled)
            assertEquals(DesktopEqualizer.FLAT_GAINS, loaded.equalizerBands)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun malformedEqualizerBandArrayIsRejected() {
        val directory = Files.createTempDirectory("musikku-settings-malformed-equalizer")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":1.0,"startDestination":"Home","autoPlayNext":true,"equalizerEnabled":true,"equalizerBands":[0,0,0]}""",
            )
            assertFailsWith<IllegalArgumentException> {
                DesktopSettingsRepository(file).load()
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun legacySettingsKeepReducedMotionDisabledByDefault() {
        val directory = Files.createTempDirectory("musikku-settings-legacy-reduced-motion")
        try {
            val file = directory.resolve("settings.json")
            Files.writeString(
                file,
                """{"schemaVersion":1,"preferredVolume":0.7,"startDestination":"Home","autoPlayNext":true}""",
            )

            assertFalse(DesktopSettingsRepository(file).load().reduceMotion)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun savesAndRestoresReducedMotionPreference() {
        val directory = Files.createTempDirectory("musikku-settings-reduced-motion")
        try {
            val file = directory.resolve("settings.json")
            val repository = DesktopSettingsRepository(file)
            repository.save(DesktopSettings(reduceMotion = true))

            assertEquals(true, DesktopSettingsRepository(file).load().reduceMotion)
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
