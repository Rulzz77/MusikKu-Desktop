package id.musikku.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopTextTest {
    @Test
    fun translatesStaticUiTextToEnglish() {
        assertEquals(
            "Search songs, albums, or artists...",
            translateDesktopText("Cari lagu, album, atau artis...", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun keepsIndonesianTextInIndonesianMode() {
        assertEquals(
            "Cari lagu, album, atau artis...",
            translateDesktopText("Cari lagu, album, atau artis...", DesktopLanguage.INDONESIAN),
        )
    }

    @Test
    fun translatesDynamicResultCounts() {
        assertEquals(
            "24 results found",
            translateDesktopText("24 hasil ditemukan", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesDynamicQueueCounts() {
        assertEquals(
            "Open queue, 3 tracks",
            translateDesktopText("Buka antrian, 3 lagu", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesCommonNavigationAndDialogLabels() {
        assertEquals("Search", translateDesktopText("Cari", DesktopLanguage.ENGLISH))
        assertEquals("UP NEXT", translateDesktopText("BERIKUTNYA", DesktopLanguage.ENGLISH))
        assertEquals("Importing", translateDesktopText("Mengimpor", DesktopLanguage.ENGLISH))
        assertEquals("Done", translateDesktopText("Selesai", DesktopLanguage.ENGLISH))
        assertEquals("Turn off", translateDesktopText("Matikan", DesktopLanguage.ENGLISH))
        assertEquals("Open playlist", translateDesktopText("Buka playlist", DesktopLanguage.ENGLISH))
    }

    @Test
    fun translatesDynamicSpotifyAndPlaybackLabels() {
        assertEquals(
            "Save 8 tracks to Library",
            translateDesktopText("Simpan 8 lagu ke Library", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Open queue, 5 tracks",
            translateDesktopText("Buka antrian, 5 lagu", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesPlaybackStatusAndSleepTimerLabels() {
        assertEquals("Paused", translateDesktopText("Dijeda", DesktopLanguage.ENGLISH))
        assertEquals(
            "Getting the YouTube stream...",
            translateDesktopText("Mengambil stream YouTube...", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "After the current track",
            translateDesktopText("Setelah lagu", DesktopLanguage.ENGLISH),
        )
        assertEquals("Set sleep timer", translateDesktopText("Atur sleep timer", DesktopLanguage.ENGLISH))
    }

    @Test
    fun translatesEnglishNavigationAndControlsToIndonesian() {
        assertEquals("Beranda", translateDesktopText("Home", DesktopLanguage.INDONESIAN))
        assertEquals("Jelajahi", translateDesktopText("Explore", DesktopLanguage.INDONESIAN))
        assertEquals("Impor Spotify", translateDesktopText("Spotify Import", DesktopLanguage.INDONESIAN))
        assertEquals("Lagu", translateDesktopText("Songs", DesktopLanguage.INDONESIAN))
        assertEquals("Gelap", translateDesktopText("Dark", DesktopLanguage.INDONESIAN))
        assertEquals("Putar", translateDesktopText("Play", DesktopLanguage.INDONESIAN))
        assertEquals("Jeda", translateDesktopText("Pause", DesktopLanguage.INDONESIAN))
    }

    @Test
    fun translatesDesktopSectionsAndFeatureCardsToIndonesian() {
        assertEquals("EDISI DESKTOP", translateDesktopText("DESKTOP EDITION", DesktopLanguage.INDONESIAN))
        assertEquals("RUANG KERJA", translateDesktopText("WORKSPACE", DesktopLanguage.INDONESIAN))
        assertEquals("MUSIKMU, RUANGMU", translateDesktopText("YOUR MUSIC, YOUR SPACE", DesktopLanguage.INDONESIAN))
        assertEquals("Lirik & terjemahan", translateDesktopText("Lyrics & translation", DesktopLanguage.INDONESIAN))
        assertEquals("Unduhan", translateDesktopText("Download", DesktopLanguage.INDONESIAN))
    }

    @Test
    fun unknownStoredLanguageFallsBackToIndonesian() {
        assertEquals(DesktopLanguage.INDONESIAN, DesktopLanguage.fromStoredValue("fr"))
    }

    @Test
    fun translatesAutoMixSettingsForEnglishUsers() {
        assertEquals(
            "Blend the next track smoothly before the current track ends.",
            translateDesktopText(
                "Campur lagu berikutnya secara halus sebelum lagu saat ini selesai.",
                DesktopLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "Crossfade duration",
            translateDesktopText("Durasi crossfade", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesUnknownTextSafelyWithoutDroppingIt() {
        val unknown = "Pesan baru yang belum memiliki terjemahan."
        assertEquals(unknown, translateDesktopText(unknown, DesktopLanguage.ENGLISH))
    }
}
