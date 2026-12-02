package id.musikku.desktop.library

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

data class DesktopSavedTrack(
    val videoId: String? = null,
    val localPath: String? = null,
    val title: String,
    val artist: String,
    val durationText: String?,
    val addedAtEpochMillis: Long,
) {
    init {
        require(videoId == null || videoId.isNotBlank()) {
            "ID video YouTube Music tidak boleh kosong."
        }
        require(localPath == null || localPath.isNotBlank()) {
            "Lokasi file audio tidak boleh kosong."
        }
        require((videoId != null) xor (localPath != null)) {
            "Lagu harus berasal dari tepat satu sumber: YouTube Music atau file lokal."
        }
    }

    val stableId: String
        get() = videoId?.let { "youtube:$it" } ?: "file:${requireNotNull(localPath).lowercase()}"
}

data class DesktopPlaylist(
    val id: String,
    val name: String,
    val createdAtEpochMillis: Long,
    val tracks: List<DesktopSavedTrack>,
)

/**
 * Stores a small local-only library in the current Windows user's application data folder.
 *
 * Writes are made to a sibling temporary file and atomically moved into place where the
 * filesystem supports it. No account, cloud sync, or network service is involved.
 */
class DesktopLibraryRepository(
    private val storageFile: Path = defaultStorageFile(),
) {
    fun load(): List<DesktopPlaylist> {
        if (!Files.exists(storageFile)) return emptyList()

        val root = Json.parseToJsonElement(Files.readString(storageFile, StandardCharsets.UTF_8)).jsonObject
        val schemaVersion = root["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: error("File library tidak memiliki schemaVersion yang valid.")
        require(schemaVersion == CURRENT_SCHEMA_VERSION) {
            "Versi file library ($schemaVersion) tidak didukung oleh aplikasi ini."
        }

        val playlistArray = root["playlists"]?.jsonArray
            ?: error("File library tidak memiliki daftar playlist yang valid.")

        return playlistArray.map { element ->
            val playlist = element.jsonObject
            val tracks = playlist["tracks"]?.jsonArray
                ?: error("Playlist tidak memiliki daftar lagu yang valid.")
            DesktopPlaylist(
                id = playlist.requiredString("id"),
                name = playlist.requiredString("name"),
                createdAtEpochMillis = playlist.requiredLong("createdAtEpochMillis"),
                tracks = tracks.map { trackElement ->
                    val track = trackElement.jsonObject
                    DesktopSavedTrack(
                        videoId = track.optionalString("videoId"),
                        localPath = track.optionalString("localPath"),
                        title = track.requiredString("title"),
                        artist = track.requiredString("artist"),
                        durationText = track.optionalString("durationText"),
                        addedAtEpochMillis = track.requiredLong("addedAtEpochMillis"),
                    )
                },
            )
        }
    }

    fun save(playlists: List<DesktopPlaylist>) {
        require(playlists.none { it.id.isBlank() || it.name.isBlank() }) {
            "Playlist harus memiliki ID dan nama."
        }
        require(playlists.map { it.id }.distinct().size == playlists.size) {
            "ID playlist tidak boleh duplikat."
        }
        require(playlists.map { it.name.trim().lowercase() }.distinct().size == playlists.size) {
            "Nama playlist tidak boleh duplikat."
        }
        require(playlists.all { playlist ->
            playlist.tracks.map { it.stableId }.distinct().size == playlist.tracks.size
        }) {
            "Lagu duplikat tidak boleh disimpan dalam playlist yang sama."
        }

        val root = buildJsonObject {
            put("schemaVersion", JsonPrimitive(CURRENT_SCHEMA_VERSION))
            put(
                "playlists",
                buildJsonArray {
                    playlists.forEach { playlist ->
                        add(
                            buildJsonObject {
                                put("id", JsonPrimitive(playlist.id))
                                put("name", JsonPrimitive(playlist.name))
                                put("createdAtEpochMillis", JsonPrimitive(playlist.createdAtEpochMillis))
                                put(
                                    "tracks",
                                    buildJsonArray {
                                        playlist.tracks.forEach { track ->
                                            add(
                                                buildJsonObject {
                                                    put("videoId", track.videoId?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("localPath", track.localPath?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("title", JsonPrimitive(track.title))
                                                    put("artist", JsonPrimitive(track.artist))
                                                    put("durationText", track.durationText?.let(::JsonPrimitive) ?: JsonNull)
                                                    put("addedAtEpochMillis", JsonPrimitive(track.addedAtEpochMillis))
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
        }

        val parent = storageFile.toAbsolutePath().parent
            ?: error("Lokasi penyimpanan library tidak valid.")
        Files.createDirectories(parent)
        val temporaryFile = storageFile.resolveSibling("${storageFile.fileName}.tmp")
        val encoded = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
        Files.writeString(temporaryFile, encoded, StandardCharsets.UTF_8)

        try {
            Files.move(
                temporaryFile,
                storageFile,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporaryFile, storageFile, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporaryFile)
        }
    }

    companion object {
        private const val CURRENT_SCHEMA_VERSION = 1

        fun defaultStorageFile(): Path {
            val roaming = System.getenv("APPDATA")?.takeIf(String::isNotBlank)
            return if (roaming != null) {
                Path.of(roaming, "MusikKu", "Desktop", "library.json")
            } else {
                Path.of(System.getProperty("user.home"), ".musikKu", "desktop", "library.json")
            }
        }
    }
}

private fun JsonObject.requiredString(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        ?: error("Field '$key' tidak valid pada file library.")

private fun JsonObject.requiredLong(key: String): Long =
    this[key]?.jsonPrimitive?.longOrNull
        ?: error("Field '$key' tidak valid pada file library.")

private fun JsonObject.optionalString(key: String): String? = when (val value: JsonElement? = this[key]) {
    null, JsonNull -> null
    else -> value.jsonPrimitive.contentOrNull
}
