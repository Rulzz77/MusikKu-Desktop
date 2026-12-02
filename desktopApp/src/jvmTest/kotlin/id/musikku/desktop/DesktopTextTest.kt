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
    fun translatesListenTogetherPageForEnglishUsers() {
        assertEquals("LISTEN TOGETHER", translateDesktopText("DENGARKAN MUSIK BERSAMA", DesktopLanguage.ENGLISH))
        assertEquals("Display name", translateDesktopText("Nama yang ditampilkan", DesktopLanguage.ENGLISH))
        assertEquals("Create room", translateDesktopText("Buat room baru", DesktopLanguage.ENGLISH))
        assertEquals("Join now", translateDesktopText("Gabung sekarang", DesktopLanguage.ENGLISH))
        assertEquals("Room created successfully.", translateDesktopText("Room berhasil dibuat.", DesktopLanguage.ENGLISH))
    }

    @Test
    fun translatesListenTogetherNavigationForIndonesianUsers() {
        assertEquals("Dengar Bareng", translateDesktopText("Listen Together", DesktopLanguage.INDONESIAN))
        assertEquals("DENGARKAN BERSAMA", translateDesktopText("LISTEN WITH FRIENDS", DesktopLanguage.INDONESIAN))
    }

    @Test
    fun translatesDynamicPartyMemberCounts() {
        assertEquals(
            "3 / 5 members",
            translateDesktopText("3 / 5 anggota", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesSharedPartyQueueLabels() {
        assertEquals("Room queue", translateDesktopText("Antrean room", DesktopLanguage.ENGLISH))
        assertEquals("6 tracks", translateDesktopText("6 lagu", DesktopLanguage.ENGLISH))
        assertEquals("PLAYING", translateDesktopText("DIPUTAR", DesktopLanguage.ENGLISH))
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
    @Test
    fun translatesListenTogetherQrInviteControls() {
        assertEquals(
            "Scan QR from image",
            translateDesktopText("Pindai QR dari gambar", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "The invite QR was read. The code and server are ready.",
            translateDesktopText(
                "QR undangan berhasil dibaca. Kode dan server siap digunakan.",
                DesktopLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "Invite link copied.",
            translateDesktopText("Tautan undangan berhasil disalin.", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesWebcamQrScannerControls() {
        assertEquals(
            "Scan QR using webcam",
            translateDesktopText("Pindai QR lewat kamera", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "SCAN QR WITH WEBCAM",
            translateDesktopText("PINDAI QR DENGAN WEBCAM", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Start scanning",
            translateDesktopText("Mulai pemindaian", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "The webcam could not be opened. Close other apps using the camera.",
            translateDesktopText(
                "Webcam tidak dapat dibuka. Tutup aplikasi lain yang sedang memakai kamera.",
                DesktopLanguage.ENGLISH,
            ),
        )
    }

    @Test
    fun translatesWindowsAudioOutputSettings() {
        assertEquals(
            "Audio output device",
            translateDesktopText("Perangkat output audio", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Select device",
            translateDesktopText("Pilih perangkat", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "A USB DAC appears when Windows and MPV detect its driver. Changing devices may reconnect the audio output.",
            translateDesktopText(
                "USB DAC akan muncul di daftar saat driver Windows dan MPV mendeteksinya. Mengganti perangkat dapat membuat output audio tersambung ulang.",
                DesktopLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "Perangkat sistem utama",
            translateDesktopText("System default", DesktopLanguage.INDONESIAN),
        )
    }

    @Test
    fun translatesTenBandEqualizerControls() {
        assertEquals(
            "10-band equalizer",
            translateDesktopText("Equalizer 10-band", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Adjust bass, mids, and treble for speaker, headphone, or USB DAC output.",
            translateDesktopText(
                "Atur bass, mid, dan treble untuk output speaker, headphone, atau USB DAC.",
                DesktopLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "Equalizer enabled",
            translateDesktopText("Equalizer aktif", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Datar",
            translateDesktopText("Flat", DesktopLanguage.INDONESIAN),
        )
        assertEquals(
            "Vokal",
            translateDesktopText("Vocal", DesktopLanguage.INDONESIAN),
        )
        assertEquals(
            "Reset to flat",
            translateDesktopText("Reset flat", DesktopLanguage.ENGLISH),
        )
    }

    @Test
    fun translatesEqualizerClippingWarning() {
        assertEquals(
            "Positive gain can cause clipping. Lower the volume if the sound starts to distort.",
            translateDesktopText(
                "Gain positif dapat menyebabkan clipping. Turunkan volume jika suara mulai pecah.",
                DesktopLanguage.ENGLISH,
            ),
        )
    }

    @Test
    fun translatesReducedMotionSettingsAndExplainsAudioCrossfadeRemainsEnabled() {
        assertEquals(
            "Reduce motion",
            translateDesktopText("Kurangi animasi", DesktopLanguage.ENGLISH),
        )
        assertEquals(
            "Use static artwork and disable smooth lyric scrolling. Audio crossfade remains enabled.",
            translateDesktopText(
                "Gunakan artwork statis dan hentikan scroll lirik yang halus. Crossfade audio tetap berjalan.",
                DesktopLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "Kurangi animasi",
            translateDesktopText("Kurangi animasi", DesktopLanguage.INDONESIAN),
        )
    }

}
