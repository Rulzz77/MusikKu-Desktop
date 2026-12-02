package id.musikku.desktop.search

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Small, defensive parser for the WEB_REMIX search response.
 *
 * It intentionally models only what Desktop Search needs. Parsing is kept
 * separate from HTTP so response-shape changes can be covered with fixtures.
 */
internal object MusicSearchParser {
    fun parse(response: JsonObject, filter: MusicSearchFilter): MusicSearchPage {
        val entries = mutableListOf<MusicSearchEntry>()
        val seen = HashSet<String>()

        collectRenderers(response, "musicCardShelfRenderer").forEach { card ->
            parseCard(card)?.let { entry ->
                if (accept(entry, filter) && seen.add(entry.identity())) entries += entry
            }
        }

        collectRenderers(response, "musicResponsiveListItemRenderer").forEach { renderer ->
            val browse = parseBrowse(renderer)
            val entry = browse ?: parseTrack(renderer)
            if (entry != null && accept(entry, filter) && seen.add(entry.identity())) {
                entries += entry
            }
        }

        collectRenderers(response, "musicTwoRowItemRenderer").forEach { renderer ->
            val entry = parseTwoRowItem(renderer)
            if (entry != null && accept(entry, filter) && seen.add(entry.identity())) {
                entries += entry
            }
        }

        return MusicSearchPage(entries, continuationToken(response))
    }

    /**
     * Parse the server-authored mood and genre grids returned by the WEB_REMIX browse endpoint.
     * The first "For you" grid can repeat buttons shown again in the genre sections, so it is
     * omitted along with any earlier section that only duplicates later category targets.
     */
    fun parseMoodAndGenres(response: JsonObject): List<MusicMoodGenreSection> {
        val sections = response.obj("contents")
            .obj("singleColumnBrowseResultsRenderer")
            .array("tabs")
            ?.firstOrNull()
            .obj("tabRenderer")
            .obj("content")
            .obj("sectionListRenderer")
            .array("contents")
            .orEmpty()

        val parsed = sections.mapNotNull { section ->
            val grid = section.obj("gridRenderer") ?: return@mapNotNull null
            val title = grid.obj("header")
                .obj("gridHeaderRenderer")
                .obj("title")
                .runs()
            val items = grid.array("items").orEmpty().mapNotNull { item ->
                val button = item.obj("musicNavigationButtonRenderer") ?: return@mapNotNull null
                val endpoint = button.obj("clickCommand").obj("browseEndpoint")
                    ?: button.obj("navigationEndpoint").obj("browseEndpoint")
                    ?: return@mapNotNull null
                val browseId = endpoint.str("browseId")?.takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val label = button.obj("buttonText").runs().takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                MusicMoodGenre(
                    title = label,
                    browseId = browseId,
                    params = endpoint.str("params"),
                )
            }
            if (title.isBlank() || items.isEmpty()) null else MusicMoodGenreSection(title, items)
        }

        return parsed.filterIndexed { index, section ->
            val laterTargets = parsed.drop(index + 1)
                .flatMapTo(HashSet()) { it.items.map { item -> item.browseId to item.params } }
            val containsDuplicateShortcut = section.items.any {
                (it.browseId to it.params) in laterTargets
            }
            !containsDuplicateShortcut && !section.title.equals("For you", ignoreCase = true)
        }
    }

    private fun accept(entry: MusicSearchEntry, filter: MusicSearchFilter): Boolean = when (filter) {
        MusicSearchFilter.ALL -> true
        MusicSearchFilter.SONGS -> entry is MusicSearchEntry.Track
        MusicSearchFilter.ALBUMS -> entry is MusicSearchEntry.Browse && entry.type == MusicBrowseType.ALBUM
        MusicSearchFilter.ARTISTS -> entry is MusicSearchEntry.Browse && entry.type == MusicBrowseType.ARTIST
        MusicSearchFilter.PLAYLISTS -> entry is MusicSearchEntry.Browse && entry.type == MusicBrowseType.PLAYLIST
    }

    private fun MusicSearchEntry.identity(): String = when (this) {
        is MusicSearchEntry.Track -> "track:$videoId"
        is MusicSearchEntry.Browse -> "browse:$browseId"
    }

