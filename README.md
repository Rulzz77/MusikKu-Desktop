# MusikKu Desktop

Aplikasi Windows Desktop mandiri untuk MusikKu. Repository ini sengaja dipisahkan dari aplikasi Android agar source code, build, konfigurasi, pengujian, dan rilis Windows tidak mengubah proyek Android.

## Status sekarang

**Installer Windows terakhir yang dipublikasikan: Beta 0.1.3-beta.1.** Source `main` kini mencakup navigasi Home/Explore/Search/Library/Settings dengan rak publik YouTube Music untuk rilisan baru, tangga lagu, dan Explore, kategori genre/suasana live dan isi kategori yang dapat dijelajahi, serta halaman detail album/artis/playlist native di dalam aplikasi dengan navigasi bertingkat. Fitur lain yang sudah masuk source meliputi playback file lokal dan YouTube Music tanpa login, playlist lokal, queue, Spotify public-playlist import, lirik tersinkron, Sleep Timer, Offline Library, Backup/Restore V2, Canvas/animated artwork, AutoMix equal-power crossfade opsional, EQ 10-band, pilihan output audio Windows, Listen Together tersinkron dengan undangan QR/webcam, preferensi playback, tema Dark/Light, bahasa Indonesia/Inggris, dan pengaturan Kurangi animasi. Rilis Windows menyediakan installer EXE/MSI dan arsip source yang sesuai dengan versi rilis. Rilis `v0.1.3-beta.1` dibuat sebelum PR #39–#41 digabung, sehingga belum memuat rak Home terbaru dan halaman detail native. Workflow target `v0.1.4-beta.1` sedang disiapkan dari source `main` terbaru.

Player lokal menyediakan:
- Membuka file audio dari komputer.
- Play / pause.
- Seek melalui progress bar.
- Kontrol volume software bila backend menyediakan `AudioLevelController`.
- Status loading, error, durasi, dan posisi lagu.

Backend MPV Desktop mendukung banyak format audio termasuk MP3, AAC, FLAC, Opus, AC-3/E-AC-3 dan format lain yang tercantum di dokumentasi upstream. Hasil pemutaran masih perlu validasi suara pada perangkat Windows fisik. Pemilihan perangkat output audio Windows juga sudah tersedia dalam kode: aplikasi membaca ID output dari MPV, menerapkannya ke pemutar aktif dan standby, dan menyimpan pilihan pengguna. Speaker, HDMI, headphone, dan USB DAC akan muncul jika dideteksi oleh MPV; pengujian DAC fisik, perpindahan perangkat saat playback, dan hot-plug masih pending.

