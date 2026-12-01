package id.musikku.desktop.search

enum class MusicSearchFilter(
    val label: String,
    internal val params: String?,
) {
    ALL("All", null),
    SONGS("Songs", null),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQChAFEAMQBA=="),
}

enum class MusicBrowseType {
    ALBUM,
    ARTIST,
    PLAYLIST,
    OTHER,
}

sealed interface MusicSearchEntry {
    data class Track(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String?,
        val durationText: String?,
    ) : MusicSearchEntry

    data class Browse(
        val browseId: String,
        val title: String,
        val subtitle: String,
        val thumbnailUrl: String?,
        val type: MusicBrowseType,
    ) : MusicSearchEntry
}

data class MusicSearchPage(
    val entries: List<MusicSearchEntry>,
    val continuation: String?,
)
