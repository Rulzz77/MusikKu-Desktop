package id.musikku.desktop.settings

import id.musikku.desktop.library.DesktopLibraryRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

data class DesktopPreferences(
    val volume: Float = 1f,
    val autoPlayNext: Boolean = true,
    val sleepTimerFadeEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
)

class DesktopPreferencesRepository(
    private val storageFile: Path = defaultStorageFile(),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun load(): DesktopPreferences {
        if (!Files.exists(storageFile)) return DesktopPreferences()
        require(Files.size(storageFile) <= MAX_SETTINGS_BYTES) { "File pengaturan MusikKu terlalu besar." }
        val root = json.parseToJsonElement(Files.readString(storageFile, StandardCharsets.UTF_8)).jsonObject
        require(root["schemaVersion"]?.jsonPrimitive?.intOrNull == SCHEMA_VERSION) {
            "Versi pengaturan MusikKu tidak didukung."
        }
        val volume = root["volume"]?.jsonPrimitive?.doubleOrNull?.toFloat() ?: 1f
        require(volume.isFinite() && volume in 0f..1f) {
            "Volume tersimpan harus berada di antara 0 dan 100 persen."
        }
        return DesktopPreferences(
            volume = volume,
            autoPlayNext = root["autoPlayNext"]?.jsonPrimitive?.booleanOrNull ?: true,
            sleepTimerFadeEnabled = root["sleepTimerFadeEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            reduceMotion = root["reduceMotion"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }

    @Synchronized
    fun save(preferences: DesktopPreferences) {
        require(preferences.volume.isFinite() && preferences.volume in 0f..1f) {
            "Volume harus berada di antara 0 dan 100 persen."
        }
        val document = buildJsonObject {
            put("schemaVersion", JsonPrimitive(SCHEMA_VERSION))
            put("volume", JsonPrimitive(preferences.volume.toDouble()))
            put("autoPlayNext", JsonPrimitive(preferences.autoPlayNext))
            put("sleepTimerFadeEnabled", JsonPrimitive(preferences.sleepTimerFadeEnabled))
            put("reduceMotion", JsonPrimitive(preferences.reduceMotion))
        }
        val parent = storageFile.toAbsolutePath().normalize().parent
            ?: error("Lokasi pengaturan MusikKu tidak valid.")
        Files.createDirectories(parent)
        val temporary = storageFile.resolveSibling(storageFile.fileName.toString() + ".tmp")
        Files.writeString(temporary, json.encodeToString(JsonObject.serializer(), document), StandardCharsets.UTF_8)
        try {
            Files.move(temporary, storageFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, storageFile, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val MAX_SETTINGS_BYTES = 64L * 1024L
        fun defaultStorageFile(): Path = DesktopLibraryRepository.defaultStorageFile().resolveSibling("preferences.json")
    }
}
