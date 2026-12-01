# MusikKu Desktop

Aplikasi Windows desktop mandiri untuk MusikKu. Repository ini sengaja dipisahkan dari aplikasi Android agar kode, build, konfigurasi, dan rilis Windows tidak mengubah proyek Android.

## Status sekarang

**Tahap 1 — fondasi aplikasi Desktop.** Proyek ini berisi kerangka Compose Desktop dengan navigasi awal Home, Explore, Search, Library, dan Settings. Playback, sumber musik, penyimpanan, download, Spotify Import, lirik, Canvas, dan Listen Together belum diaktifkan di aplikasi ini.

## Teknologi awal

- Kotlin Multiplatform dengan target JVM untuk Windows Desktop
- Compose Multiplatform Desktop
- JDK 17+ (disarankan JDK 21)
- Gradle 8.11.1 (mengikuti wrapper proyek Android saat fondasi ini dibuat)

## Menjalankan di Windows

1. Pasang JDK 21 dan pastikan `java -version` menampilkan Java 21.
2. Pasang Gradle 8.11.1, atau buka folder ini melalui IntelliJ IDEA agar Gradle project dapat diimpor.
3. Dari PowerShell di folder repository, jalankan:

   ```powershell
   gradle :desktopApp:run
   ```

## Membuat installer Windows

Setelah aplikasi sudah siap diuji dan JDK tersedia, jalankan di Windows:

```powershell
gradle :desktopApp:packageDistributionForCurrentOS
```

Target paket awal adalah MSI dan EXE. Hasil packaging berada di `desktopApp/build/compose/binaries/`.

## Aturan pemisahan dari Android

- Jangan menambahkan modul `:app` Android atau plugin Android ke repository ini.
- Jangan menambahkan dependensi `android.*`, AndroidX, Media3 Android, WorkManager, atau API Android.
- Jangan menambahkan submodule, symlink, atau dependency Gradle yang menunjuk ke repository Android.
- Adaptasi fitur dilakukan di source Desktop dengan API JVM/Windows.
- Repository Android tetap menjadi sumber referensi perilaku dan tampilan, bukan dependency build.

Lihat `docs/PORTING_RULES.md` dan `docs/FEATURE_PARITY.md`.
