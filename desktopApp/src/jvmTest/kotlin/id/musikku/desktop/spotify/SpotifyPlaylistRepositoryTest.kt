package id.musikku.desktop.spotify

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyPlaylistRepositoryTest {
    private val validId = "1234567890123456789012"

    @Test
    fun extractsPlaylistIdFromUrlAndSpotifyUri() {
        assertEquals(
            validId,
            SpotifyPlaylistRepository.extractPlaylistId(
                "https://open.spotify.com/playlist/" + validId + "?si=abc",
            ),
        )
        assertEquals(
            validId,
            SpotifyPlaylistRepository.extractPlaylistId("spotify:playlist:" + validId),
        )
    }

    @Test
    fun rejectsForeignHostsAndInvalidPlaylistIds() {
        assertNull(
            SpotifyPlaylistRepository.extractPlaylistId(
                "https://open.spotify.com.evil.example/playlist/" + validId,
            ),
        )
        assertNull(
            SpotifyPlaylistRepository.extractPlaylistId(
                "https://example.com/playlist/" + validId,
            ),
        )
        assertNull(
            SpotifyPlaylistRepository.extractPlaylistId(
                "https://open.spotify.com/track/" + validId,
            ),
        )
        assertNull(SpotifyPlaylistRepository.extractPlaylistId("not a URL"))
    }

    @Test
    fun parsesPublicEmbedMetadataAndStructuredArtistCredits() = runBlocking {
        val payload = """
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Lagu Favorit",
                        "description": "Daftar pilihan",
                        "totalCount": 1,
                        "images": [{"url": "https://image.example/cover.jpg"}],
                        "trackList": [{
                          "title": "Contoh Lagu",
                          "uri": "spotify:track:track-123",
                          "durationMs": 205000,
                          "artists": [{"name": "Artis Satu"}, {"name": "Artis Dua"}],
                          "album": {"name": "Album Contoh"}
                        }]
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val page = SpotifyPlaylistRepository.parseEmbedJson(payload, validId)

        assertEquals("Lagu Favorit", page.title)
        assertEquals("Daftar pilihan", page.description)
        assertEquals(1, page.totalTracks)
        assertEquals("https://image.example/cover.jpg", page.thumbnailUrl)
        assertEquals(1, page.tracks.size)
        assertEquals("Contoh Lagu", page.tracks.single().title)
        assertEquals("Artis Satu, Artis Dua", page.tracks.single().artist)
        assertEquals("Artis Satu", page.tracks.single().leadArtist)
        assertEquals(listOf("Artis Satu", "Artis Dua"), page.tracks.single().artistCredits)
        assertEquals(205000L, page.tracks.single().durationMs)
        assertEquals("Album Contoh", page.tracks.single().album)
        assertEquals("track-123", page.tracks.single().spotifyId)
    }
}
