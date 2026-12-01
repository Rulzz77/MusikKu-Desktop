# MusikKu Desktop

Aplikasi Windows Desktop mandiri untuk MusikKu. Repository ini sengaja dipisahkan dari aplikasi Android agar source code, build, konfigurasi, pengujian, dan rilis Windows tidak mengubah proyek Android.

## Status sekarang

**Tahap 2 — Desktop app shell.** Aplikasi memiliki jendela Desktop, sidebar navigasi, top bar dengan kolom pencarian, halaman Home, Explore, Search, Library, Settings, dan player dock. Tombol navigasi serta perpindahan halaman sudah berfungsi.

Mesin playback, sumber musik, hasil pencarian, penyimpanan playlist, download, Spotify Import, lirik, Canvas, dan Listen Together belum diaktifkan. UI tidak menampilkan data lagu contoh seolah-olah itu data asli.

## Teknologi

- Kotlin Multiplatform dengan target JVM untuk Windows Desktop
- Compose Multiplatform Desktop
- JDK 21 direkomendasikan
- Gradle 8.11.1

## Menjalankan di Windows

1. Pasang JDK 21 dan pastikan `java -version` menampilkan Java 21.
2. Pasang Gradle 8.11.1 atau buka repository melalui IntelliJ IDEA.
3. Dari PowerShell di folder repository, jalankan:

   ```powershell
   gradle :desktopApp:run
   ```

## Installer Windows

Target distribusi sudah dikonfigurasi sebagai MSI dan EXE. Setelah tahap aplikasi siap, paket dapat dibuat di Windows dengan:

```powershell
gradle :desktopApp:packageDistributionForCurrentOS
```

Hasil packaging berada di `desktopApp/build/compose/binaries/`. Installer belum dianggap siap rilis sampai diuji pada Windows.

## Aturan pemisahan dari Android

- Jangan menambahkan modul `:app` Android atau plugin Android ke repository ini.
- Jangan menambahkan dependensi `android.*`, AndroidX, Media3 Android, WorkManager, atau API Android.
- Jangan menambahkan submodule, symlink, atau dependency Gradle yang menunjuk ke repository Android.
- Adaptasi fitur dilakukan di source Desktop dengan API JVM/Windows.
- Repository Android tetap menjadi sumber referensi perilaku dan tampilan, bukan dependency build.

Lihat `docs/PORTING_RULES.md` dan `docs/FEATURE_PARITY.md`.
