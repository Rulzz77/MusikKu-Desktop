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

/** A server-defined group of mood and genre shortcuts returned by YouTube Music Explore. */
data class MusicMoodGenreSection(
    val title: String,
    val items: List<MusicMoodGenre>,
)

/** A category button and the exact browse target returned by YouTube Music. */
data class MusicMoodGenre(
    val title: String,
    val browseId: String,
    val params: String?,
)

/** A public YouTube Music discovery shelf shown on the Desktop Home page. */
data class MusicHomeSection(
    val title: String,
    val entries: List<MusicSearchEntry>,
)
