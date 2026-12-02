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
    fun translatesUnknownTextSafelyWithoutDroppingIt() {
        val unknown = "Pesan baru yang belum memiliki terjemahan."
        assertEquals(unknown, translateDesktopText(unknown, DesktopLanguage.ENGLISH))
    }
}