Pencarian YouTube Music dan jalur stream langsung sudah diimplementasikan dalam kode. Playlist lokal dapat menyimpan lagu YouTube Music serta referensi ke beberapa file audio dari komputer tanpa login. File audio tidak disalin ke folder aplikasi; playlist menyimpan lokasi file aslinya, sehingga file tidak tersedia bila dipindah atau dihapus. Queue, riwayat, shuffle, dan repeat juga sudah tersedia dalam kode. Validasi pemutaran stream nyata, transisi antrian, dan penyimpanan pada instalasi Windows masih perlu dilakukan. Spotify Import publik tanpa login sudah ditambahkan dalam kode, termasuk review hasil, koreksi manual yang disimpan lokal, dan penyimpanan ke Library; pengujian link Spotify dan pencocokan katalog nyata masih perlu dilakukan. Sleep Timer sudah ditambahkan dengan durasi 5 menit sampai 12 jam, pilihan berhenti setelah lagu selesai, dan fade-out 30 detik. Lirik tersinkron berbasis LRCLIB dan file pendamping .lrc lokal sudah ditambahkan, termasuk terjemahan on-demand Indonesia/English; validasi layanan dan sinkronisasi di Windows masih perlu dilakukan. Backup/Restore lokal versi 2 mencakup playlist, koreksi manual Spotify, index koleksi OfflineMusic, dan salinan audio yang dikelola aplikasi. Setiap file diperiksa dengan SHA-256 dan diproses secara streaming; backup versi 1 tetap dapat dipulihkan. Koleksi Offline dapat menyalin audio pilihan pengguna ke folder MusikKu, mendeteksi duplikat, memutar, dan menghapus salinan yang dikelola aplikasi. Backup versi 2 juga mencakup salinan audio offline dan pemeriksaan SHA-256. Pengaturan Desktop menyimpan tema gelap/terang, bahasa Indonesia/Inggris, volume awal, halaman pembuka, dan pilihan auto-next pada file JSON terpisah. Fitur ini tidak mengunduh stream YouTube; validasi file, pemutaran offline, dan preferensi setelah restart masih perlu dilakukan. Canvas/animated artwork sudah ditambahkan dalam kode untuk sumber publik Apple Music, Tidal, dan indeks komunitas. Video berjalan di MPV terpisah tanpa audio dan memakai thumbnail YouTube Music sebagai fallback; validasi hardware decode, loop, pause/resume, serta cache di Windows masih perlu dilakukan. Canvas asli Spotify belum dihubungkan karena membutuhkan sesi Spotify Desktop tersendiri. AutoMix crossfade equal-power opsional 3–12 detik sudah ditambahkan dalam kode menggunakan dua player MPV dan preload lagu berikutnya tanpa mengubah queue sebelum transisi selesai. Equalizer grafis 10-band juga sudah ditambahkan menggunakan filter FFmpeg melalui MPV, dengan preset Flat/Bass Boost/Vocal/Treble/Rock/Jazz, gain −12 hingga +12 dB, dan penyimpanan preferensi. Pengujian hasil suara, karakter setiap DAC, serta headroom/clipping masih perlu validasi langsung pada Windows fisik. Pengaturan Kurangi animasi menggunakan artwork statis dan menonaktifkan smooth auto-scroll lirik, tanpa mengubah crossfade audio. Mode Shuffle dapat crossfade ke item yang dipilih secara acak dan item yang sama akan dipromosikan setelah transisi; Repeat One tetap memakai perilaku pengulangan normal tanpa crossfade. Lagu dengan durasi tidak diketahui atau terlalu pendek akan memakai pergantian normal. Beat-aware mixing masih direncanakan. Pengujian overlap audio, pause/seek saat crossfade, dan stream prebuffer di Windows fisik masih diperlukan. Listen Together sudah masuk ke source `main` sebagai room anonim tanpa Google login: buat/gabung room, lihat anggota, dan sinkronkan kontrol player melalui server clock. Setiap perangkat menyelesaikan stream YouTube Music secara lokal; URL audio dan path file lokal tidak dikirim ke server. QR undangan Android-compatible dapat ditampilkan dan tautannya dapat disalin; Desktop dapat membaca QR dari file gambar (PNG/JPG/BMP/GIF) atau melalui webcam, termasuk server khusus dengan validasi HTTPS dan perlindungan terhadap alamat jaringan privat. Pemindaian webcam sudah diimplementasikan dengan pratinjau kamera dan penutupan perangkat otomatis; pengujian kamera fisik Windows dan validasi nyata Android↔Windows masih pending. Installer `v0.1.2-beta.1` merupakan rilis sebelumnya yang belum memuat rangkaian fitur setelah PR #25, termasuk Listen Together, undangan QR/webcam, pemilihan output audio, EQ 10-band, dan Explore live beserta isi kategorinya. Rilis `v0.1.3-beta.1` sudah dipublikasikan, tetapi dibuat sebelum PR #39–#41; installer tersebut belum memuat rak Home discovery maupun halaman detail native. Workflow untuk target `v0.1.4-beta.1` disiapkan dari source `main` yang kini mencakup rilisan baru, tangga lagu, Explore, dan halaman detail native.

## Teknologi

- Kotlin Multiplatform dengan target JVM untuk Windows Desktop
- Compose Multiplatform 1.12.2
- MediaMP 0.5.3 dengan backend MPV
- InnerTubeX 0.13.0 untuk resolusi stream audio YouTube (GPL-3.0)
- JDK 21 direkomendasikan
- Gradle 8.11.1

## Menjalankan di Windows

1. Pasang JDK 21 dan pastikan `java -version` menampilkan Java 21.
2. Pasang Gradle 8.11.1 atau buka repository melalui IntelliJ IDEA.
3. Dari PowerShell di folder repository, jalankan:

   ```powershell
   gradle :desktopApp:run
   ```

Gunakan tombol folder di player dock atau tombol **Buka file lokal** di Home untuk memilih audio. Dari Library, buka playlist lalu pilih **Tambah file lokal** untuk memasukkan beberapa file audio sekaligus ke playlist.

## Installer Windows

Target distribusi dikonfigurasi sebagai MSI dan EXE. Dari Windows:

```powershell
gradle :desktopApp:packageDistributionForCurrentOS
```

Hasil packaging berada di `desktopApp/build/compose/binaries/`. Rilis Windows dibuat melalui workflow GitHub Actions dan dipublikasikan pada halaman [GitHub Releases](https://github.com/Rulzz77/MusikKu-Desktop/releases). Rilis awal ditandai sebagai pre-release karena pemutaran audio masih perlu diuji langsung pada perangkat Windows.

## Lisensi runtime audio

Backend MPV Desktop menggunakan runtime native yang dilisensikan di bawah LGPL-2.1-or-later (dengan wrapper JNI MediaMP berlisensi Apache-2.0). Karena runtime tersebut ikut didistribusikan bersama aplikasi, perhatikan kewajiban lisensi dan pemberitahuan pihak ketiga sebelum memublikasikan installer. Rincian dan tautan lisensi ada di [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Aturan pemisahan dari Android

- Jangan menambahkan modul `:app` Android atau plugin Android ke repository ini.
- Jangan menambahkan dependensi `android.*`, AndroidX, Media3 Android, WorkManager, atau API Android.
- Jangan menambahkan submodule, symlink, atau dependency Gradle yang menunjuk ke repository Android.
- Adaptasi fitur dilakukan di source Desktop dengan API JVM/Windows.
- Repository Android tetap menjadi sumber referensi perilaku dan tampilan, bukan dependency build.

Lihat `docs/PORTING_RULES.md` dan `docs/FEATURE_PARITY.md`.
