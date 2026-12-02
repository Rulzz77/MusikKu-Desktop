package id.musikku.desktop.spotify

import id.musikku.desktop.search.MusicSearchEntry

data class SpotifySourceTrack(
    val title: String,
    val artist: String,
    val durationMs: Long?,
    val album: String?,
    val spotifyId: String?,
    val leadArtist: String?,
    val artistCredits: List<String>,
) {
    val cacheKey: String
        get() = spotifyId?.takeIf(String::isNotBlank)?.let { "spotify:" + it }
            ?: listOf(
                normalizeImportText(title),
                normalizeImportText(artist),
                durationMs?.toString().orEmpty(),
                normalizeImportText(album.orEmpty()),
            ).joinToString("|", prefix = "track:")
}

data class SpotifyImportedItem(
    val source: SpotifySourceTrack,
    val matchedTrack: MusicSearchEntry.Track?,
    val manualMatch: Boolean = false,
    val lookupFailed: Boolean = false,
    val duplicateMatch: Boolean = false,
)

data class SpotifyPlaylistImport(
    val playlistId: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String?,
    val totalTracks: Int,
    val items: List<SpotifyImportedItem>,
) {
    val matchedCount: Int
        get() = items.count { it.matchedTrack != null }

    val unmatchedCount: Int
        get() = items.size - matchedCount
}

internal fun normalizeImportText(value: String): String =
    java.text.Normalizer.normalize(value.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
