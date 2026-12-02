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
    fun translatesAutoMixSettingsForEnglishUsers() {
        assertEquals(
            "Blend the next track smoothly before the current track ends.",
            translateDesktopText(
                "Campur lagu berikutnya secara halus sebelum lagu saat ini selesai.",
                DesktopLanguage.ENGLISH,
            ),
        )
    }

    @Test
    fun translatesUnknownTextSafelyWithoutDroppingIt() {
        val unknown = "Pesan baru yang belum memiliki terjemahan."
        assertEquals(unknown, translateDesktopText(unknown, DesktopLanguage.ENGLISH))
    }
}
