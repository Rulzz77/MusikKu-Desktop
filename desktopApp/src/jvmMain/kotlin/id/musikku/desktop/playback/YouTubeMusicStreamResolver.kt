package id.musikku.desktop.playback

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.net.URI

/**
 * Guest-only direct YouTube audio resolver for the Windows MPV backend.
 *
 * The InnerTube session is intentionally never given a Google cookie or
 * account token. InnerTubeX performs the player/cipher work and returns a
 * direct media URL plus the request headers bound to that URL.
 *
 * The signed media URL is cached only in memory and only until shortly before
 * the server expiry. A failed MPV open invalidates it so the caller can resolve
 * a fresh URL and retry once.
 */
internal object YouTubeMusicStreamResolver {
    private const val RESOLVE_TIMEOUT_MS = 45_000L
    private const val URL_EXPIRY_SAFETY_MS = 30_000L
    private const val MINIMUM_URL_LIFETIME_MS = 15_000L
    private const val FALLBACK_CACHE_TTL_MS = 3 * 60 * 1000L
    private val VIDEO_ID_PATTERN = Regex("[A-Za-z0-9_-]{11}")

    private val httpClient = HttpClient(OkHttp)
    private val innerTube = InnerTube(httpClient).apply {
        // Search and playback use the Indonesia catalogue without signing in.
        locale = YouTubeLocale(gl = "ID", hl = "id")
    }
    private val configStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = PlayerConfigRepository.disabled(),
    )
    private val cipherService = YouTubeCipherService(httpClient, configStore)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(
            httpClient = httpClient,
            innerTube = innerTube,
            remotePlayerConfigStore = configStore,
            cipherService = cipherService,
        ),
        cipherService = cipherService,
        innerTube = innerTube,
    )

    private val resolveMutex = Mutex()
    private val cache = StreamUrlCache()

    suspend fun resolve(videoId: String): ResolvedYouTubeAudio = resolveMutex.withLock {
        require(VIDEO_ID_PATTERN.matches(videoId)) { "ID lagu YouTube tidak valid." }
        cache.get(videoId)?.let { return@withLock it }

        val extracted = try {
            withTimeout(RESOLVE_TIMEOUT_MS) {
                extractor.extract(
                    videoId = videoId,
                    hints = ContentHints(wantVideo = false).withStreamCapabilities(
                        allowHls = false,
                        allowSabr = false,
                        allowBoundedRange = false,
                        allowProgressive = false,
                    ),
                    audioQuality = AudioQuality.HIGH,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: StreamResolveException) {
            throw IllegalStateException(error.toUserMessage(), error)
        } catch (error: Exception) {
            throw IllegalStateException(
                error.message?.takeIf(String::isNotBlank)
                    ?: "Gagal mengambil stream audio YouTube.",
                error,
            )
        } ?: throw IllegalStateException("YouTube tidak menyediakan stream audio untuk lagu ini.")

        val uri = try {
            URI(extracted.audioUrl)
        } catch (error: Exception) {
            throw IllegalStateException("YouTube mengembalikan alamat stream yang tidak valid.", error)
        }
        val host = uri.host?.lowercase()
        val isGoogleVideoHost = host == "googlevideo.com" || host?.endsWith(".googlevideo.com") == true
        require(uri.scheme.equals("https", ignoreCase = true) && isGoogleVideoHost && uri.userInfo == null) {
            "Alamat stream tidak berasal dari server media YouTube yang diharapkan."
        }
        require(extracted.sabrBootstrap == null) {
            "Stream memakai transport SABR yang belum didukung player Desktop."
        }

        val now = System.currentTimeMillis()
        val serverExpiry = extracted.expiresAt?.toEpochMilliseconds()
        if (serverExpiry != null && serverExpiry <= now + MINIMUM_URL_LIFETIME_MS) {
            throw IllegalStateException("Link stream YouTube hampir kedaluwarsa. Coba putar lagi.")
        }
        val cacheUntil = serverExpiry
            ?.minus(URL_EXPIRY_SAFETY_MS)
            ?.coerceAtLeast(now + MINIMUM_URL_LIFETIME_MS)
            ?: (now + FALLBACK_CACHE_TTL_MS)

        ResolvedYouTubeAudio(
            videoId = videoId,
            url = extracted.audioUrl,
            headers = extracted.headers,
            bitrate = extracted.bitrate,
            mimeType = extracted.mimeType,
            cacheUntilEpochMs = cacheUntil,
        ).also(cache::put)
    }

    fun invalidate(videoId: String) = cache.invalidate(videoId)

    fun close() {
        cache.clear()
        innerTube.close()
        httpClient.close()
    }

    private fun StreamResolveException.toUserMessage(): String = when (reason) {
        StreamResolveException.Reason.NO_PLAYABLE_STREAM ->
            "Stream audio tidak tersedia untuk lagu ini."
        StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ->
            "YouTube membatasi pemutaran lagu ini."
        StreamResolveException.Reason.UNAVAILABLE ->
            "Lagu ini tidak tersedia di wilayah atau katalog YouTube."
        StreamResolveException.Reason.AGE_RESTRICTED ->
            "Lagu ini memerlukan verifikasi usia dari YouTube."
        StreamResolveException.Reason.NO_MUSIC_VIDEO ->
            "Versi audio lagu ini tidak ditemukan."
        StreamResolveException.Reason.NETWORK ->
            "Koneksi ke YouTube gagal. Periksa internet lalu coba lagi."
        StreamResolveException.Reason.UNKNOWN ->
            message?.takeIf(String::isNotBlank) ?: "YouTube gagal menyediakan stream audio."
    }
}
