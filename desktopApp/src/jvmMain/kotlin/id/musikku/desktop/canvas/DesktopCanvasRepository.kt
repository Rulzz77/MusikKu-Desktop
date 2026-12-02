package id.musikku.desktop.canvas

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.util.Base64
import java.util.Locale

/**
 * Resolves looping artwork separately from audio playback.
 *
 * Apple Music, Tidal and the community index are public catalogue sources and do not
 * require a Google or Spotify login. Every result is rechecked against the requested
 * title, artist and album before it can be displayed. A miss is decoration-only and
 * never changes the main player's state.
 *
 * Spotify's original Canvas endpoint is deliberately not called here: it requires
 * a listener-owned Spotify session cookie, which this Desktop app does not collect.
 */
internal object DesktopCanvasRepository {
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    private const val COMMUNITY_MANIFEST =
        "https://vivimusicanvas.mkmdevilmi.workers.dev/canvas.json"
    private const val COMMUNITY_TTL_MS = 30L * 60L * 1000L
    private const val POSITIVE_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
    private const val NEGATIVE_CACHE_TTL_MS = 5L * 60L * 1000L
    private const val CACHE_SIZE = 64
    private const val MAX_ARTWORK_IMAGE_BYTES = 4 * 1024 * 1024
    private const val REQUEST_TIMEOUT_MS = 6_000L
    private const val APPLE_LOOKUP_TIMEOUT_MS = 15_000L
    private const val APPLE_CATALOG = "https://amp-api.music.apple.com/v1/catalog"
    private const val APPLE_WEB_PLAYER = "https://music.apple.com/us/browse"
    private const val TIDAL_SEARCH = "https://api.tidal.com/v1/search"
    private const val TIDAL_EMBED_TOKEN = "vNVdglQOjFJJGG2U"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
            connectTimeoutMillis = 4_000L
            socketTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }
    private val appleTokenMutex = Mutex()
    private val communityMutex = Mutex()

    private data class CacheEntry(
        val artwork: DesktopCanvasArtwork?,
        val expiresAtMs: Long,
    )

    private val cache = object : LinkedHashMap<String, CacheEntry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>) =
            size > CACHE_SIZE
    }

    private data class CommunityEntry(
        val title: String,
        val artist: String,
        val album: String,
        val url: String,
    )

    @Volatile private var communityEntries: List<CommunityEntry> = emptyList()
    @Volatile private var communityFetchedAtMs = 0L
    @Volatile private var appleBearer: String? = null
    @Volatile private var appleBearerExpiresAtMs = 0L
    @Volatile private var appleRetryAfterMs = 0L

    private val storefront: String by lazy {
        Locale.getDefault().country
            .takeIf { it.length == 2 }
            ?.lowercase(Locale.ROOT)
            ?: "us"
    }

    /**
     * Returns the first verified canvas from the public providers. Requests run concurrently:
     * a slow Apple token refresh cannot hold up a quick Tidal or community match.
     * Positive and negative answers are cached so skipping between tracks does not repeat lookups.
     */
    suspend fun canvasFor(
        trackKey: String,
        title: String,
        artist: String,
        album: String? = null,
    ): DesktopCanvasArtwork? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanAlbum = album?.trim()?.takeIf(String::isNotBlank)
        if (trackKey.isBlank() || cleanTitle.isBlank() || cleanArtist.isBlank()) return null

        val key = listOf(
            trackKey,
            cleanTitle.normalizeCanvasText(),
            cleanArtist.normalizeCanvasText(),
            cleanAlbum.orEmpty().normalizeCanvasText(),
        ).joinToString("|")
        val now = System.currentTimeMillis()
        synchronized(cache) {
            cache[key]?.takeIf { it.expiresAtMs > now }?.let { return it.artwork }
            cache.remove(key)
        }

        val found = lookupParallel(cleanTitle, cleanArtist, cleanAlbum)
        val ttl = if (found != null) POSITIVE_CACHE_TTL_MS else NEGATIVE_CACHE_TTL_MS
        synchronized(cache) {
            cache[key] = CacheEntry(found, System.currentTimeMillis() + ttl)
        }
        return found
    }

    private suspend fun lookupParallel(
        title: String,
        artist: String,
        album: String?,
    ): DesktopCanvasArtwork? = supervisorScope {
        val requests: List<suspend () -> DesktopCanvasArtwork?> = listOf(
            { withTimeoutOrNull(APPLE_LOOKUP_TIMEOUT_MS) { searchApple(title, artist, album) } },
            { searchTidal(title, artist, album) },
            { searchCommunity(title, artist, album) },
        )
        val channel = Channel<DesktopCanvasArtwork?>(requests.size)
        val jobs = requests.map { request ->
            launch {
                val result = try {
                    request()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                channel.send(result)
            }
        }

        repeat(requests.size) {
            val candidate = channel.receive()
            if (candidate != null && candidate.matches(title, artist, album)) {
                jobs.forEach { it.cancel() }
                channel.close()
                return@supervisorScope candidate
            }
        }
        jobs.forEach { it.cancel() }
        channel.close()
        null
    }

    private suspend fun searchTidal(
        title: String,
        artist: String,
        album: String?,
    ): DesktopCanvasArtwork? {
        val term = if (album.isNullOrBlank()) "$artist $title" else "$album $artist $title"
        val body = getText(
            TIDAL_SEARCH,
            headers = mapOf(
                "X-Tidal-Token" to TIDAL_EMBED_TOKEN,
                "User-Agent" to USER_AGENT,
            ),
            parameters = mapOf(
                "query" to term,
                "limit" to "10",
                "types" to "TRACKS",
                "countryCode" to storefront.uppercase(Locale.ROOT),
            ),
        ) ?: return null
        val root = parseObject(body) ?: return null
        val items = root["tracks"]?.jsonObject?.get("items") as? JsonArray ?: return null

        for (element in items) {
            val track = element as? JsonObject ?: continue
            val hitTitle = track.text("title") ?: continue
            val artistNames = track["artists"]?.let { value ->
                (value as? JsonArray)?.mapNotNull { it.jsonObjectOrNull()?.text("name") }.orEmpty()
            }.orEmpty()
            if (!exactTrackMatch(hitTitle, artistNames, title, artist)) continue

            val albumObject = track["album"] as? JsonObject
            val albumTitle = albumObject?.text("title")
            if (!album.isNullOrBlank() && !albumTitle.isNullOrBlank() &&
                album.normalizeCanvasText() != albumTitle.normalizeCanvasText()
            ) continue

            val coverId = albumObject?.text("videoCover") ?: continue
            val url = buildTidalCanvasUrl(coverId) ?: continue
            return DesktopCanvasArtwork(
                url = url,
                title = hitTitle,
                artist = artistNames.joinToString(", ").ifBlank { artist },
                album = albumTitle,
                source = DesktopCanvasSource.TIDAL,
            )
        }
        return null
    }

    private suspend fun searchCommunity(
        title: String,
        artist: String,
        album: String?,
    ): DesktopCanvasArtwork? {
        val index = communityManifest()
        val wantedTitle = title.normalizeCanvasText()
        val wantedArtists = splitCanvasArtists(artist)
        val wantedAlbum = album?.normalizeCanvasText()
        if (index.isEmpty() || wantedTitle.isBlank() || wantedArtists.isEmpty()) return null

        val hit = index.firstOrNull { entry ->
            val hitTitle = entry.title.normalizeCanvasText()
            val hitArtists = splitCanvasArtists(entry.artist)
            val titleMatches = hitTitle == wantedTitle
            val artistMatches = wantedArtists.all { wanted -> hitArtists.any { it == wanted } }
            val albumMatches = entry.album.isBlank() || wantedAlbum.isNullOrBlank() ||
                entry.album.normalizeCanvasText() == wantedAlbum
            titleMatches && artistMatches && albumMatches
        } ?: return null

        return DesktopCanvasArtwork(
            url = hit.url,
            title = hit.title,
            artist = hit.artist,
            album = hit.album.takeIf(String::isNotBlank),
            source = DesktopCanvasSource.COMMUNITY,
        )
    }

    private suspend fun communityManifest(): List<CommunityEntry> {
        val now = System.currentTimeMillis()
        if (communityFetchedAtMs != 0L && now - communityFetchedAtMs < COMMUNITY_TTL_MS) {
            return communityEntries
        }
        return communityMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            if (communityFetchedAtMs != 0L && lockedNow - communityFetchedAtMs < COMMUNITY_TTL_MS) {
                return@withLock communityEntries
            }
            val body = getText(
                COMMUNITY_MANIFEST,
                headers = mapOf("User-Agent" to USER_AGENT),
            )
            if (body == null) {
                communityFetchedAtMs = lockedNow
                return@withLock communityEntries
            }
            val parsed = runCatching {
                (json.parseToJsonElement(body).jsonObject["items"] as? JsonArray)
                    ?.mapNotNull { element ->
                        val item = element as? JsonObject ?: return@mapNotNull null
                        val title = item.text("song")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                        val artist = item.text("artist")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                        val url = item.text("url")?.takeIf(::isSafeCanvasMediaUrl) ?: return@mapNotNull null
                        CommunityEntry(
                            title = title,
                            artist = artist,
                            album = item.text("album").orEmpty(),
                            url = url,
                        )
                    }.orEmpty()
            }.getOrDefault(emptyList())

            if (parsed.isNotEmpty()) communityEntries = parsed
            communityFetchedAtMs = lockedNow
            communityEntries
        }
    }

    private suspend fun searchApple(
        title: String,
        artist: String,
        album: String?,
    ): DesktopCanvasArtwork? {
        val token = appleToken() ?: return null
        val term = buildString {
            if (!title.contains(artist, ignoreCase = true)) append(artist).append(' ')
            append(title)
            if (!album.isNullOrBlank() && !title.contains(album, ignoreCase = true)) {
                append(' ').append(album)
            }
        }
        val body = getText(
            "$APPLE_CATALOG/$storefront/search",
            headers = appleHeaders(token),
            parameters = mapOf(
                "term" to term,
                "types" to "songs",
                "limit" to "10",
                "extend" to "editorialVideo",
                "include" to "albums",
            ),
        ) ?: return null
        val songs = parseObject(body)?.get("results")?.jsonObject
            ?.get("songs")?.jsonObject?.get("data") as? JsonArray ?: return null

        for (element in songs) {
            val song = element as? JsonObject ?: continue
            val attributes = song["attributes"] as? JsonObject ?: continue
            val hitTitle = attributes.text("name") ?: continue
            val hitArtist = attributes.text("artistName") ?: continue
            val hitAlbum = attributes.text("albumName")
            if (isAppleCompilation(hitTitle) || isAppleCompilation(hitAlbum.orEmpty())) continue
            if (!exactTrackMatch(hitTitle, listOf(hitArtist), title, artist)) continue
            if (!album.isNullOrBlank() && !hitAlbum.isNullOrBlank() &&
                album.normalizeCanvasText() != hitAlbum.normalizeCanvasText()
            ) continue

            val inlineVideo = attributes["editorialVideo"] as? JsonObject
            if (inlineVideo != null) {
                motionUrls(inlineVideo)?.let { urls ->
                    return DesktopCanvasArtwork(
                        url = urls.first,
                        fallbackUrl = urls.second,
                        title = hitTitle,
                        artist = hitArtist,
                        album = hitAlbum,
                        source = DesktopCanvasSource.APPLE_MUSIC,
                        requestHeaders = appleMediaHeaders(),
                    )
                }
            }

            val albumId = appleAlbumId(song) ?: continue
            fetchAppleAlbum(albumId, token, hitTitle, hitArtist)?.let { return it }
        }
        return null
    }

    private suspend fun fetchAppleAlbum(
        albumId: String,
        token: String,
        songTitle: String,
        songArtist: String,
    ): DesktopCanvasArtwork? {
        if (!albumId.all(Char::isDigit)) return null
        val body = getText(
            "$APPLE_CATALOG/$storefront/albums/$albumId",
            headers = appleHeaders(token),
            parameters = mapOf("extend" to "editorialVideo"),
        ) ?: return null
        val album = (parseObject(body)?.get("data") as? JsonArray)
            ?.firstOrNull() as? JsonObject ?: return null
        val attributes = album["attributes"] as? JsonObject ?: return null
        val albumName = attributes.text("name").orEmpty()
        if (isAppleCompilation(albumName)) return null
        val video = attributes["editorialVideo"] as? JsonObject ?: return null
        val urls = motionUrls(video) ?: return null
        return DesktopCanvasArtwork(
            url = urls.first,
            fallbackUrl = urls.second,
            title = songTitle,
            artist = songArtist,
            album = albumName,
            source = DesktopCanvasSource.APPLE_MUSIC,
            requestHeaders = appleMediaHeaders(),
        )
    }

    private suspend fun appleToken(): String? {
        val now = System.currentTimeMillis()
        appleBearer?.let { if (now < appleBearerExpiresAtMs - 60_000L) return it }
        if (now < appleRetryAfterMs) return null

        return appleTokenMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            appleBearer?.let { if (lockedNow < appleBearerExpiresAtMs - 60_000L) return@withLock it }
            if (lockedNow < appleRetryAfterMs) return@withLock null

            val html = getText(APPLE_WEB_PLAYER, headers = mapOf("User-Agent" to USER_AGENT))
            val scripts = html?.let {
                Regex("""/assets/index(?:-legacy)?[~-][A-Za-z0-9_-]+\.js""")
                    .findAll(it).map(MatchResult::value).distinct().toList()
            }.orEmpty()

            var selectedToken: String? = null
            var selectedExpiry = 0L
            var selectedScore = Int.MIN_VALUE
            for (path in scripts.take(8)) {
                val script = getText("https://music.apple.com$path", headers = mapOf("User-Agent" to USER_AGENT))
                    ?: continue
                val candidates = Regex("""ey[A-Za-z0-9_-]+\.ey[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
                    .findAll(script).map(MatchResult::value).distinct()
                for (candidate in candidates) {
                    val jwt = parseAppleJwt(candidate) ?: continue
                    if (jwt.second <= lockedNow) continue
                    val score = if (jwt.first) 2 else 1
                    if (score > selectedScore || (score == selectedScore && jwt.second > selectedExpiry)) {
                        selectedToken = candidate
                        selectedExpiry = jwt.second
                        selectedScore = score
                    }
                }
                if (selectedScore == 2) break
            }

            if (selectedToken == null) {
                appleRetryAfterMs = lockedNow + 30L * 60L * 1000L
                return@withLock null
            }
            appleBearer = selectedToken
            appleBearerExpiresAtMs = selectedExpiry
            selectedToken
        }
    }

    private fun parseAppleJwt(token: String): Pair<Boolean, Long>? = runCatching {
        val parts = token.split('.')
        if (parts.size != 3) return null
        val header = String(Base64.getUrlDecoder().decode(parts[0]), Charsets.UTF_8)
        val payload = String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
        val payloadJson = json.parseToJsonElement(payload).jsonObject
        val expiresAt = payloadJson["exp"]?.jsonPrimitive?.longOrNull?.times(1000L) ?: return null
        val isWebPlayer = header.contains("WebPlayKid") || payload.contains("AMPWebPlay")
        isWebPlayer to expiresAt
    }.getOrNull()

    private fun appleAlbumId(song: JsonObject): String? {
        val fromRelationship = song["relationships"]?.jsonObject
            ?.get("albums")?.jsonObject?.get("data")?.jsonArray
            ?.firstOrNull()?.jsonObjectOrNull()?.text("id")
        if (!fromRelationship.isNullOrBlank() && !fromRelationship.startsWith("pl.")) return fromRelationship

        val url = song["attributes"]?.jsonObject?.text("url") ?: return null
        return url.substringAfter("/album/", "")
            .substringBefore('?')
            .substringAfterLast('/')
            .takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    }

    private fun motionUrls(video: JsonObject): Pair<String, String?>? {
        fun link(key: String): String? {
            val asset = video[key] as? JsonObject ?: return null
            return listOf("video", "videoUrl", "hlsUrl", "url")
                .firstNotNullOfOrNull { asset.text(it) }
                ?.takeIf(::isSafeCanvasMediaUrl)
        }
        val square = link("motionDetailSquare") ?: link("motionSquareVideo1x1")
        val raw = link("motionDetailRaw")
        val tall = link("motionDetailTall") ?: link("motionTallVideo3x4")
        val primary = square ?: raw ?: tall ?: return null
        val fallback = listOfNotNull(square, raw, tall).firstOrNull { it != primary }
        return primary to fallback
    }

    private fun isAppleCompilation(name: String): Boolean {
        val normalized = name.lowercase(Locale.ROOT)
        return listOf(
            "playlist", "set list", "essentials", "dj mix", "mixed",
            "apple music", "today's hits", "session",
        ).any(normalized::contains)
    }

    private fun appleHeaders(token: String): Map<String, String> = mapOf(
        "Authorization" to "Bearer $token",
        "Origin" to "https://music.apple.com",
        "Referer" to "https://music.apple.com/",
        "User-Agent" to USER_AGENT,
    )

    private fun appleMediaHeaders(): Map<String, String> = mapOf(
        "Referer" to "https://music.apple.com/",
        "User-Agent" to USER_AGENT,
    )

    suspend fun fetchArtworkImageBytes(url: String): ByteArray? {
        if (!isSafeArtworkImageUrl(url)) return null
        return try {
            val response = client.get(url) {
                header("User-Agent", USER_AGENT)
                header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
            }
            if (response.status.value !in 200..299) return null
            val declaredLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (declaredLength != null && declaredLength > MAX_ARTWORK_IMAGE_BYTES) return null
            response.bodyAsBytes().takeIf { it.isNotEmpty() && it.size <= MAX_ARTWORK_IMAGE_BYTES }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        parameters: Map<String, String> = emptyMap(),
    ): String? {
        if (!isSafeHttpsRequestUrl(url)) return null
        return try {
            val response = client.get(url) {
                headers.forEach { (name, value) -> header(name, value) }
                parameters.forEach { (name, value) -> parameter(name, value) }
            }
            if (response.status.value in 200..299) response.bodyAsText() else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun parseObject(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    private fun exactTrackMatch(
        resultTitle: String,
        resultArtists: List<String>,
        wantedTitle: String,
        wantedArtist: String,
    ): Boolean {
        if (resultTitle.normalizeCanvasText() != wantedTitle.normalizeCanvasText()) return false
        val wanted = splitCanvasArtists(wantedArtist)
        val credited = resultArtists.flatMap(::splitCanvasArtists)
        return wanted.isNotEmpty() && credited.isNotEmpty() &&
            wanted.all { name -> credited.any { it == name } }
    }

    private fun isSafeHttpsRequestUrl(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() && uri.userInfo == null &&
            uri.port in setOf(-1, 443)
    }.getOrDefault(false)

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

    private fun kotlinx.serialization.json.JsonElement.jsonObjectOrNull(): JsonObject? =
        this as? JsonObject

    fun close() {
        client.close()
    }
}
