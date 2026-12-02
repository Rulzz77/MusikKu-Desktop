package id.musikku.desktop

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

enum class DesktopLanguage(val storageValue: String) {
    INDONESIAN("id"),
    ENGLISH("en");

    companion object {
        fun fromStoredValue(value: String): DesktopLanguage =
            entries.firstOrNull { it.storageValue == value } ?: INDONESIAN
    }
}

internal val LocalDesktopLanguage = staticCompositionLocalOf { DesktopLanguage.INDONESIAN }

/** True when decorative motion should be replaced with static presentation. */
internal val LocalDesktopReduceMotion = staticCompositionLocalOf { false }

/**
 * A single translation layer for every Compose text label in the Desktop UI.
 * The Indonesian strings remain the source of truth so older data and fallback
 * messages continue to render safely when a translation has not been added yet.
 */
private val englishText = mapOf(
    "DESKTOP EDITION" to "DESKTOP EDITION",
    "Dibangun untuk layar yang lebih luas." to "Designed for larger screens.",
    "Tahap 5 · YouTube Music" to "Stage 5 · YouTube Music",
    "Cari lagu, album, atau artis..." to "Search songs, albums, or artists...",
    "YOUR MUSIC, YOUR SPACE" to "YOUR MUSIC, YOUR SPACE",
    "Semua musikmu.\nSatu tempat." to "All your music.\nOne place.",
    "MusikKu sedang disiapkan untuk pengalaman Desktop. Kita mulai dengan ruang yang rapi untuk mencari, menyimpan, dan menikmati musik." to "MusikKu is being prepared for Desktop. Start with a clean space to discover, save, and enjoy music.",
    "Cari dan putar musik dari YouTube Music tanpa login. Simpan lagu ke playlist lokal, lalu lanjutkan ke lirik, antrian, dan Listen Together." to "Search and play music from YouTube Music without signing in. Save tracks to local playlists, then continue with lyrics, the queue, and Listen Together.",
    "Cari musik" to "Find music",
    "Rekomendasi dari YouTube Music" to "Discover from YouTube Music",
    "Katalog publik · tanpa login" to "Public catalogue · no sign-in",
    "Memuat pilihan musik..." to "Loading music picks...",
    "Katalog musik belum mengirim rak publik. Coba muat ulang atau cari musik secara manual." to "The public catalogue did not return any music shelves. Refresh or search manually.",
    "Rak musik gagal dimuat. Periksa koneksi lalu coba lagi." to "Music shelves could not be loaded. Check your connection and try again.",
    "Rilisan baru" to "New releases",
    "Tangga lagu" to "Charts",
    "Jelajahi katalog" to "Explore catalogue",
    "Cari cepat berdasarkan genre" to "Quick search by genre",
    "Koleksi di perangkat ini" to "Your collection on this device",
    "Playlist lokal" to "Local playlists",
    "Lagu tersimpan" to "Saved tracks",
    "File offline" to "Offline files",
    "Lihat koleksi offline" to "View Offline Library",
    "Punya playlist Spotify publik?" to "Have a public Spotify playlist?",
    "Impor lagu yang cocok ke playlist lokal tanpa login Spotify." to "Import matched tracks into a local playlist without Spotify sign-in.",
    "Impor Spotify" to "Import Spotify",
    "Jelajahi musik" to "Explore music",
    "Pilih genre atau suasana, lalu MusikKu akan mencari lagu dari katalog YouTube Music. Koneksi internet diperlukan; tidak perlu login." to "Choose a genre or mood and MusikKu will search the YouTube Music catalog. An internet connection is required; no sign-in is needed.",
    "Pencarian YouTube Music · Guest" to "YouTube Music search · Guest",
    "Dari katalog YouTube Music" to "From the YouTube Music catalog",
    "Isi katalog" to "Catalogue contents",
    "Muat lagi isi katalog" to "Load more catalogue contents",
    "Gagal memuat lanjutan katalog. Coba lagi." to "Could not load more catalogue contents. Try again.",
    "Tidak ada hasil baru dari katalog." to "The catalogue returned no new results.",
    "Memuat halaman musik..." to "Loading music page...",
    "Halaman ini belum mengirim daftar lagu musik." to "This page did not return any music tracks.",
    "Gagal memuat halaman musik. Periksa koneksi lalu coba lagi." to "Could not load this music page. Check your connection and try again.",
    "Cari kategori" to "Search category",
    "Memuat isi kategori..." to "Loading category contents...",
    "Kategori ini belum mengirim daftar lagu atau playlist." to "This category did not return any tracks or playlists.",
    "Isi kategori gagal dimuat. Periksa koneksi lalu coba lagi." to "Category contents could not be loaded. Check your connection and try again.",
    "ARTIS" to "ARTIST",
    "LAGU" to "SONG",
    "Kategori genre dan suasana diambil langsung dari katalog YouTube Music dalam mode guest. Tidak perlu login." to "Genre and mood categories are loaded directly from the YouTube Music catalog in guest mode. No sign-in is required.",
    "Muat ulang" to "Refresh",
    "YouTube Music · Guest" to "YouTube Music · Guest",
    "Pilih kategori untuk langsung mencari lagu yang sesuai." to "Choose a category to search for matching tracks.",
    "Memuat kategori musik dari YouTube Music..." to "Loading music categories from YouTube Music...",
    "YouTube Music belum mengirim kategori Explore." to "YouTube Music did not return any Explore categories.",
    "Kategori YouTube Music gagal dimuat. Coba lagi atau gunakan pintasan pencarian." to "YouTube Music categories could not be loaded. Try again or use the search shortcuts.",
    "PINTASAN PENCARIAN" to "SEARCH SHORTCUTS",
    "GENRE" to "GENRES",
    "SUASANA" to "MOODS",
    "Impor playlist publik Spotify" to "Import a public Spotify playlist",
    "Pindahkan lagu yang cocok ke playlist lokal MusikKu." to "Save matched tracks to a local MusikKu playlist.",
    "Buka impor" to "Open importer",
    "Pop Indonesia" to "Indonesian Pop",
    "Dangdut" to "Dangdut",
    "lagu santai" to "Relaxing music",
    "Fokus" to "Focus",
    "Nostalgia 2000-an" to "2000s nostalgia",
    "Akustik" to "Acoustic",
    "Galau" to "Heartbreak songs",
    "Jelajahi musik" to "Explore music",
    "Buka file lokal" to "Open local file",
    "RUANG MUSIKMU" to "YOUR MUSIC SPACE",
    "Mulai dari sini" to "Start here",
    "Koleksi pribadi" to "Personal collection",
    "Playlist dan lagu favoritmu akan tersimpan di perangkat ini." to "Your playlists and favorite tracks stay saved on this device.",
    "Buka Library" to "Open Library",
    "Temukan musik" to "Discover music",
    "Cari lagu, album, dan artis dari sumber musik yang akan dihubungkan." to "Search songs, albums, and artists from connected music sources.",
    "Mulai mencari" to "Start searching",
    "YANG SEDANG DISIAPKAN" to "COMING TO DESKTOP",
    "Pengalaman lirik" to "Lyrics experience",
    "Visual yang hidup" to "Living visuals",
    "Kontrol pemutaran" to "Playback controls",
    "DALAM RENCANA" to "PLANNED",
    "Pencarian dan pemutaran musik" to "Music search and playback",
    "Impor playlist ke koleksi lokal" to "Import playlists into your local library",
    "Sudah tahu lagu yang dicari?" to "Already know what you want to hear?",
    "Buka pencarian untuk menyiapkan alur pencarian Desktop." to "Open Search to find music on Desktop.",
    "Buka Search" to "Open Search",
    "Masukkan judul lagu atau nama artis terlebih dahulu." to "Enter a song title or artist name first.",
    "Pencarian YouTube Music gagal." to "YouTube Music search failed.",
    "Cari lagu, album, artis, dan playlist dari YouTube Music." to "Search songs, albums, artists, and playlists on YouTube Music.",
    "GUEST · TANPA LOGIN" to "GUEST · NO SIGN-IN",
    "Nama lagu, album, atau artis..." to "Song, album, or artist name...",
    "Muat lagi" to "Load more",
    "Siap mencari musik" to "Ready to find music",
    "Masukkan kata kunci lalu tekan Cari. Hasil lagu hanya menampilkan audio musik, bukan video atau episode podcast." to "Enter a keyword and select Search. Results show music tracks only, not videos or podcast episodes.",
    "Putar di MusikKu" to "Play in MusikKu",
    "Tambahkan ke antrian" to "Add to queue",
    "Tambahkan ke playlist" to "Add to playlist",
    "Buka di YouTube Music" to "Open in YouTube Music",
    "Browser eksternal tidak tersedia di komputer ini." to "An external browser is not available on this computer.",
    "Perpustakaan musikmu" to "Your music library",
    "Playlist baru" to "New playlist",
    "Kembali ke playlist" to "Back to playlists",
    "Hapus playlist" to "Delete playlist",
    "Tambah file lokal" to "Add local files",
    "Playlist ini masih kosong" to "This playlist is empty",
    "Tambahkan file audio dari komputer atau cari lagu YouTube Music." to "Add audio files from your computer or find songs on YouTube Music.",
    "Pilih file" to "Choose files",
    "Cari musik" to "Find music",
    "Putar lagu" to "Play track",
    "Hapus lagu dari playlist" to "Remove track from playlist",
    "Belum ada playlist" to "No playlists yet",
    "Buat playlist lokal untuk file audio komputer atau lagu YouTube Music. Koleksi ini tetap tersimpan tanpa login." to "Create a local playlist for computer audio files or YouTube Music tracks. Your collection is saved without signing in.",
    "Buat playlist" to "Create playlist",
    "Simpan ke playlist" to "Save to playlist",
    "Belum ada playlist. Buat playlist baru untuk menyimpan lagu ini." to "There are no playlists yet. Create one to save this track.",
    "Buat playlist baru" to "Create a new playlist",
    "Playlist disimpan di komputer ini dan tidak memerlukan login." to "Playlists are saved on this computer and do not require sign-in.",
    "Nama playlist" to "Playlist name",
    "Contoh: Favorit" to "Example: Favorites",
    "Antrian pemutaran" to "Playback queue",
    "Tidak ada lagu berikutnya" to "No upcoming tracks",
    "SEDANG DIPUTAR" to "NOW PLAYING",
    "Antrian masih kosong. Tambahkan lagu dari hasil pencarian." to "The queue is empty. Add tracks from search results.",
    "RIWAYAT TERAKHIR" to "RECENT HISTORY",
    "Bersihkan berikutnya" to "Clear upcoming",
    "Putar lagu ini" to "Play this track",
    "Hapus dari antrian" to "Remove from queue",
    "Koleksi Offline" to "Offline Library",
    "Salin file audio dari komputer ke folder MusikKu agar tetap tersedia meski folder sumber dipindahkan." to "Copy audio files from your computer into MusikKu so they remain available even if the original folder is moved.",
    "File audio" to "Audio files",
    "Penyimpanan dipakai" to "Storage used",
    "Impor audio" to "Import audio",
    "Belum ada file offline" to "No offline files yet",
    "Impor MP3, FLAC, WAV, AAC, dan format audio lain dari komputer." to "Import MP3, FLAC, WAV, AAC, and other audio formats from your computer.",
    "Pilih file audio" to "Choose audio files",
    "File yang diimpor disalin ke folder OfflineMusic milik MusikKu. Menghapus item di sini hanya menghapus salinan yang dikelola aplikasi, bukan file sumber di komputer." to "Imported files are copied to MusikKu's OfflineMusic folder. Removing an item here deletes only the app-managed copy, not the original file on your computer.",
    "Atur pengalaman Desktop" to "Customize your Desktop experience",
    "Pengaturan akan disimpan secara terpisah dari aplikasi Android." to "Settings are stored separately from the Android app.",
    "Bahasa antarmuka" to "Interface language",
    "Preferensi pengurangan gerakan belum diaktifkan." to "Reduced-motion preferences are not available yet.",
    "Tema aplikasi" to "App theme",
    "Tema diterapkan langsung ke seluruh tampilan MusikKu Desktop." to "The theme is applied throughout MusikKu Desktop.",
    "Preferensi pemutaran" to "Playback preferences",
    "Halaman awal" to "Startup page",
    "Volume awal" to "Startup volume",
    "Auto-next" to "Auto-next",
    "AutoMix (crossfade)" to "AutoMix (crossfade)",
    "Campur lagu berikutnya secara halus sebelum lagu saat ini selesai." to "Blend the next track smoothly before the current track ends.",
    "Durasi crossfade" to "Crossfade duration",
    "Perangkat output audio" to "Audio output device",
    "Equalizer 10-band" to "10-band equalizer",
    "Atur bass, mid, dan treble untuk output speaker, headphone, atau USB DAC." to "Adjust bass, mids, and treble for speaker, headphone, or USB DAC output.",
    "Equalizer aktif" to "Equalizer enabled",
    "Equalizer nonaktif" to "Equalizer disabled",
    "Flat" to "Flat",
    "Bass Boost" to "Bass Boost",
    "Vocal" to "Vocal",
    "Reset flat" to "Reset to flat",
    "Treble" to "Treble",
    "Rock" to "Rock",
    "Jazz" to "Jazz",
    "Reset flat" to "Reset to flat",
    "−12 hingga +12 dB · perubahan diterapkan ke kedua pemutar." to "−12 to +12 dB · changes apply to both players.",
    "Equalizer berhasil diterapkan." to "Equalizer applied.",
    "Gain positif dapat menyebabkan clipping. Turunkan volume jika suara mulai pecah." to "Positive gain can cause clipping. Lower the volume if the sound starts to distort.",
    "Equalizer tidak dapat disimpan. Pengaturan sebelumnya dipulihkan." to "Equalizer could not be saved. Previous settings were restored.",
    "Equalizer tidak dapat diterapkan." to "Equalizer could not be applied.",
    "Equalizer tersimpan tidak dapat diterapkan. Equalizer dinonaktifkan." to "Saved equalizer settings could not be applied. Equalizer was disabled.",
    "Gain equalizer harus berada di antara -12 dan +12 dB." to "Equalizer gain must be between -12 and +12 dB.",
    "Equalizer harus memiliki tepat 10 band." to "The equalizer must contain exactly 10 bands.",
    "MPV menolak filter equalizer." to "MPV rejected the equalizer filter.",
    "Equalizer tidak dapat diterapkan ke kedua pemutar." to "The equalizer could not be applied to both players.",
    "Pilih speaker, headphone, HDMI, atau USB DAC yang terdeteksi oleh Windows/MPV." to "Choose a speaker, headphone, HDMI, or USB DAC detected by Windows/MPV.",
    "System default" to "System default",
    "Saved device is unavailable" to "Saved device is unavailable",
    "Muat ulang" to "Refresh",
    "Pilih perangkat" to "Select device",
    "USB DAC akan muncul di daftar saat driver Windows dan MPV mendeteksinya. Mengganti perangkat dapat membuat output audio tersambung ulang." to "A USB DAC appears when Windows and MPV detect its driver. Changing devices may reconnect the audio output.",
    "Output audio berhasil diubah." to "Audio output changed.",
    "Perangkat audio tidak dapat dibaca dari MPV." to "Could not read audio outputs from MPV.",
    "Perangkat audio tidak dapat diterapkan." to "Could not apply the selected audio device.",
    "Perangkat audio tersimpan tidak tersedia. Output sistem digunakan kembali." to "The saved audio device is unavailable. The system default is now active.",
    "Perangkat audio tersimpan tidak tersedia dan output sistem gagal diaktifkan." to "The saved audio device is unavailable and the system default could not be activated.",
    "Identitas perangkat audio tidak valid." to "The audio device identifier is invalid.",
    "Perangkat audio yang dipilih tidak lagi tersedia. Muat ulang daftar perangkat." to "The selected audio device is no longer available. Refresh the device list.",
    "MPV menolak perangkat output audio yang dipilih." to "MPV rejected the selected audio output device.",
    "Perangkat audio tidak dapat diterapkan pada kedua pemutar." to "The audio device could not be applied to both players.",
    "Pengaturan tidak dapat disimpan. Output sebelumnya dipulihkan." to "The setting could not be saved. The previous output was restored.",
    "Use the default Windows output device" to "Use the default Windows output device",
    "Crossfade hanya digunakan jika durasi kedua lagu diketahui dan lagu berikutnya sudah siap." to "Crossfade is used only when both track durations are known and the next track is ready.",
    "Putar lagu berikutnya otomatis saat lagu selesai." to "Automatically play the next track when the current one ends.",
    "Pengaturan gagal" to "Settings error",
    "Data & penyimpanan" to "Data & storage",
    "Lokasi musik" to "Music location",
    "Folder lokal dan koleksi offline" to "Local folders and offline collection",
    "Antrian dan pengelolaan file" to "Queue and file management",
    "Backup & Restore" to "Backup & Restore",
    "Cadangkan playlist, referensi file lokal, koreksi manual Spotify, dan seluruh salinan audio di OfflineMusic. Arsip dapat berukuran besar; pastikan ruang penyimpanan cukup." to "Back up playlists, local file references, Spotify manual matches, and all audio copies in OfflineMusic. Archives can be large; make sure you have enough storage space.",
    "Buat backup" to "Create backup",
    "Pulihkan backup" to "Restore backup",
    "Lisensi & legal" to "Licenses & legal",
    "Lisensi source code" to "Source code license",
    "Kode asli MusikKu Desktop menggunakan GNU GPL versi 3.0 saja (GPL-3.0-only)." to "Original MusikKu Desktop code is licensed under GNU GPL version 3.0 only (GPL-3.0-only).",
    "Hak pengguna" to "User rights",
    "Kamu boleh menjalankan, mempelajari, membagikan, dan memodifikasi aplikasi sesuai GPL-3.0." to "You may run, study, share, and modify the app under GPL-3.0.",
    "Tanpa garansi" to "No warranty",
    "Aplikasi disediakan apa adanya, tanpa garansi sejauh diizinkan hukum." to "The app is provided as is, without warranty to the extent permitted by law.",
    "Buka salinan lisensi lengkap (LICENSE)" to "Open the full license (LICENSE)",
    "Belum ada lagu diputar" to "No track is playing",
    "Menyiapkan audio..." to "Preparing audio...",
    "Sedang diputar" to "Playing",
    "Pemutaran selesai" to "Playback finished",
    "Buka file audio dari komputer" to "Open an audio file from your computer",
    "Buka file audio" to "Open audio file",
    "Lagu sebelumnya" to "Previous track",
    "Lagu berikutnya" to "Next track",
    "Acak antrian" to "Shuffle queue",
    "Ulangi mati" to "Repeat off",
    "Ulangi antrian" to "Repeat queue",
    "Ulangi satu lagu" to "Repeat one track",
    "Buka lirik" to "Open lyrics",
    "Simpan backup MusikKu" to "Save MusikKu backup",
    "Backup MusikKu (*.zip)" to "MusikKu backup (*.zip)",
    "Pilih file backup MusikKu" to "Choose a MusikKu backup file",
    "Tambahkan file audio ke playlist" to "Add audio files to playlist",
    "Tambah ke antrian" to "Add to queue",
    "MusikKu akan menghentikan pemutaran sesuai pilihanmu." to "MusikKu will stop playback according to your selection.",
    "Aktif: berhenti setelah lagu selesai" to "Active: stop after the current track",
    "Berhenti setelah lagu selesai" to "Stop after the current track",
    "Mulai timer" to "Start timer",
    "Lirik tersinkron tidak ditemukan untuk lagu ini." to "Synchronized lyrics were not found for this track.",
    "Lirik gagal dimuat." to "Lyrics could not be loaded.",
    "Terjemahan tidak tersedia." to "Translation is unavailable.",
    "Putar lagu untuk melihat lirik tersinkron." to "Play a track to see synchronized lyrics.",
    "Lirik belum tersedia." to "Lyrics are not available yet.",
    "Tempel link playlist Spotify terlebih dahulu." to "Paste a Spotify playlist link first.",
    "Membaca playlist publik Spotify..." to "Reading the public Spotify playlist...",
    "Playlist berhasil dibaca. Periksa hasil pencocokan sebelum menyimpan." to "Playlist loaded. Review the matched tracks before saving.",
    "Playlist Spotify gagal diimpor." to "The Spotify playlist could not be imported.",
    "Tidak ada kandidat lagu yang ditemukan." to "No replacement tracks were found.",
    "Pencarian kandidat gagal." to "Could not search for replacement tracks.",
    "Lagu ini sudah dipasangkan dengan baris Spotify lain." to "This track is already matched to another Spotify row.",
    "Koreksi disimpan untuk impor playlist berikutnya." to "This correction is saved for the next playlist import.",
    "Koreksi manual tidak dapat disimpan." to "The manual correction could not be saved.",
    "Impor Spotify" to "Spotify Import",
    "Ubah playlist Spotify publik menjadi playlist lokal MusikKu. Tidak perlu login Spotify." to "Turn a public Spotify playlist into a local MusikKu playlist. No Spotify sign-in required.",
    "Link playlist publik" to "Public playlist link",
    "Baca playlist" to "Read playlist",
    "Belum cocok" to "Not matched",
    "Nama playlist lokal" to "Local playlist name",
    "Playlist lokal berhasil disimpan." to "Local playlist saved.",
    "LAGU YANG COCOK" to "MATCHED TRACKS",
    "DIPILIH MANUAL" to "MANUALLY SELECTED",
    "Hasil sama sudah digunakan baris Spotify lain" to "This match is already used by another Spotify row",
    "Pencarian gagal sementara; coba cari pengganti" to "Search temporarily failed; try finding a replacement",
    "Belum ditemukan pasangan yang cukup meyakinkan" to "No confident match was found",
    "Mencari..." to "Searching...",
    "Cari pengganti manual" to "Find a manual replacement",
    "Lirik" to "Lyrics",
    "Terjemahan" to "Translation",
    "Indonesia" to "Indonesian",
    "English" to "English",
    "Terjemahkan" to "Translate",
    "Ulangi" to "Translate again",
    "Dijeda" to "Paused",
    "Mengambil stream YouTube..." to "Getting the YouTube stream...",
    "Setelah lagu" to "After the current track",
    "Atur sleep timer" to "Set sleep timer",
    "Simpan" to "Save",
    "Cari" to "Search",
    "BERIKUTNYA" to "UP NEXT",
    "Selesai" to "Done",
    "Mengimpor" to "Importing",
    "Pilih" to "Select",
    "Putar" to "Play",
    "Matikan" to "Turn off",
    "Buka playlist" to "Open playlist",
    "Sleep Timer" to "Sleep Timer",
    "Tampilan" to "Appearance",
    "Animasi" to "Animation",
    "Kurangi animasi" to "Reduce motion",
    "Gunakan artwork statis dan hentikan scroll lirik yang halus. Crossfade audio tetap berjalan." to "Use static artwork and disable smooth lyric scrolling. Audio crossfade remains enabled.",
    "Dark" to "Dark",
    "Light" to "Light",
    "Bahasa Indonesia" to "Indonesian",
    "Inggris" to "English",
    "Pilih bahasa yang digunakan di seluruh tampilan aplikasi." to "Choose the language used throughout the app.",
    "Berhasil disimpan." to "Saved successfully.",
    "Batal" to "Cancel",
    "Tutup" to "Close",
    "Pulihkan backup?" to "Restore backup?",
    "Pulihkan data" to "Restore data",
    "Pengaturan berhasil disimpan." to "Settings saved.",
    "Playlist sudah tidak tersedia." to "This playlist is no longer available.",
    "File lokal" to "Local file",
    "File yang dipilih sudah ada atau tidak dapat dibaca." to "The selected file already exists or cannot be read.",
    "Masukkan nama playlist." to "Enter a playlist name.",
    "Nama playlist tersebut sudah digunakan." to "That playlist name is already in use.",
    "Tidak ada lagu cocok yang dapat disimpan." to "There are no matched tracks to save.",
    "Tidak ada lagu dengan ID YouTube Music yang valid." to "There are no tracks with valid YouTube Music IDs.",
    "Link stream ditolak. Mencoba link baru..." to "The stream link was rejected. Trying a new link...",
    "Lagu tidak dapat diputar dari YouTube Music." to "This YouTube Music track could not be played.",
    "Tidak dapat memutar file audio ini." to "This audio file could not be played.",
    "File offline tidak dapat diputar." to "The offline file could not be played.",
    "Belum ada lagu sebelumnya di riwayat." to "There is no previous track in history.",
    "Tidak ada lagu berikutnya di antrian." to "There is no next track in the queue.",
    "Sleep timer selesai. Pemutaran dihentikan." to "Sleep timer finished. Playback has stopped.",
    "Sleep timer selesai setelah lagu berakhir." to "Sleep timer finished after the track ended.",
    "Lagu selesai. Auto-next sedang dimatikan." to "The track ended. Auto-next is turned off.",
    "Antrian selesai." to "The queue has ended.",
    "Library dan koreksi manual Spotify saat ini akan diganti dengan data dari " to "The current library and Spotify manual matches will be replaced with data from ",
    ". File musik asli tidak disalin; file lokal tetap memakai lokasi lamanya." to ". Original music files are not copied; local files keep their existing locations.",
    "DENGARKAN MUSIK BERSAMA" to "LISTEN TOGETHER",
    "Satu room, satu momen." to "One room, one moment.",
    "Buat room atau gabung memakai kode. Setiap perangkat tetap memutar audio dari sumbernya sendiri." to "Create a room or join with a code. Each device keeps playing audio from its own source.",
    "IDENTITAS PERANGKAT" to "DEVICE IDENTITY",
    "Tanpa login Google atau akun musik." to "No Google or music account sign-in required.",
    "Nama yang ditampilkan" to "Display name",
    "Server khusus (opsional)" to "Custom server (optional)",
    "Kosongkan untuk memakai server MusikKu" to "Leave blank to use the MusikKu server",
    "Simpan pengaturan" to "Save settings",
    "BUAT ROOM" to "CREATE A ROOM",
    "Mulai sesi mendengarkan baru." to "Start a new listening session.",
    "Room mendukung hingga 5 perangkat." to "Rooms support up to 5 devices.",
    "Buat room baru" to "Create room",
    "GABUNG ROOM" to "JOIN A ROOM",
    "Masukkan kode dari temanmu." to "Enter a code from a friend.",
    "Kode room" to "Room code",
    "Gabung sekarang" to "Join now",
    "Pindai QR dari gambar" to "Scan QR from image",
    "QR undangan berhasil dibaca. Kode dan server siap digunakan." to "The invite QR was read. The code and server are ready.",
    "Tautan undangan berhasil disalin." to "Invite link copied.",
    "Pindai QR lewat kamera" to "Scan QR using webcam",
    "PINDAI QR DENGAN WEBCAM" to "SCAN QR WITH WEBCAM",
    "Arahkan kamera ke QR undangan Listen Together. Kamera hanya aktif selama pemindaian." to "Point the camera at a Listen Together invite QR. The camera is active only while scanning.",
    "Sedang mencari kamera yang tersedia..." to "Looking for available cameras...",
    "Kamera tidak ditemukan. Periksa webcam atau gunakan QR dari gambar." to "No camera was found. Check your webcam or use a QR image instead.",
    "Pilih kamera lalu tekan Mulai pemindaian." to "Select a camera, then choose Start scanning.",
    "Kamera tidak tersedia." to "Camera unavailable.",
    "Kamera tidak dapat diakses pada komputer ini." to "The camera cannot be accessed on this computer.",
    "Pilih kamera" to "Select camera",
    "Pratinjau kamera" to "Camera preview",
    "Pratinjau kamera akan muncul di sini." to "The camera preview will appear here.",
    "Mencari QR undangan..." to "Looking for an invite QR...",
    "Mendeteksi kamera..." to "Detecting cameras...",
    "Arahkan kamera ke QR undangan." to "Point the camera at the invite QR.",
    "Pemindaian dihentikan." to "Scanning stopped.",
    "Pemindaian tidak berhasil." to "Scanning did not succeed.",
    "QR tidak dapat dipindai." to "The QR code could not be scanned.",
    "Mulai pemindaian" to "Start scanning",
    "Berhenti" to "Stop",
    "Tutup" to "Close",
    "Pencarian kamera melewati batas waktu. Periksa sambungan webcam lalu coba lagi." to "Camera discovery timed out. Check the webcam connection and try again.",
    "Kamera sedang digunakan oleh proses lain." to "The camera is being used by another process.",
    "Webcam tidak dapat dibuka. Tutup aplikasi lain yang sedang memakai kamera." to "The webcam could not be opened. Close other apps using the camera.",

    "Menghubungkan ke room..." to "Connecting to room...",
    "Koneksi Listen Together menggunakan server online. Party tidak menyinkronkan file audio lokal yang tidak memiliki ID katalog bersama." to "Listen Together uses an online server. Local audio files without a shared catalogue ID cannot be synchronized.",
    "ROOM AKTIF" to "ACTIVE ROOM",
    "Terhubung" to "Connected",
    "Menghubungkan" to "Connecting",
    "Terputus" to "Disconnected",
    "Salin kode" to "Copy code",
    "Keluar room" to "Leave room",
    "ANGGOTA ROOM" to "ROOM MEMBERS",
    "Host" to "Host",
    "Anggota" to "Member",
    "Menyambung kembali" to "Reconnecting",
    "Menunggu anggota lain bergabung." to "Waiting for others to join.",
    "PEMUTARAN BERSAMA" to "SHARED PLAYBACK",
    "Belum ada lagu yang dipilih di room" to "No track has been selected in this room",
    "Kode room berhasil disalin." to "Room code copied.",
    "Pengaturan Listen Together disimpan." to "Listen Together settings saved.",
    "Room berhasil dibuat." to "Room created successfully.",
    "Berhasil bergabung ke room." to "Joined the room successfully.",
    "Kamu sudah keluar dari room." to "You left the room.",
    "Antrean room" to "Room queue",
    "Antrean room masih kosong. Tambahkan lagu dari pencarian." to "The room queue is empty. Add tracks from search.",
    "Lagu tanpa judul" to "Untitled track",
    "DIPUTAR" to "PLAYING",
    "Host sedang memegang kontrol pemutaran room." to "The host currently controls room playback.",
);

