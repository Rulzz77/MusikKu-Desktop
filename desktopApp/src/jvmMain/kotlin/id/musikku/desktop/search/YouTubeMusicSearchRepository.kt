package id.musikku.desktop.search

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.Locale

/**
 * Guest-only YouTube Music search.
 *
 * No Google cookie, SAPISID hash, OAuth token, or Android service is used.
 * Search uses the WEB_REMIX InnerTube endpoint; the client version is read
 * from the public Music web shell and cached for this process.
 */
internal object YouTubeMusicSearchRepository {
    private const val MUSIC_ORIGIN = "https://music.youtube.com"
    private const val SEARCH_ENDPOINT = "$MUSIC_ORIGIN/youtubei/v1/search"
    private const val BROWSE_ENDPOINT = "$MUSIC_ORIGIN/youtubei/v1/browse"
    private const val FALLBACK_CLIENT_VERSION = "1.20261013.15.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true }
    private val bootstrapLock = Mutex()
    private val homeDiscoveryLock = Mutex()
    private var homeDiscoveryCacheAt = 0L
    private var homeDiscoveryCache: List<MusicHomeSection> = emptyList()
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 25_000
            connectTimeoutMillis = 12_000
            socketTimeoutMillis = 20_000
        }
    }

    @Volatile
    private var clientVersion: String? = null

    @Volatile
    private var visitorData: String? = null

    private fun language(): String =
        Locale.getDefault().language.lowercase(Locale.ROOT).ifBlank { "en" }

    private fun acceptLanguage(): String {
        val lang = language()
        return if (lang == "en") "en-US,en;q=0.9" else "$lang,en-US;q=0.8,en;q=0.7"
    }

    private suspend fun ensureClientInfo() {
        if (clientVersion != null) return
        bootstrapLock.withLock {
            if (clientVersion != null) return
            try {
                val shell = client.get("$MUSIC_ORIGIN/") {
                    header("User-Agent", USER_AGENT)
                    header("Accept-Language", acceptLanguage())
                }.bodyAsText()
                clientVersion = CLIENT_VERSION_PATTERN.find(shell)?.groupValues?.getOrNull(1)
                    ?: FALLBACK_CLIENT_VERSION
                visitorData = VISITOR_DATA_PATTERN.find(shell)?.groupValues?.getOrNull(1)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The public shell is an optimisation for a live client version,
                // not a reason to make the search screen unusable offline.
                clientVersion = FALLBACK_CLIENT_VERSION
            }
        }
    }

    suspend fun search(query: String, filter: MusicSearchFilter): MusicSearchPage {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Masukkan judul lagu atau nama artis terlebih dahulu." }
        ensureClientInfo()

        val body = requestBody(query = cleanQuery, filter = filter, continuation = null)
        val response = execute(body, continuation = null)
        return MusicSearchParser.parse(response, filter)
    }

    suspend fun nextPage(token: String, filter: MusicSearchFilter): MusicSearchPage {
        require(token.isNotBlank()) { "Token halaman berikutnya kosong." }
        ensureClientInfo()
        val response = execute(
            body = requestBody(query = null, filter = filter, continuation = token),
            continuation = token,
        )
        return MusicSearchParser.parse(response, filter)
    }

    /** Load YouTube Music's server-defined Explore categories without an account. */
    suspend fun moodAndGenres(): List<MusicMoodGenreSection> {
        ensureClientInfo()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", clientVersion ?: FALLBACK_CLIENT_VERSION)
                    put("hl", language())
                    visitorData?.let { put("visitorData", it) }
                }
                putJsonObject("request") { put("useSsl", true) }
            }
            put("browseId", "FEmusic_moods_and_genres")
        }
        return MusicSearchParser.parseMoodAndGenres(
            execute(body = body, continuation = null, endpoint = BROWSE_ENDPOINT),
        )
    }

    /** Fetch the music shelves behind a server-provided mood or genre button. */
    suspend fun browseCategory(browseId: String, params: String?): MusicSearchPage {
        require(browseId.isNotBlank()) { "Kategori musik tidak memiliki browse ID." }
        ensureClientInfo()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", clientVersion ?: FALLBACK_CLIENT_VERSION)
                    put("hl", language())
                    visitorData?.let { put("visitorData", it) }
                }
                putJsonObject("request") { put("useSsl", true) }
            }
            put("browseId", browseId)
            params?.takeIf(String::isNotBlank)?.let { put("params", it) }
        }
        val response = execute(body = body, continuation = null, endpoint = BROWSE_ENDPOINT)
        return MusicSearchParser.parse(response, MusicSearchFilter.ALL)
    }

    /** Continue a YouTube Music browse response using its browse continuation token. */
    suspend fun nextBrowsePage(token: String): MusicSearchPage {
        require(token.isNotBlank()) { "Token katalog berikutnya kosong." }
        ensureClientInfo()
        val response = execute(
            body = requestBody(query = null, filter = MusicSearchFilter.ALL, continuation = token),
            continuation = token,
            endpoint = BROWSE_ENDPOINT,
        )
        return MusicSearchParser.parse(response, MusicSearchFilter.ALL)
    }

    /**
     * Load public YouTube Music shelves without a Google account.
     * Successful shelves are cached for 15 minutes while the user navigates.
     */
    suspend fun homeDiscoveryShelves(forceRefresh: Boolean = false): List<MusicHomeSection> =
        homeDiscoveryLock.withLock {
            val now = System.currentTimeMillis()
            if (!forceRefresh && homeDiscoveryCache.isNotEmpty() &&
                isHomeDiscoveryCacheFresh(now, homeDiscoveryCacheAt)
            ) {
                return@withLock homeDiscoveryCache
            }

            ensureClientInfo()
            val requestedShelves = listOf(
                "Rilisan baru" to "FEmusic_new_releases",
                "Tangga lagu" to "FEmusic_charts",
                "Jelajahi katalog" to "FEmusic_explore",
            )
            val loaded = coroutineScope {
                requestedShelves.map { (title, browseId) ->
                    async {
                        try {
                            val body = buildJsonObject {
                                putJsonObject("context") {
                                    putJsonObject("client") {
                                        put("clientName", "WEB_REMIX")
                                        put("clientVersion", clientVersion ?: FALLBACK_CLIENT_VERSION)
                                        put("hl", language())
                                        visitorData?.let { put("visitorData", it) }
                                    }
                                    putJsonObject("request") { put("useSsl", true) }
                                }
                                put("browseId", browseId)
                            }
                            val response = execute(body = body, continuation = null, endpoint = BROWSE_ENDPOINT)
                            val entries = MusicSearchParser.parse(response, MusicSearchFilter.ALL)
                                .entries.distinctBy { entry ->
                                    when (entry) {
                                        is MusicSearchEntry.Track -> "track:${entry.videoId}"
                                        is MusicSearchEntry.Browse -> "browse:${entry.browseId}"
                                    }
                                }.take(HOME_DISCOVERY_LIMIT)
                            if (entries.isNotEmpty()) MusicHomeSection(title, entries) else null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (loaded.isNotEmpty()) {
                homeDiscoveryCache = loaded
                homeDiscoveryCacheAt = System.currentTimeMillis()
                loaded
            } else {
                // Keep the last successful shelf visible if a manual refresh fails.
                homeDiscoveryCache
            }
        }




    private fun requestBody(
        query: String?,
        filter: MusicSearchFilter,
        continuation: String?,
    ): JsonObject = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", clientVersion ?: FALLBACK_CLIENT_VERSION)
                put("hl", language())
                visitorData?.let { put("visitorData", it) }
            }
            putJsonObject("request") { put("useSsl", true) }
        }
        query?.let { put("query", it) }
        filter.params?.let { put("params", it) }
        continuation?.let { put("continuation", it) }
    }

    private suspend fun execute(
        body: JsonObject,
        continuation: String?,
        endpoint: String = SEARCH_ENDPOINT,
    ): JsonObject {
        val version = clientVersion ?: FALLBACK_CLIENT_VERSION
        val response = client.post(endpoint) {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", "false")
            parameter("hl", language())
            if (continuation != null) {
                parameter("ctoken", continuation)
                parameter("continuation", continuation)
                parameter("type", "next")
            }
            header("User-Agent", USER_AGENT)
            header("Accept-Language", acceptLanguage())
            header("Origin", MUSIC_ORIGIN)
            header("Referer", "$MUSIC_ORIGIN/")
            header("X-Origin", MUSIC_ORIGIN)
            header("X-YouTube-Client-Name", "67")
            header("X-YouTube-Client-Version", version)
            visitorData?.let { header("X-Goog-Visitor-Id", it) }
            // Intentionally no Cookie / Authorization header: this is a guest search.
            setBody(body.toString())
        }

        val payload = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val serverMessage = runCatching {
                json.parseToJsonElement(payload).jsonObject
                    .get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
            }.getOrNull()
            throw IllegalStateException(
                serverMessage?.takeIf(String::isNotBlank)
                    ?: "YouTube Music gagal merespons (HTTP ${response.status.value}).",
            )
        }

        return try {
            json.parseToJsonElement(payload).jsonObject
        } catch (error: Exception) {
            throw IllegalStateException("Respons pencarian YouTube Music tidak dapat dibaca.", error)
        }
    }

    fun close() {
        client.close()
    }

    private const val HOME_DISCOVERY_LIMIT = 8

    private val CLIENT_VERSION_PATTERN =
        Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""")
    private val VISITOR_DATA_PATTERN =
        Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""")
}
