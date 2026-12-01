package id.musikku.desktop.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.LinkedHashMap

/**
 * On-demand line translation. Results are cached in a bounded process-local LRU.
 * The original timestamps remain untouched; translated text is rendered under
 * the source line so playback synchronization is preserved.
 */
object DesktopLyricsTranslation {
    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 5_000
            socketTimeoutMillis = 10_000
        }
    }
    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > 400
    }

    suspend fun translate(
        lines: List<DesktopLyricLine>,
        targetLanguage: String,
    ): List<String> = coroutineScope {
        val language = targetLanguage.trim().lowercase()
        require(language in SUPPORTED_LANGUAGES) { "Bahasa terjemahan belum didukung." }
        val limiter = Semaphore(2)
        lines.map { line ->
            async {
                if (line.text.isBlank()) return@async ""
                val key = language + "|" + line.text
                val known = synchronized(cache) { cache[key] }
                if (known != null) return@async known

                limiter.withPermit {
                    val translated = request(line.text, language)
                    synchronized(cache) { cache[key] = translated }
                    translated
                }
            }
        }.awaitAll()
    }

    private suspend fun request(text: String, language: String): String {
        val response = client.get(ENDPOINT) {
            parameter("client", "gtx")
            parameter("sl", "auto")
            parameter("tl", language)
            parameter("dt", "t")
            parameter("q", text)
        }
        if (response.status.value !in 200..299) {
            throw IllegalStateException("Layanan terjemahan merespons HTTP ${response.status.value}.")
        }
        val root = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonArray }.getOrNull()
            ?: throw IllegalStateException("Respons terjemahan tidak dapat dibaca.")
        val segments = root.firstOrNull() as? JsonArray
            ?: throw IllegalStateException("Hasil terjemahan kosong.")
        val answer = segments.mapNotNull { segment ->
            runCatching { segment.jsonArray.firstOrNull()?.jsonPrimitive?.content }.getOrNull()
        }.joinToString("")
        return answer.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Layanan terjemahan tidak mengirim teks.")
    }

    fun close() = client.close()

    val SUPPORTED_LANGUAGES = setOf("id", "en")

}
