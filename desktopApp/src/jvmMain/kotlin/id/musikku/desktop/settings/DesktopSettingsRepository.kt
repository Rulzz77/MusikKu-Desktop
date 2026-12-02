package id.musikku.desktop.settings

import id.musikku.desktop.DesktopEqualizer
import id.musikku.desktop.library.DesktopLibraryRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

data class DesktopSettings(
    val preferredVolume: Float = 1f,
    val startDestination: String = HOME_DESTINATION,
    val autoPlayNext: Boolean = true,
    val theme: String = DARK_THEME,
    val language: String = INDONESIAN_LANGUAGE,
    val autoMixEnabled: Boolean = false,
    val crossfadeSeconds: Int = 6,
    val audioOutputDevice: String = "auto",
    val equalizerEnabled: Boolean = false,
    val equalizerBands: List<Float> = DesktopEqualizer.FLAT_GAINS,
    val reduceMotion: Boolean = false,
) {
    fun validate(): DesktopSettings {
        require(preferredVolume.isFinite() && preferredVolume in 0f..1f) {
            "Volume awal harus berada di antara 0 dan 100 persen."
        }
        require(startDestination in SUPPORTED_DESTINATIONS) {
            "Halaman awal yang dipilih belum didukung."
        }
        require(theme in SUPPORTED_THEMES) {
            "Tema aplikasi yang dipilih belum didukung."
        }
        require(language in SUPPORTED_LANGUAGES) {
            "Bahasa aplikasi yang dipilih belum didukung."
        }
        require(crossfadeSeconds in MIN_CROSSFADE_SECONDS..MAX_CROSSFADE_SECONDS) {
            "Durasi crossfade harus berada di antara 3 dan 12 detik."
        }
        require(audioOutputDevice.isNotBlank() && audioOutputDevice.length <= MAX_AUDIO_OUTPUT_DEVICE_ID_LENGTH) {
            "Identitas perangkat audio tidak valid."
        }
        DesktopEqualizer.validate(equalizerBands)
        return this
    }

    companion object {
        const val HOME_DESTINATION = "Home"
        const val DARK_THEME = "Dark"
        const val LIGHT_THEME = "Light"
        const val INDONESIAN_LANGUAGE = "id"
        const val ENGLISH_LANGUAGE = "en"
        val SUPPORTED_LANGUAGES = setOf(INDONESIAN_LANGUAGE, ENGLISH_LANGUAGE)
        const val MIN_CROSSFADE_SECONDS = 3
        const val MAX_CROSSFADE_SECONDS = 12
        const val MAX_AUDIO_OUTPUT_DEVICE_ID_LENGTH = 4_096
        val SUPPORTED_DESTINATIONS = setOf(HOME_DESTINATION, "Search", "Library")
        val SUPPORTED_THEMES = setOf(DARK_THEME, LIGHT_THEME)
    }
}

/**
 * Stores user preferences separately from the music library and backup data.
 * Every write uses a temporary file and atomic replacement when supported.
 */
class DesktopSettingsRepository(
    private val settingsFile: Path = defaultStorageFile(),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    @Synchronized
    fun load(): DesktopSettings {
        if (!Files.exists(settingsFile)) return DesktopSettings()
        require(Files.size(settingsFile) <= MAX_SETTINGS_BYTES) {
            "File pengaturan MusikKu terlalu besar."
        }

        val root = json.parseToJsonElement(
            Files.readString(settingsFile, StandardCharsets.UTF_8),
        ).jsonObject
        require(root.int("schemaVersion") == SCHEMA_VERSION) {
            "Versi file pengaturan MusikKu tidak didukung."
        }

        val settings = DesktopSettings(
            preferredVolume = root.float("preferredVolume")
                ?: error("Volume awal tidak valid di file pengaturan."),
            startDestination = root.string("startDestination")
                ?: DesktopSettings.HOME_DESTINATION,
            autoPlayNext = root.boolean("autoPlayNext")
                ?: error("Preferensi auto-next tidak valid di file pengaturan."),
            theme = root.string("theme") ?: DesktopSettings.DARK_THEME,
            language = root.string("language") ?: DesktopSettings.INDONESIAN_LANGUAGE,
            autoMixEnabled = root.boolean("autoMixEnabled") ?: false,
            crossfadeSeconds = root.int("crossfadeSeconds") ?: 6,
            audioOutputDevice = root.string("audioOutputDevice") ?: "auto",
            equalizerEnabled = root.boolean("equalizerEnabled") ?: false,
            equalizerBands = root["equalizerBands"]?.jsonArray?.map { band ->
                band.jsonPrimitive.floatOrNull
                    ?: error("Gain equalizer tidak valid di file pengaturan.")
            } ?: DesktopEqualizer.FLAT_GAINS,
            reduceMotion = root.boolean("reduceMotion") ?: false,
        )
        return settings.validate()
    }

    @Synchronized
    fun save(settings: DesktopSettings) {
        settings.validate()
        val root = buildJsonObject {
            put("schemaVersion", JsonPrimitive(SCHEMA_VERSION))
            put("preferredVolume", JsonPrimitive(settings.preferredVolume))
            put("startDestination", JsonPrimitive(settings.startDestination))
            put("autoPlayNext", JsonPrimitive(settings.autoPlayNext))
            put("theme", JsonPrimitive(settings.theme))
            put("language", JsonPrimitive(settings.language))
            put("autoMixEnabled", JsonPrimitive(settings.autoMixEnabled))
            put("crossfadeSeconds", JsonPrimitive(settings.crossfadeSeconds))
            put("audioOutputDevice", JsonPrimitive(settings.audioOutputDevice))
            put("equalizerEnabled", JsonPrimitive(settings.equalizerEnabled))
            put("equalizerBands", JsonArray(settings.equalizerBands.map { JsonPrimitive(it) }))
            put("reduceMotion", JsonPrimitive(settings.reduceMotion))
        }

        val parent = settingsFile.toAbsolutePath().normalize().parent
            ?: error("Lokasi file pengaturan tidak valid.")
        Files.createDirectories(parent)
        val temporary = settingsFile.resolveSibling(settingsFile.fileName.toString() + ".tmp")
        try {
            Files.writeString(
                temporary,
                json.encodeToString(JsonObject.serializer(), root),
                StandardCharsets.UTF_8,
            )
            try {
                Files.move(
                    temporary,
                    settingsFile,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, settingsFile, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val MAX_SETTINGS_BYTES = 64L * 1024L

        fun defaultStorageFile(): Path =
            DesktopLibraryRepository.defaultStorageFile().resolveSibling("settings.json")
    }
}

private fun JsonObject.int(key: String): Int? =
    this[key]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }

private fun JsonObject.float(key: String): Float? =
    this[key]?.let { runCatching { it.jsonPrimitive.floatOrNull }.getOrNull() }

private fun JsonObject.string(key: String): String? =
    this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

private fun JsonObject.boolean(key: String): Boolean? =
    this[key]?.let { runCatching { it.jsonPrimitive.content.toBooleanStrict() }.getOrNull() }
