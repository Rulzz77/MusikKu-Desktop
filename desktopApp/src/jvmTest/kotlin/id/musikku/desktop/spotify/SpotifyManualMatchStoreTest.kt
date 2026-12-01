package id.musikku.desktop.spotify

import id.musikku.desktop.search.MusicSearchEntry
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SpotifyManualMatchStoreTest {
    @Test
    fun manualCorrectionsPersistBetweenStoreInstances() {
        val directory = Files.createTempDirectory("musikku-spotify-corrections")
        try {
            val path = directory.resolve("manual-matches.json")
            val source = SpotifySourceTrack(
                title = "Lagu Salah",
                artist = "Artis",
                durationMs = 180000L,
                album = null,
                spotifyId = "spotify-123",
                leadArtist = "Artis",
                artistCredits = listOf("Artis"),
            )
            val chosen = MusicSearchEntry.Track(
                videoId = "youtube-correct",
                title = "Lagu Benar",
                artist = "Artis",
                thumbnailUrl = "https://image.example/thumb.jpg",
                durationText = "3:00",
            )

            SpotifyManualMatchStore(path).put(source.cacheKey, chosen)

            val restored = SpotifyManualMatchStore(path).get(source.cacheKey)
            assertEquals(chosen, restored)
            assertFalse(Files.exists(directory.resolve("manual-matches.json.tmp")))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
