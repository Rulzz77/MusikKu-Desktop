package id.musikku.desktop.search

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class MusicSearchParserTest {
    @Test
    fun parsesTrackAndDurationFromResponsiveRow() {
        val page = MusicSearchParser.parse(
            response(
                row(
                    title = "Let Down",
                    videoId = "ZVgHPSyEIqk",
                    subtitle = listOf("Radiohead", "OK Computer", "5:00"),
                ),
            ),
            MusicSearchFilter.SONGS,
        )

        val track = assertIs<MusicSearchEntry.Track>(page.entries.single())
        assertEquals("Let Down", track.title)
        assertEquals("Radiohead", track.artist)
        assertEquals("5:00", track.durationText)
        assertEquals("ZVgHPSyEIqk", track.videoId)
    }

    @Test
    fun excludesVideoRowsAndPodcastEpisodesFromMusicSearch() {
        val page = MusicSearchParser.parse(
            response(
                row(title = "Official Video", videoId = "video-1", subtitle = listOf("Video", "Artist", "3:20"), width = 544, height = 306),
                row(title = "Podcast Episode", videoId = "podcast-1", subtitle = listOf("Episode", "Show", "30:00")),
                row(title = "Catalogue Track", videoId = "audio-1", subtitle = listOf("Song", "Artist", "3:20")),
            ),
            MusicSearchFilter.ALL,
        )

        val tracks = page.entries.filterIsInstance<MusicSearchEntry.Track>()
        assertEquals(listOf("audio-1"), tracks.map { it.videoId })
    }

    @Test
    fun parsesAlbumAndArtistBrowseRows() {
        val json = """
            {
              "contents": {
                "musicResponsiveListItemRenderer": {
                  "navigationEndpoint": {
                    "browseEndpoint": {
                      "browseId": "MPREalbum",
                      "browseEndpointContextSupportedConfigs": {
                        "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ALBUM" }
                      }
                    }
                  },
                  "flexColumns": [
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Album Name" }] } } },
                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist • 2024" }] } } }
                  ]
                },
                "other": {
                  "musicResponsiveListItemRenderer": {
                    "navigationEndpoint": {
                      "browseEndpoint": {
                        "browseId": "UCartist",
                        "browseEndpointContextSupportedConfigs": {
                          "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" }
                        }
                      }
                    },
                    "flexColumns": [
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist Name" }] } } }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val page = MusicSearchParser.parse(Json.parseToJsonElement(json).jsonObject, MusicSearchFilter.ALL)

        val browses = page.entries.filterIsInstance<MusicSearchEntry.Browse>()
        assertEquals(2, browses.size)
        assertEquals(MusicBrowseType.ALBUM, browses[0].type)
        assertEquals(MusicBrowseType.ARTIST, browses[1].type)
    }

    @Test
    fun parsesTrackAndBrowseCardsFromExploreCategoryShelves() {
        val json = """
            {
              "contents": [
                {
                  "musicTwoRowItemRenderer": {
                    "title": {"runs": [{"text": "Song from Mood"}]},
                    "subtitle": {"runs": [{"text": "Song • Example Artist • 3:42"}]},
                    "navigationEndpoint": {"watchEndpoint": {"videoId": "mood-track"}},
                    "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [
                      {"url": "https://example.invalid/song.jpg", "width": 120, "height": 120}
                    ]}}}
                  }
                },
                {
                  "musicTwoRowItemRenderer": {
                    "title": {"runs": [{"text": "Mood Playlist"}]},
                    "subtitle": {"runs": [{"text": "Playlist • 25 songs"}]},
                    "navigationEndpoint": {
                      "browseEndpoint": {
                        "browseId": "VLPLmood",
                        "browseEndpointContextSupportedConfigs": {
                          "browseEndpointContextMusicConfig": {"pageType": "MUSIC_PAGE_TYPE_PLAYLIST"}
                        }
                      }
                    },
                    "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [
                      {"url": "https://example.invalid/playlist.jpg", "width": 544, "height": 544}
                    ]}}}
                  }
                }
              ]
            }
        """.trimIndent()

        val page = MusicSearchParser.parse(Json.parseToJsonElement(json).jsonObject, MusicSearchFilter.ALL)

        val track = assertIs<MusicSearchEntry.Track>(page.entries[0])
        assertEquals("mood-track", track.videoId)
        assertEquals("Example Artist", track.artist)
        assertEquals("3:42", track.durationText)

        val playlist = assertIs<MusicSearchEntry.Browse>(page.entries[1])
        assertEquals("Mood Playlist", playlist.title)
        assertEquals("VLPLmood", playlist.browseId)
        assertEquals(MusicBrowseType.PLAYLIST, playlist.type)
    }

    @Test
    fun ignoresWidescreenMusicVideosFromTwoRowCategoryCards() {
        val json = """
            {
              "musicTwoRowItemRenderer": {
                "title": {"runs": [{"text": "Official Video"}]},
                "subtitle": {"runs": [{"text": "Video • Example Artist • 3:42"}]},
                "navigationEndpoint": {"watchEndpoint": {"videoId": "widescreen-video"}},
                "thumbnailRenderer": {"musicThumbnailRenderer": {"thumbnail": {"thumbnails": [
                  {"url": "https://example.invalid/video.jpg", "width": 544, "height": 306}
                ]}}}
              }
            }
        """.trimIndent()

        val page = MusicSearchParser.parse(Json.parseToJsonElement(json).jsonObject, MusicSearchFilter.ALL)
        assertEquals(emptyList(), page.entries)
    }

    @Test
    fun deduplicatesTracksByVideoIdAndReadsContinuation() {    @Test
    fun deduplicatesTracksByVideoIdAndReadsContinuation() {
        val json = """
            {
              "contents": [
                ${trackRow("Let Down", "track-1", "Song • Radiohead • 5:00")},
                ${trackRow("Let Down duplicate", "track-1", "Song • Radiohead • 5:00")}
              ],
              "continuationItemRenderer": {
                "continuationEndpoint": { "continuationCommand": { "token": "next-page-token" } }
              }
            }
        """.trimIndent()
        val page = MusicSearchParser.parse(Json.parseToJsonElement(json).jsonObject, MusicSearchFilter.SONGS)
        assertEquals(1, page.entries.size)
        assertEquals("next-page-token", page.continuation)
    }

    @Test
    fun filtersAlbumsFromSongsTab() {
        val json = """
            {
              "musicResponsiveListItemRenderer": {
                "navigationEndpoint": {
                  "browseEndpoint": {
                    "browseId": "MPREalbum",
                    "browseEndpointContextSupportedConfigs": {
                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ALBUM" }
                    }
                  }
                },
                "flexColumns": [
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Album Name" }] } } }
                ]
              }
            }
        """.trimIndent()
        val page = MusicSearchParser.parse(Json.parseToJsonElement(json).jsonObject, MusicSearchFilter.SONGS)
        assertEquals(0, page.entries.size)
        assertNull(page.continuation)
    }

    private fun response(vararg rows: String) =
        Json.parseToJsonElement("""{"contents":[${rows.joinToString(",")}] }""").jsonObject

    private fun row(
        title: String,
        videoId: String,
        subtitle: List<String>,
        width: Int = 120,
        height: Int = 120,
    ): String {
        val titleJson = Json.encodeToStringForTest(title)
        val videoIdJson = Json.encodeToStringForTest(videoId)
        val subtitleRuns = subtitle.flatMapIndexed { index, value ->
            if (index == 0) listOf(value) else listOf(" • ", value)
        }
        val subtitleJson = subtitleRuns.joinToString(",") { """{"text":${Json.encodeToStringForTest(it)}}""" }
        return """
            {
              "musicResponsiveListItemRenderer": {
                "playlistItemData": { "videoId": $videoIdJson },
                "flexColumns": [
                  { "musicResponsiveListItemFlexColumnRenderer": {
                    "text": { "runs": [{ "text": $titleJson }] }
                  } },
                  { "musicResponsiveListItemFlexColumnRenderer": {
                    "text": { "runs": [$subtitleJson] }
                  } }
                ],
                "thumbnail": {
                  "musicThumbnailRenderer": {
                    "thumbnail": { "thumbnails": [{
                      "url": "https://example.invalid/cover.jpg",
                      "width": $width,
                      "height": $height
                    }] }
                  }
                }
              }
            }
        """.trimIndent()
    }

    private fun trackRow(title: String, id: String, subtitle: String): String {
        val titleJson = Json.encodeToStringForTest(title)
        val idJson = Json.encodeToStringForTest(id)
        val subtitleJson = Json.encodeToStringForTest(subtitle)
        return """
            {
              "musicResponsiveListItemRenderer": {
                "playlistItemData": { "videoId": $idJson },
                "flexColumns": [
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": $titleJson }] } } },
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": $subtitleJson }] } } }
                ],
                "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [{
                  "url": "https://example.invalid/cover.jpg", "width": 120, "height": 120
                }] } } }
              }
            }
        """.trimIndent()
    }

    private fun Json.encodeToStringForTest(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