    private fun parseTwoRowItem(renderer: JsonObject): MusicSearchEntry? {
        val title = renderer.obj("title").runs().trim()
        if (title.isBlank()) return null

        val endpoint = renderer.obj("navigationEndpoint")
        val browseEndpoint = endpoint.obj("browseEndpoint")
        val rawBrowseId = browseEndpoint.str("browseId")
        val browseId = rawBrowseId?.takeUnless { it.startsWith("MPED") }
        val videoId = endpoint.obj("watchEndpoint").str("videoId")
            ?: rawBrowseId?.takeIf { it.startsWith("MPED") }?.removePrefix("MPED")
        val subtitle = renderer.obj("subtitle").runs()
        val parts = subtitle.split(BULLET).map(String::trim).filter(String::isNotBlank)
        val rowType = parts.firstOrNull().orEmpty()
        val pageType = browseEndpoint.obj("browseEndpointContextSupportedConfigs")
            .obj("browseEndpointContextMusicConfig").str("pageType").orEmpty()
        if (isPodcast(rowType) || "PODCAST" in pageType || "NON_MUSIC_AUDIO_TRACK" in pageType) return null

        val thumbnail = renderer.obj("thumbnailRenderer")
            .obj("musicThumbnailRenderer")
            .obj("thumbnail")
            .array("thumbnails")
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .maxByOrNull { it.int("width") ?: 0 }
        val thumbnailUrl = thumbnail?.str("url")
        val width = thumbnail?.int("width")
        val height = thumbnail?.int("height")

        if (browseId != null) {
            return browseFromEndpoint(
                endpoint = browseEndpoint,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumbnailUrl,
            )
        }

        if (videoId.isNullOrBlank() || isVideo(rowType, width, height) ||
            renderer.str("aspectRatio")?.contains("16_9") == true
        ) return null

        return MusicSearchEntry.Track(
            videoId = videoId,
            title = title,
            artist = artistFrom(parts),
            thumbnailUrl = thumbnailUrl,
            durationText = parts.firstOrNull { DURATION.matches(it) },
        )
    }

