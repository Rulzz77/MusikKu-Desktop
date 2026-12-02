package id.musikku.desktop.canvas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopCanvasArtworkTest {
    private fun artwork(
        title: String = "Crazy in Love",
        artist: String = "Beyoncé feat. Jay-Z",
        album: String? = "Dangerously in Love",
    ) = DesktopCanvasArtwork(
        url = "https://cdn.example.com/canvas.mp4",
        title = title,
        artist = artist,
        album = album,
        source = DesktopCanvasSource.COMMUNITY,
    )

    @Test
    fun matchesCaseAccentsAndArtistSeparatorsWithoutChangingTrackIdentity() {
        assertTrue(
            artwork().matches(
                wantedTitle = "CRAZY IN LOVE",
                wantedArtist = "Beyonce, Jay Z",
                wantedAlbum = "Dangerously In Love",
            ),
        )
    }

    @Test
    fun rejectsDifferentTrackByTheSameArtist() {
        assertFalse(
            artwork(title = "Halo").matches(
                wantedTitle = "Crazy in Love",
                wantedArtist = "Beyoncé feat. Jay-Z",
                wantedAlbum = "Dangerously in Love",
            ),
        )
    }

    @Test
    fun rejectsWrongAlbumWhenBothSidesKnowTheAlbum() {
        assertFalse(
            artwork(album = "B'Day").matches(
                wantedTitle = "Crazy in Love",
                wantedArtist = "Beyoncé feat. Jay-Z",
                wantedAlbum = "Dangerously in Love",
            ),
        )
    }

    @Test
    fun allowsUnknownAlbumRatherThanRejectingAnOtherwiseExactTrack() {
        assertTrue(
            artwork(album = null).matches(
                wantedTitle = "Crazy in Love",
                wantedArtist = "Beyonce & Jay-Z",
                wantedAlbum = null,
            ),
        )
    }

    @Test
    fun rejectsNonHttpsAndNonVideoCanvasUrls() {
        assertFalse(isSafeCanvasMediaUrl("http://cdn.example.com/canvas.mp4"))
        assertFalse(isSafeCanvasMediaUrl("file:///C:/Users/music.mp4"))
        assertFalse(isSafeCanvasMediaUrl("https://cdn.example.com/image.jpg"))
        assertFalse(isSafeCanvasMediaUrl("https://user:pass@cdn.example.com/canvas.mp4"))
        assertTrue(isSafeCanvasMediaUrl("https://cdn.example.com/canvas.mp4?token=abc"))
        assertTrue(isSafeCanvasMediaUrl("https://cdn.example.com/playlist.m3u8"))
    }

    @Test
    fun validatesFallbackArtworkImagesAsSecureImageUrls() {
        assertTrue(isSafeArtworkImageUrl("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg"))
        assertTrue(isSafeArtworkImageUrl("https://cdn.example.com/cover.webp"))
        assertFalse(isSafeArtworkImageUrl("http://cdn.example.com/cover.jpg"))
        assertFalse(isSafeArtworkImageUrl("https://cdn.example.com/clip.mp4"))
        assertFalse(isSafeArtworkImageUrl("file:///C:/cover.jpg"))
    }

    @Test
    fun buildsTidalCdnUrlOnlyForFiveSafeIdParts() {
        assertEquals(
            "https://resources.tidal.com/videos/abc/def/ghi/jkl/mno/1280x1280.mp4",
            buildTidalCanvasUrl("abc-def-ghi-jkl-mno"),
        )
        assertNull(buildTidalCanvasUrl("abc-def"))
        assertNull(buildTidalCanvasUrl("abc-def-ghi-jkl-.."))
    }

    @Test
    fun storesOnlyAValidRemoteUrlAsArtwork() {
        val valid = artwork()
        assertNotNull(valid.url.takeIf(::isSafeCanvasMediaUrl))
    }
}