private val prefixTranslations = listOf(
    "Pengaturan gagal dimuat: " to "Settings could not be loaded: ",
    "Library lokal tidak dapat dibaca: " to "The local library could not be read: ",
    "Koleksi offline tidak dapat dibaca: " to "The offline collection could not be read: ",
    "Pengaturan gagal disimpan: " to "Settings could not be saved: ",
    "Library tidak bisa disimpan: " to "The library could not be saved: ",
    "Backup berhasil: " to "Backup completed: ",
    "Backup gagal: " to "Backup failed: ",
    "Restore berhasil: " to "Restore completed: ",
    "Data lokal sudah dipulihkan dari " to "Local data was restored from ",
    "Restore gagal: " to "Restore failed: ",
    "Koleksi offline gagal dimuat: " to "The offline collection could not be loaded: ",
    "Impor offline gagal: " to "Offline import failed: ",
    "File tidak dapat dihapus: " to "The file could not be removed: ",
    "Membuka " to "Opening ",
    "Mencari pilihan pengganti untuk " to "Finding replacement options for ",
    "YouTube Music: " to "YouTube Music: ",
    "Sleep timer aktif: " to "Sleep timer active: ",
    "PERLU DICEK (" to "NEEDS REVIEW (",
    "Putar " to "Play ",
    "Hapus " to "Remove ",
    "Membaca " to "Reading ",
);

