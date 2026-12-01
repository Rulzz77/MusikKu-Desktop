package id.musikku.desktop.spotify

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject

internal data class SpotifyPublicPlaylistPage(
    val title: String,
    val description: String,
    val thumbnailUrl: String?,
    val totalTracks: Int,
    val tracks: List<SpotifySourceTrack>,
)

internal object SpotifyPlaylistRepository {
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    private const val EMBED_TRACK_LIMIT = 100
    private const val PAGE_SIZE = 100
    private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"
    private const val FETCH_PLAYLIST_HASH =
        "19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d"
    private const val MAX_EMBED_HTML_CHARS = 12_000_000

    private val playlistIdPattern = Regex("[A-Za-z0-9]{22}")
    private val nextDataPattern = Regex(
        """<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 12_000
            socketTimeoutMillis = 25_000
        }
    }

    fun extractPlaylistId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("spotify:playlist:")) {
            return trimmed.removePrefix("spotify:playlist:")
                .substringBefore("?")
                .substringBefore("/")
                .takeIf(playlistIdPattern::matches)
        }

        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
        val host = uri.host?.lowercase().orEmpty()
        if (host != "spotify.com" && !host.endsWith(".spotify.com")) return null
        val segments = uri.path.orEmpty().split('/').filter(String::isNotBlank)
        val index = segments.indexOf("playlist")
        if (index < 0 || index + 1 >= segments.size) return null
        return segments[index + 1].takeIf(playlistIdPattern::matches)
    }

    suspend fun fetch(input: String): SpotifyPublicPlaylistPage {
        val playlistId = extractPlaylistId(input)
            ?: throw IllegalArgumentException("Masukkan link playlist Spotify yang valid.")
        val response = client.get("https://open.spotify.com/embed/playlist/" + playlistId) {
            header("User-Agent", USER_AGENT)
            header("Accept", "text/html,application/xhtml+xml")
            header("Accept-Language", "en-US,en;q=0.9")
        }
        val html = response.bodyAsText()
        if (response.status.value !in 200..299 || html.isBlank()) {
            throw IllegalStateException(
                "Spotify gagal memuat playlist publik (HTTP " + response.status.value + ").",
            )
        }
        require(html.length <= MAX_EMBED_HTML_CHARS) {
            "Halaman Spotify terlalu besar untuk diproses."
        }

        val script = nextDataPattern.find(html)?.groupValues?.getOrNull(1)
            ?: throw IllegalStateException(
                "Metadata Spotify tidak ditemukan. Pastikan playlist bersifat publik.",
            )
        return parseEmbedJson(script, playlistId)
    }

    internal suspend fun parseEmbedJson(
        jsonText: String,
        playlistId: String,
    ): SpotifyPublicPlaylistPage {
        val root = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (error: Exception) {
            throw IllegalStateException("Metadata playlist Spotify tidak dapat dibaca.", error)
        }
        val props = root.obj("props")?.obj("pageProps")
            ?: throw IllegalStateException("Data halaman Spotify tidak lengkap.")
        val state = props.obj("state")
        val entity = state?.obj("data")?.obj("entity") ?: props.obj("entity")
            ?: throw IllegalStateException("Data playlist Spotify tidak ditemukan atau bersifat privat.")

        val title = entity.string("name") ?: entity.string("title") ?: "Spotify Playlist"
        val description = entity.string("description").orEmpty()
        val rawTracks = entity["trackList"] as? JsonArray
            ?: entity["tracks"] as? JsonArray
            ?: JsonArray(emptyList())
        val firstTracks = rawTracks.mapNotNull { element ->
            runCatching { parseEmbedTrack(element.jsonObject) }.getOrNull()
        }
        if (firstTracks.isEmpty()) {
            throw IllegalStateException("Tidak ada lagu yang dapat dibaca dari playlist Spotify ini.")
        }

        val reportedTotal = entity.int("totalCount")
            ?: entity.int("trackCount")
            ?: entity.obj("trackList")?.int("totalCount")
            ?: rawTracks.size

        // Spotify's public embed page exposes only the first 100 raw rows.
        // Continue from the raw entry offset, not the count of parsed tracks.
        var allTracks = firstTracks
        var finalTotal = reportedTotal
        if (rawTracks.size >= EMBED_TRACK_LIMIT || rawTracks.size < reportedTotal) {
            val token = state?.obj("settings")?.obj("session")?.string("accessToken")
                ?.takeIf(String::isNotBlank)
                ?: throw IllegalStateException(
                    "Spotify hanya menampilkan sebagian lagu dan tidak memberi token lanjutan. Coba lagi nanti.",
                )
            val continuation = fetchRemainingTracks(playlistId, token, rawTracks.size)
            allTracks = firstTracks + continuation.first
            finalTotal = maxOf(reportedTotal, continuation.second)
        }

        return SpotifyPublicPlaylistPage(
            title = title,
            description = description,
            thumbnailUrl = entity.spotifyImageUrl(),
            totalTracks = maxOf(finalTotal, rawTracks.size),
            tracks = allTracks,
        )
    }

    private fun parseEmbedTrack(track: JsonObject): SpotifySourceTrack? {
        val title = (track.string("title") ?: track.string("name"))
            ?.trim()
            ?.takeIf(String::isNotBlank) ?: return null
        val credits = track.artistNames()
        val artist = credits.takeIf { it.isNotEmpty() }?.joinToString(", ")
            ?: track.string("subtitle").orEmpty()
        if (artist.isBlank()) return null

        return SpotifySourceTrack(
            title = title,
            artist = artist,
            durationMs = track.durationMillis(),
            album = track.albumName(),
            spotifyId = track.spotifyTrackId(),
            leadArtist = credits.firstOrNull() ?: artist.substringBefore(",").trim(),
            artistCredits = credits,
        )
    }

    private suspend fun fetchRemainingTracks(
        playlistId: String,
        token: String,
        startOffset: Int,
    ): Pair<List<SpotifySourceTrack>, Int> {
        val collected = mutableListOf<SpotifySourceTrack>()
        var offset = startOffset
        var finalTotal = startOffset
        while (true) {
            val variables = buildJsonObject {
                put("uri", "spotify:playlist:" + playlistId)
                put("offset", offset)
                put("limit", PAGE_SIZE)
                put("enableWatchFeedEntrypoint", false)
            }
            val extensions = buildJsonObject {
                put("persistedQuery", buildJsonObject {
                    put("version", 1)
                    put("sha256Hash", FETCH_PLAYLIST_HASH)
                })
            }
            val response = client.get(PATHFINDER_URL) {
                parameter("operationName", "fetchPlaylist")
                parameter("variables", variables.toString())
                parameter("extensions", extensions.toString())
                header("User-Agent", USER_AGENT)
                header("Authorization", "Bearer " + token)
                header("App-platform", "WebPlayer")
                header("Accept", "application/json")
                header("Origin", "https://open.spotify.com")
                header("Referer", "https://open.spotify.com/")
            }
            val payload = response.bodyAsText()
            if (response.status.value !in 200..299) {
                throw IllegalStateException(
                    "Spotify gagal mengambil halaman lanjutan (HTTP " + response.status.value + ").",
                )
            }
            val content = try {
                json.parseToJsonElement(payload).jsonObject
                    .obj("data")?.obj("playlistV2")?.obj("content")
            } catch (_: Exception) {
                null
            } ?: throw IllegalStateException("Respons lanjutan playlist Spotify tidak lengkap.")

            val total = content.int("totalCount")
                ?: throw IllegalStateException("Spotify tidak mengirim jumlah total lagu.")
            finalTotal = total
            if (offset >= total) break

            val items = content["items"] as? JsonArray
                ?: throw IllegalStateException("Halaman lanjutan Spotify tidak berisi daftar lagu.")
            if (items.isEmpty()) {
                throw IllegalStateException(
                    "Spotify berhenti mengirim lagu pada " + offset + " dari " + total +
                        ". Impor dibatalkan agar tidak parsial.",
                )
            }

            val previousOffset = offset
            items.forEach { element ->
                val data = runCatching {
                    element.jsonObject.obj("itemV2")?.obj("data")
                }.getOrNull() ?: return@forEach
                parseEmbedTrack(data)?.let(collected::add)
            }
            offset += items.size
            if (offset <= previousOffset) {
                throw IllegalStateException("Halaman Spotify tidak maju; impor dihentikan.")
            }
            if (offset > total) {
                throw IllegalStateException("Spotify mengirim lebih banyak lagu dari jumlah total yang dilaporkan.")
            }
            if (offset >= total) break
        }
        return collected to finalTotal
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    private fun JsonObject.artistNames(): List<String> {
        val artists = this["artists"] ?: return emptyList()
        val list = (artists as? JsonArray)
            ?: (artists as? JsonObject)?.get("items") as? JsonArray
            ?: return emptyList()
        return list.mapNotNull { element ->
            runCatching {
                val artist = element.jsonObject
                artist.string("name") ?: artist.obj("profile")?.string("name")
            }.getOrNull()?.trim()?.takeIf(String::isNotBlank)
        }.distinct()
    }

    private fun JsonObject.durationMillis(): Long? {
        val value = this["durationMs"] ?: this["duration_ms"] ?: this["duration"] ?: return null
        return runCatching { value.jsonPrimitive.longOrNull }.getOrNull()
            ?: runCatching {
                val duration = value.jsonObject
                (duration["totalMilliseconds"] ?: duration["milliseconds"] ?: duration["ms"])
                    ?.jsonPrimitive?.longOrNull
            }.getOrNull()
            ?: runCatching {
                value.jsonObject["total_seconds"]?.jsonPrimitive?.longOrNull?.times(1_000L)
            }.getOrNull()
    }

    private fun JsonObject.albumName(): String? {
        val value = this["albumName"] ?: this["album"] ?: this["albumOfTrack"] ?: return null
        return runCatching { value.jsonPrimitive.content.takeIf(String::isNotBlank) }.getOrNull()
            ?: runCatching {
                value.jsonObject["name"]?.jsonPrimitive?.content?.takeIf(String::isNotBlank)
            }.getOrNull()
    }

    private fun JsonObject.spotifyTrackId(): String? {
        val value = string("uri") ?: string("id") ?: return null
        return value.substringAfterLast(':').substringAfterLast('/').takeIf(String::isNotBlank)
    }

    private fun JsonObject.spotifyImageUrl(): String? {
        val images = this["images"] ?: this["coverArt"] ?: return null
        val items = when (images) {
            is JsonArray -> images
            is JsonObject -> images["items"] as? JsonArray ?: images["sources"] as? JsonArray
            else -> null
        } ?: return null
        return items.mapNotNull { element ->
            runCatching { element.jsonObject.string("url") }.getOrNull()
        }.lastOrNull()
    }

    fun close() = client.close()
}
