package id.musikku.desktop.canvas

import java.net.URI
import java.text.Normalizer
import java.util.Locale

internal enum class DesktopCanvasSource {
    APPLE_MUSIC,
    TIDAL,
    COMMUNITY,
}

internal data class DesktopCanvasArtwork(
    val url: String,
    val fallbackUrl: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val source: DesktopCanvasSource,
    val requestHeaders: Map<String, String> = emptyMap(),
) {
    fun matches(wantedTitle: String, wantedArtist: String, wantedAlbum: String?): Boolean {
        val titleMatches = title.isNullOrBlank() ||
            title.normalizeCanvasText() == wantedTitle.normalizeCanvasText()
        val wantedArtists = splitCanvasArtists(wantedArtist)
        val creditedArtists = splitCanvasArtists(artist.orEmpty())
        val artistsMatch = artist.isNullOrBlank() ||
            (wantedArtists.isNotEmpty() && creditedArtists.isNotEmpty() &&
                wantedArtists.all { wanted -> creditedArtists.any { it == wanted } })
        val albumMatches = album.isNullOrBlank() || wantedAlbum.isNullOrBlank() ||
            album.normalizeCanvasText() == wantedAlbum.normalizeCanvasText()
        return titleMatches && artistsMatch && albumMatches
    }
}

internal fun String.normalizeCanvasText(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

internal fun splitCanvasArtists(value: String): List<String> =
    value.split(
        Regex(
            "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
            RegexOption.IGNORE_CASE,
        ),
    ).map(String::normalizeCanvasText).filter(String::isNotBlank)

internal fun isSafeCanvasMediaUrl(raw: String): Boolean = runCatching {
    if (raw.isBlank() || raw.length > 8_192) return false
    val uri = URI(raw)
    uri.scheme.equals("https", ignoreCase = true) &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.port in setOf(-1, 443) &&
        (uri.path.endsWith(".mp4", ignoreCase = true) ||
            uri.path.endsWith(".m3u8", ignoreCase = true))
}.getOrDefault(false)

internal fun isSafeArtworkImageUrl(raw: String): Boolean = runCatching {
    if (raw.isBlank() || raw.length > 8_192) return false
    val uri = URI(raw)
    val path = uri.path.orEmpty()
    uri.scheme.equals("https", ignoreCase = true) &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.port in setOf(-1, 443) &&
        listOf(".jpg", ".jpeg", ".png", ".webp").any { path.endsWith(it, ignoreCase = true) }
}.getOrDefault(false)

internal fun buildTidalCanvasUrl(id: String): String? {
    val parts = id.split('-')
    if (parts.size != 5 || parts.any { !Regex("[A-Za-z0-9]+").matches(it) }) return null
    return "https://resources.tidal.com/videos/${parts.joinToString("/")}/1280x1280.mp4"
        .takeIf(::isSafeCanvasMediaUrl)
}