private val indonesianText = mapOf(
    "DESKTOP EDITION" to "EDISI DESKTOP",
    "WORKSPACE" to "RUANG KERJA",
    "YOUR MUSIC, YOUR SPACE" to "MUSIKMU, RUANGMU",
    "Lyrics & translation" to "Lirik & terjemahan",
    "Canvas & artwork" to "Canvas & visual",
    "Queue & AutoMix" to "Antrian & AutoMix",
    "Download" to "Unduhan",
    "Home" to "Beranda",
    "Explore" to "Jelajahi",
    "Search" to "Cari",
    "Lyrics" to "Lirik",
    "Spotify Import" to "Impor Spotify",
    "Library" to "Koleksi",
    "Offline" to "Offline",
    "Settings" to "Pengaturan",
    "Listen Together" to "Dengar Bareng",
    "System default" to "Perangkat sistem utama",
    "Flat" to "Datar",
    "Vocal" to "Vokal",
    "Reset flat" to "Reset datar",
    "Bass Boost" to "Bass Boost",
    "Saved device is unavailable" to "Perangkat tersimpan tidak tersedia",
    "Use the default Windows output device" to "Gunakan perangkat output utama Windows",
    "LISTEN WITH FRIENDS" to "DENGARKAN BERSAMA",
    "All" to "Semua",
    "Songs" to "Lagu",
    "Albums" to "Album",
    "Artists" to "Artis",
    "Playlists" to "Playlist",
    "Dark" to "Gelap",
    "Light" to "Terang",
    "Play" to "Putar",
    "Pause" to "Jeda",
)