    private fun parseCard(card: JsonObject): MusicSearchEntry? {    private fun parseCard(card: JsonObject): MusicSearchEntry? {
        val tap = card.obj("onTap")
        val endpoint = tap.obj("browseEndpoint")
        if (endpoint != null) {
            return browseFromEndpoint(
                endpoint = endpoint,
                title = card.obj("title").runs().ifBlank { card.str("title").orEmpty() },
                subtitle = card.obj("subtitle").runs(),
                thumbnailUrl = card.thumbnailUrl(),
            )
        }

        val videoId = tap.obj("watchEndpoint").str("videoId") ?: return null
        val title = card.obj("title").runs().ifBlank { card.str("title").orEmpty() }
        if (title.isBlank()) return null
        val parts = card.obj("subtitle").runs().split(BULLET).map(String::trim).filter(String::isNotBlank)
        val rowType = parts.firstOrNull().orEmpty()
        if (isPodcast(rowType)) return null
        val thumbnail = card.thumbnail()
        if (isVideo(rowType, thumbnail.width, thumbnail.height)) return null

        return MusicSearchEntry.Track(
            videoId = videoId,
            title = title,
            artist = artistFrom(parts),
            thumbnailUrl = thumbnail.url,
            durationText = parts.firstOrNull { DURATION.matches(it) },
        )
    }

    private fun parseBrowse(renderer: JsonObject): MusicSearchEntry.Browse? {
        val endpoint = renderer.obj("navigationEndpoint").obj("browseEndpoint") ?: return null
        val columns = renderer.array("flexColumns").orEmpty()
        val title = columns.getOrNull(0)
            .obj("musicResponsiveListItemFlexColumnRenderer")
            .obj("text").runs()
            .ifBlank { renderer.obj("title").runs() }
        if (title.isBlank()) return null
        val subtitle = columns.getOrNull(1)
            .obj("musicResponsiveListItemFlexColumnRenderer")
            .obj("text").runs()
            .ifBlank { renderer.obj("subtitle").runs() }

        return browseFromEndpoint(
            endpoint = endpoint,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = renderer.thumbnailUrl(),
        )
    }

    private fun browseFromEndpoint(
        endpoint: JsonObject,
        title: String,
        subtitle: String,
        thumbnailUrl: String?,
    ): MusicSearchEntry.Browse? {
        val browseId = endpoint.str("browseId")?.takeIf(String::isNotBlank) ?: return null
        if (title.isBlank() || VIDEO_WORD.containsMatchIn(title) || VIDEO_WORD.containsMatchIn(subtitle)) return null

        val pageType = endpoint.obj("browseEndpointContextSupportedConfigs")
            .obj("browseEndpointContextMusicConfig")
            .str("pageType")
            .orEmpty()

        if ("PODCAST" in pageType || "NON_MUSIC_AUDIO_TRACK" in pageType) return null

        val type = when {
            "ALBUM" in pageType -> MusicBrowseType.ALBUM
            "ARTIST" in pageType -> MusicBrowseType.ARTIST
            "PLAYLIST" in pageType -> MusicBrowseType.PLAYLIST
            else -> MusicBrowseType.OTHER
        }
        return MusicSearchEntry.Browse(browseId, title, subtitle, thumbnailUrl, type)
    }

    private fun parseTrack(renderer: JsonObject): MusicSearchEntry.Track? {
        val columns = renderer.array("flexColumns").orEmpty()
        val titleColumn = columns.getOrNull(0)
            .obj("musicResponsiveListItemFlexColumnRenderer")
            .obj("text")
        val titleRuns = titleColumn.array("runs").orEmpty()
        val title = titleColumn.runs().ifBlank { renderer.obj("title").runs() }
        if (title.isBlank()) return null

        val videoId = renderer.obj("playlistItemData").str("videoId")
            ?: titleRuns.firstNotNullOfOrNull { it.obj("navigationEndpoint").obj("watchEndpoint").str("videoId") }
            ?: renderer.obj("overlay")
                .obj("musicItemThumbnailOverlayRenderer")
                .obj("content")
                .obj("musicPlayButtonRenderer")
                .obj("playNavigationEndpoint")
                .obj("watchEndpoint")
                .str("videoId")
            ?: renderer.obj("onTap").obj("watchEndpoint").str("videoId")
            ?: renderer.obj("navigationEndpoint").obj("watchEndpoint").str("videoId")
            ?: return null

        val subtitle = columns.getOrNull(1)
            .obj("musicResponsiveListItemFlexColumnRenderer")
            .obj("text").runs()
        val parts = subtitle.split(BULLET).map(String::trim).filter(String::isNotBlank)
        val rowType = parts.firstOrNull().orEmpty()
        if (isPodcast(rowType) || isPodcastType(renderer)) return null

        val thumbnail = renderer.thumbnail()
        if (isVideo(rowType, thumbnail.width, thumbnail.height)) return null

        val fixedDuration = renderer.array("fixedColumns").orEmpty().firstNotNullOfOrNull { fixed ->
            fixed.obj("musicResponsiveListItemFixedColumnRenderer").obj("text").runs()
                .takeIf { DURATION.matches(it) }
        }

        return MusicSearchEntry.Track(
            videoId = videoId,
            title = title,
            artist = artistFrom(parts),
            thumbnailUrl = thumbnail.url,
            durationText = parts.firstOrNull { DURATION.matches(it) } ?: fixedDuration,
        )
    }

    private fun artistFrom(parts: List<String>): String {
        val typeMarkers = setOf("song", "video", "single", "album", "playlist", "artist", "episode")
        val values = if (parts.firstOrNull()?.lowercase() in typeMarkers) parts.drop(1) else parts
        return values.firstOrNull { part ->
            part.lowercase() !in typeMarkers &&
                !DURATION.matches(part) &&
                !YEAR.matches(part) &&
                !TALLY.matches(part)
        } ?: "Unknown artist"
    }


    private fun isPodcast(rowType: String): Boolean =
        rowType.equals("episode", ignoreCase = true)

    private fun isPodcastType(renderer: JsonObject): Boolean {
        val musicVideoType = renderer.obj("navigationEndpoint")
            .obj("watchEndpoint")
            .obj("watchEndpointMusicSupportedConfigs")
            .obj("watchEndpointMusicConfig")
            .str("musicVideoType")
            .orEmpty()
        return "PODCAST" in musicVideoType
    }

    private fun isVideo(rowType: String, width: Int?, height: Int?): Boolean {
        if (rowType.equals("video", ignoreCase = true)) return true
        return width != null && height != null && width > height * 1.15f
    }

    fun continuationToken(root: JsonElement): String? {
        val endpoint = collectRenderers(root, "continuationItemRenderer").firstOrNull()
            .obj("continuationEndpoint")
        endpoint.obj("continuationCommand").str("token")?.let { return it }
        endpoint.obj("commandExecutorCommand")
            .array("commands")
            ?.firstNotNullOfOrNull { it.obj("continuationCommand").str("token") }
            ?.let { return it }
        return collectRenderers(root, "nextContinuationData")
            .firstNotNullOfOrNull { it.str("continuation") }
    }

    private fun collectRenderers(root: JsonElement, name: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(node: JsonElement) {
            when (node) {
                is JsonObject -> {
                    (node[name] as? JsonObject)?.let(out::add)
                    node.values.forEach(::walk)
                }
                is JsonArray -> node.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return out
    }

    private data class Thumbnail(val url: String?, val width: Int?, val height: Int?)

    private fun JsonObject.thumbnail(): Thumbnail {
        val thumbnails = obj("thumbnail")
            .obj("musicThumbnailRenderer")
            .obj("thumbnail")
            .array("thumbnails")
            .orEmpty()
        val best = thumbnails
            .mapNotNull { it as? JsonObject }
            .maxByOrNull { it.int("width") ?: 0 }
        return Thumbnail(best?.str("url"), best?.int("width"), best?.int("height"))
    }

    private fun JsonObject.thumbnailUrl(): String? = thumbnail().url

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = str(key)?.toIntOrNull()

    private fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
    private fun JsonElement?.array(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
    private fun JsonElement?.str(key: String): String? =
        ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

    private fun JsonElement?.runs(): String {
        val runs = (this as? JsonObject)?.get("runs") as? JsonArray ?: return ""
        return runs.mapNotNull { item ->
            (item as? JsonObject)?.get("text")?.let { (it as? JsonPrimitive)?.contentOrNull }
        }.joinToString("")
    }

    private val BULLET = Regex("\\s*•\\s*")
    private val DURATION = Regex("(?:\\d{1,2}:)?\\d{1,2}:\\d{2}")
    private val YEAR = Regex("(?:19|20)\\d{2}")
    private val TALLY = Regex("[\\d,.]+\\s*(?:views|plays|listeners)", RegexOption.IGNORE_CASE)
    private val VIDEO_WORD = Regex("\\bvideos?\\b", RegexOption.IGNORE_CASE)
}
