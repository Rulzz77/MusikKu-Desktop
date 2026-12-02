package id.musikku.desktop.party

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Only non-secret installation preferences live here. Membership tokens are
 * held in memory and are never written to disk.
 */
data class DesktopPartyPreferences(
    val deviceId: String = UUID.randomUUID().toString(),
    val nickname: String = "",
    val customServerUrl: String = "",
)

class DesktopPartyStore(
    private val file: Path = defaultStorageFile(),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    @Synchronized
    fun load(): DesktopPartyPreferences {
        if (!Files.exists(file)) {
            return DesktopPartyPreferences().also(::save)
        }
        require(Files.size(file) <= MAX_FILE_BYTES) {
            "File pengaturan Listen Together terlalu besar."
        }
        val root = json.parseToJsonElement(
            Files.readString(file, StandardCharsets.UTF_8),
        ).jsonObject
        require(root["schemaVersion"]?.jsonPrimitive?.content == SCHEMA_VERSION.toString()) {
            "Versi pengaturan Listen Together tidak didukung."
        }
        val deviceId = root["deviceId"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.matches(DEVICE_ID_PATTERN) }
            ?: error("Identitas perangkat Listen Together tidak valid.")
        val nickname = root["nickname"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(MAX_NICKNAME_LENGTH)
        val customServer = root["customServerUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return DesktopPartyPreferences(
            deviceId = deviceId,
            nickname = nickname,
            customServerUrl = customServer,
        )
    }

    @Synchronized
    fun save(preferences: DesktopPartyPreferences) {
        require(preferences.deviceId.matches(DEVICE_ID_PATTERN)) {
            "Identitas perangkat Listen Together tidak valid."
        }
        require(preferences.nickname.length <= MAX_NICKNAME_LENGTH) {
            "Nama Listen Together terlalu panjang."
        }
        val payload = buildJsonObject {
            put("schemaVersion", JsonPrimitive(SCHEMA_VERSION))
            put("deviceId", JsonPrimitive(preferences.deviceId))
            put("nickname", JsonPrimitive(preferences.nickname))
            put("customServerUrl", JsonPrimitive(preferences.customServerUrl))
        }
        val parent = file.toAbsolutePath().normalize().parent
            ?: error("Lokasi pengaturan Listen Together tidak valid.")
        Files.createDirectories(parent)
        val temporary = file.resolveSibling("${file.fileName}.tmp")
        try {
            Files.writeString(
                temporary,
                json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), payload),
                StandardCharsets.UTF_8,
            )
            try {
                Files.move(
                    temporary,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val MAX_FILE_BYTES = 64L * 1024L
        const val MAX_NICKNAME_LENGTH = 80
        private val DEVICE_ID_PATTERN = Regex("^[0-9a-fA-F-]{36}$")

        fun defaultStorageFile(): Path {
            val roaming = System.getenv("APPDATA")?.takeIf(String::isNotBlank)
            return if (roaming != null) {
                Path.of(roaming, "MusikKu", "Desktop", "party.json")
            } else {
                Path.of(System.getProperty("user.home"), ".musikKu", "desktop", "party.json")
            }
        }
    }
}