internal fun translateDesktopText(value: String, language: DesktopLanguage): String {
    if (language == DesktopLanguage.INDONESIAN) return indonesianText[value] ?: value
    englishText[value]?.let { return it }

    for ((source, target) in prefixTranslations) {
        if (value.startsWith(source)) {
            val suffix = value.removePrefix(source)
            return target + suffix
        }
    }

    Regex("""^(\d+) / (\d+) anggota$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} / ${it.groupValues[2]} members"
    }
    Regex("""^(\d+) hasil ditemukan$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} results found"
    }
    Regex("""^(\d+) playlist · (\d+) lagu tersimpan di komputer ini$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} playlists · ${it.groupValues[2]} tracks saved on this computer"
    }
    Regex("""^(\d+) lagu · playlist lokal$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} tracks · local playlist"
    }
    Regex("""^(\d+) lagu berikutnya$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} upcoming tracks"
    }
    Regex("""^(\d+) lagu$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} tracks"
    }
    Regex("""^Durasi khusus: (\d+) jam (\d+) menit$""").matchEntire(value)?.let {
        return "Custom duration: ${it.groupValues[1]} hr ${it.groupValues[2]} min"
    }
    Regex("""^(\d+) file lokal ditambahkan\. File tetap berada di folder aslinya\.$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} local files added. The files remain in their original folders."
    }
    Regex("""^(\d+) file disalin ke koleksi offline, (\d+) duplikat dilewati, (\d+) file ditolak\.$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} files copied to Offline Library, ${it.groupValues[2]} duplicates skipped, ${it.groupValues[3]} files rejected."
    }
    Regex("""^File (.+) dihapus dari koleksi offline\.$""").matchEntire(value)?.let {
        return "File ${it.groupValues[1]} removed from the Offline Library."
    }
    Regex("""^(.+) sudah ada di playlist "(.+)"\.$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} is already in playlist \"${it.groupValues[2]}\"."
    }
    Regex("""^(.+) ditambahkan ke antrian\.$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} added to the queue."
    }
    Regex("""^(.+) sudah ada di antrian\.$""").matchEntire(value)?.let {
        return "${it.groupValues[1]} is already in the queue."
    }
    Regex("""^Buka antrian, (\d+) lagu$""").matchEntire(value)?.let {
        return "Open queue, ${it.groupValues[1]} tracks"
    }
    Regex("""^Simpan (\d+) lagu ke Library$""").matchEntire(value)?.let {
        return "Save ${it.groupValues[1]} tracks to Library"
    }
    Regex("""^Library dan koreksi manual Spotify saat ini akan diganti dengan data dari (.+)\. File musik asli tidak disalin; file lokal tetap memakai lokasi lamanya\.$""").matchEntire(value)?.let {
        return "The current library and Spotify manual matches will be replaced with data from ${it.groupValues[1]}. Original music files are not copied; local files keep their existing locations."
    }
    if (value.startsWith("Hasil untuk “") && value.endsWith("”")) {
        return "Results for “" + value.removePrefix("Hasil untuk “").removeSuffix("”") + "”"
    }
    if (value.startsWith("Sleep ")) return value

    return value
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    MaterialText(
        text = translateDesktopText(text, LocalDesktopLanguage.current),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}
