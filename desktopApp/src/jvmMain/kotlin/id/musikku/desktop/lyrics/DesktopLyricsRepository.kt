package id.musikku.desktop.lyrics

import id.musikku.desktop.playback.PlaybackQueueItem
import id.musikku.desktop.playback.PlaybackSource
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CancellationException
import java.io.File
import java.text.Normalizer
import kotlin.math.abs

data class DesktopLyricLine(
    val timeMs: Long,
    val text: String,
    val endMs: Long? = null,
)

data class DesktopLyricsResult(
    val source: String,
    val lines: List<DesktopLyricLine>,
)

object DesktopLyricsRepository {
    private const val BASE_URL = "https://lrclib.net/api"
    private const val USER_AGENT = "MusikKu Desktop/0.1"
    private val stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{2,3}))?]""")
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 4_000
            socketTimeoutMillis = 8_000
        }
    }

    suspend fun fetch(track: PlaybackQueueItem): DesktopLyricsResult? {
        if (track.source == PlaybackSource.LOCAL_FILE) {
            readSidecar(track.sourceId)?.let { return DesktopLyricsResult("File .lrc", it) }
        }

        val title = cleanTitle(track.title)
        val artist = track.artist.trim()
        val durationMs = parseDurationMs(track.durationText)
        if (title.isBlank() || artist.isBlank() || artist.equals("file lokal", true)) return null

        val exact = runCatching { fetchExact(title, artist, durationMs) }
            .recoverCatching { error ->
                if (error is CancellationException) throw error
                null
            }.getOrNull()
        if (!exact.isNullOrEmpty()) {
            return DesktopLyricsResult("LRCLIB", exact)
        }

        val fallback = runCatching { search(title, artist, durationMs) }
            .recoverCatching { error ->
                if (error is CancellationException) throw error
                null
            }.getOrNull()
        return fallback?.takeIf { it.isNotEmpty() }?.let { DesktopLyricsResult("LRCLIB", it) }
    }

    private suspend fun fetchExact(
        title: String,
        artist: String,
        durationMs: Long?,
    ): List<DesktopLyricLine>? {
        val response = client.get("$BASE_URL/get") {
            parameter("track_name", title)
            parameter("artist_name", artist)
            durationMs?.let { parameter("duration", (it / 1_000L).toString()) }
            header("User-Agent", USER_AGENT)
        }
        if (response.status.value !in 200..299) return null
        val root = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject }.getOrNull()
            ?: return null
        val candidateTitle = root.string("trackName")
        val candidateArtist = root.string("artistName")
        val candidateDuration = root.double("duration")?.let { (it * 1_000L).toLong() }
        if (!candidateMatches(title, artist, durationMs, candidateTitle, candidateArtist, candidateDuration)) {
            return null
        }
        return root.string("syncedLyrics")?.let(::parseLrc)
    }

    private suspend fun search(
        title: String,
        artist: String,
        durationMs: Long?,
    ): List<DesktopLyricLine>? {
        val response = client.get("$BASE_URL/search") {
            parameter("track_name", title)
            parameter("artist_name", artist)
            header("User-Agent", USER_AGENT)
        }
        if (response.status.value !in 200..299) return null
        val hits = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonArray }.getOrNull()
            ?: return null

        val best = hits.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val candidateTitle = item.string("trackName")
            val candidateArtist = item.string("artistName")
            val candidateDuration = item.double("duration")?.let { (it * 1_000L).toLong() }
            val synced = item.string("syncedLyrics")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            if (!candidateMatches(title, artist, durationMs, candidateTitle, candidateArtist, candidateDuration)) {
                return@mapNotNull null
            }
            val gap = if (durationMs != null && candidateDuration != null) abs(durationMs - candidateDuration) else Long.MAX_VALUE
            gap to synced
        }.minByOrNull { it.first } ?: return null

        return parseLrc(best.second)
    }

    internal fun parseLrc(content: String): List<DesktopLyricLine> {
        val parsed = content.lineSequence().mapNotNull { row ->
            val stamps = stamp.findAll(row).toList()
            if (stamps.isEmpty()) return@mapNotNull null
            val text = row.substring(stamps.last().range.last + 1)
                .replace(Regex("""<\d{1,3}:\d{2}[.:]\d{2,3}>"""), "")
                .replace(Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{2,3})?]"""), "")
                .trim()
            if (text.isBlank()) return@mapNotNull null
            stamps.map { match ->
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3]
                val fractionMs = when (fraction.length) {
                    2 -> fraction.toLong() * 10L
                    3 -> fraction.toLong()
                    else -> 0L
                }
                DesktopLyricLine(minutes * 60_000L + seconds * 1_000L + fractionMs, text)
            }
        }.flatten().sortedBy { it.timeMs }.distinctBy { it.timeMs to it.text }.toList()

        return parsed.mapIndexed { index, line ->
            val next = parsed.getOrNull(index + 1)?.timeMs
            line.copy(endMs = next?.takeIf { it > line.timeMs } ?: (line.timeMs + DEFAULT_LINE_DURATION_MS))
        }
    }

    private fun readSidecar(audioPath: String): List<DesktopLyricLine>? {
        val audio = File(audioPath)
        if (!audio.isFile) return null
        val sidecar = File(audio.parentFile, audio.nameWithoutExtension + ".lrc")
        if (!sidecar.isFile || !sidecar.canRead() || sidecar.length() > MAX_SIDECAR_BYTES) return null
        return runCatching { parseLrc(sidecar.readText(Charsets.UTF_8)) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    fun cleanTitle(value: String): String {
        val removeCredits = value
            .replace(Regex("""\s*[(\[]\s*(feat|ft|featuring|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+(feat|ft|featuring)\.?\s+.*$""", RegexOption.IGNORE_CASE), " ")
            .replace(
                Regex("""\s*[(\[]\s*(official\s*)?(music\s*)?(video|audio|lyrics?|visuali[sz]er|hd|hq|4k)\s*[)\]]""", RegexOption.IGNORE_CASE),
                " ",
            )
        return removeCredits.replace(Regex("\\s+"), " ").trim().trimEnd('-', '–', '—', ',').trim()
            .ifBlank { value.trim() }
    }

    internal fun candidateMatches(
        wantedTitle: String,
        wantedArtist: String,
        wantedDurationMs: Long?,
        candidateTitle: String?,
        candidateArtist: String?,
        candidateDurationMs: Long?,
    ): Boolean {
        val wanted = titleIdentity(wantedTitle)
        val found = titleIdentity(candidateTitle.orEmpty())
        if (wanted.isBlank() || wanted != found) return false

        val wantedArtists = artistIdentities(wantedArtist)
        val foundArtists = artistIdentities(candidateArtist.orEmpty())
        if (wantedArtists.isEmpty() || foundArtists.isEmpty() || wantedArtists.intersect(foundArtists).isEmpty()) {
            return false
        }

        if (wantedDurationMs != null && candidateDurationMs != null) {
            val tolerance = maxOf(12_000L, wantedDurationMs / 40L)
            if (abs(wantedDurationMs - candidateDurationMs) > tolerance) return false
        }
        return true
    }

    private fun titleIdentity(value: String): String = Normalizer.normalize(
        cleanTitle(value),
        Normalizer.Form.NFD,
    ).replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun artistIdentities(value: String): Set<String> =
        value.replace(Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE), "")
            .split(Regex("""\s*(?:,|&|;|/|\band\b|\bfeat\.?\b|\bft\.?\b)\s*""", RegexOption.IGNORE_CASE))
            .map(::titleIdentity)
            .filter(String::isNotBlank)
            .toSet()

    private fun parseDurationMs(value: String?): Long? {
        val parts = value?.split(':')?.mapNotNull(String::toLongOrNull) ?: return null
        if (parts.size !in 2..3 || parts.any { it < 0 }) return null
        return if (parts.size == 2) (parts[0] * 60L + parts[1]) * 1_000L
        else (parts[0] * 3_600L + parts[1] * 60L + parts[2]) * 1_000L
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    private fun JsonObject.double(key: String): Double? =
        this[key]?.let { runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() }

    fun close() = client.close()

    private const val DEFAULT_LINE_DURATION_MS = 6_000L
    private const val MAX_SIDECAR_BYTES = 2L * 1024L * 1024L
}
