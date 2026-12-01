# MusikKu Desktop

Aplikasi Windows Desktop mandiri untuk MusikKu. Repository ini sengaja dipisahkan dari aplikasi Android agar source code, build, konfigurasi, pengujian, dan rilis Windows tidak mengubah proyek Android.

## Status sekarang

**Tahap 5 — integrasi pencarian dan stream YouTube Music.** Aplikasi memiliki jendela Desktop, navigasi Home/Explore/Search/Library/Settings, pemutar file lokal, pencarian YouTube Music tanpa login, dan jalur resolusi stream audio langsung ke backend MPV.

Player lokal menyediakan:
- Membuka file audio dari komputer.
- Play / pause.
- Seek melalui progress bar.
- Kontrol volume software bila backend menyediakan `AudioLevelController`.
- Status loading, error, durasi, dan posisi lagu.

Backend MPV Desktop mendukung banyak format audio termasuk MP3, AAC, FLAC, Opus, AC-3/E-AC-3 dan format lain yang tercantum di dokumentasi upstream. Hasil pemutaran masih perlu validasi suara pada perangkat Windows fisik.

Pencarian YouTube Music dan jalur stream langsung sudah diimplementasikan dalam kode. Playlist lokal juga sudah dapat dibuat, diisi dari hasil pencarian, dibuka, dan diubah tanpa login; data disimpan pada folder AppData pengguna Windows. Validasi pemutaran stream nyata dan penyimpanan pada instalasi Windows masih perlu dilakukan. Spotify Import, queue, lyrics, Canvas, downloads, AutoMix, dan Listen Together belum diaktifkan.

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

Gunakan tombol folder di player dock atau tombol **Buka file lokal** di Home untuk memilih audio.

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
