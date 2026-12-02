package id.musikku.desktop.spotify

import id.musikku.desktop.library.DesktopLibraryRepository
import id.musikku.desktop.search.MusicSearchEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

internal class SpotifyManualMatchStore(
    private val storageFile: Path = DesktopLibraryRepository.defaultStorageFile()
        .resolveSibling("spotify-manual-matches.json"),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val entries: MutableMap<String, StoredMatch> = load()

    @Synchronized
    fun get(key: String): MusicSearchEntry.Track? = entries[key]?.toTrack()

    @Synchronized
    fun reload() {
        entries.clear()
        entries.putAll(load())
    }

    @Synchronized
    fun put(key: String, track: MusicSearchEntry.Track) {
        require(key.isNotBlank())
        require(track.videoId.isNotBlank())
        entries[key] = StoredMatch(
            videoId = track.videoId,
            title = track.title,
            artist = track.artist,
            thumbnailUrl = track.thumbnailUrl,
            durationText = track.durationText,
        )
        persist()
    }

    private fun load(): MutableMap<String, StoredMatch> {
        if (!Files.exists(storageFile)) return linkedMapOf()
        val root = json.parseToJsonElement(
            Files.readString(storageFile, StandardCharsets.UTF_8),
        ).jsonObject
        val version = root["schemaVersion"]?.jsonPrimitive?.intOrNull
        require(version == 1) { "Versi cache koreksi Spotify tidak didukung." }
        val array = root["matches"] as? JsonArray
            ?: error("Cache koreksi Spotify tidak valid.")
        return array.mapNotNull { element ->
            val value = element.jsonObject
            val key = value.string("key")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val id = value.string("videoId")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            key to StoredMatch(
                videoId = id,
                title = value.string("title").orEmpty(),
                artist = value.string("artist").orEmpty(),
                thumbnailUrl = value.string("thumbnailUrl"),
                durationText = value.string("durationText"),
            )
        }.toMap(LinkedHashMap())
    }

    private fun persist() {
        val root = buildJsonObject {
            put("schemaVersion", JsonPrimitive(1))
            put(
                "matches",
                buildJsonArray {
                    entries.forEach { (key, match) ->
                        add(
                            buildJsonObject {
                                put("key", JsonPrimitive(key))
                                put("videoId", JsonPrimitive(match.videoId))
                                put("title", JsonPrimitive(match.title))
                                put("artist", JsonPrimitive(match.artist))
                                put("thumbnailUrl", match.thumbnailUrl?.let(::JsonPrimitive) ?: JsonNull)
                                put("durationText", match.durationText?.let(::JsonPrimitive) ?: JsonNull)
                            },
                        )
                    }
                },
            )
        }
        val parent = storageFile.toAbsolutePath().parent
            ?: error("Lokasi cache koreksi Spotify tidak valid.")
        Files.createDirectories(parent)
        val temporary = storageFile.resolveSibling(storageFile.fileName.toString() + ".tmp")
        Files.writeString(
            temporary,
            Json { prettyPrint = true }.encodeToString(
                kotlinx.serialization.json.JsonObject.serializer(),
                root,
            ),
            StandardCharsets.UTF_8,
        )
        try {
            Files.move(
                temporary,
                storageFile,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, storageFile, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private data class StoredMatch(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String?,
        val durationText: String?,
    ) {
        fun toTrack() = MusicSearchEntry.Track(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            durationText = durationText,
        )
    }

    private fun kotlinx.serialization.json.JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
}
