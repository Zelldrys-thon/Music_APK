# Auralis — Modern Android Music Streaming App 🎵

Auralis adalah aplikasi pemutar dan penjelajah musik Android modern berbasis **Kotlin**, **Android Jetpack**, **Media3 ExoPlayer**, dan **Room Database**, dengan streaming lagu berkualitas tinggi melalui **Jamendo API v3.0** serta pengayaan metadata via **iTunes Search API**.

---

## 🌟 Fitur Utama

- **Discovery & Trending Music**: Menjelajahi lagu populer, chart, dan filter genre dinamis secara real-time via Jamendo.
- **Global Music Player & Mini Player**:
  - Mini player persisten di bagian bawah layar dengan progress bar sinkron.
  - Full-screen player sheet dengan cover art, slider durasi interaktif, tombol shuffle, repeat, dan queue.
- **Antrean Pemutaran (Music Queue)**:
  - Bottom sheet antrean untuk melihat urutan lagu yang sedang mengantre dan langsung melompat ke lagu pilihan.
- **Pencarian Cerdas (Live Search)**:
  - Pencarian judul lagu, artis, dan album dengan sistem debounce 400ms.
- **Playlist Lokal & Favorit (Offline Cache)**:
  - Manajemen playlist pribadi (CRUD) tersimpan persisten di Room Database.
  - Fitur favorit instan yang tersinkronisasi di seluruh halaman.
- **Profil & Pengaturan**:
  - Statistik aktivitas mendengarkan (total favorit, total playlist, total riwayat lagu diputar).
  - Pengaturan kualitas audio (Normal 128 kbps vs Hi-Fi 320 kbps).
  - Fitur pembersihan disk cache (gambar Coil & HTTP cache OkHttp).
- **Auto Update Terintegrasi (GitHub Releases)**:
  - Pemeriksaan versi otomatis ke repository GitHub.
  - Perbandingan semantic versioning (`v1.0.0`, `v1.0.1`, dst.).
  - Unduhan biner APK langsung dengan streaming progress bar.
  - Pemicu instalasi Android resmi via `FileProvider`.

---

## 🏗️ Arsitektur & Teknologi

- **Bahasa**: Kotlin (100%)
- **Arsitektur**: Clean Architecture + MVVM + Service Locator Pattern
- **UI / Design**: Material Design 3, Dark Aurora Theme (`#0B0E14` & `#00E599`)
- **Audio Engine**: AndroidX Media3 ExoPlayer
- **Lokal Database**: Room Database (SQLite) dengan StateFlow & Coroutines
- **Networking**: Retrofit 2 + OkHttp 4 + Kotlinx Serialization
- **Image Loading**: Coil (Coroutines Image Loader)

---

## 🚀 Memulai (Build & Run)

### Prasyarat
- Android Studio Ladybug atau versi terbaru
- JDK 17 / JBR (Java 17)
- Android SDK 34 / 35 (Min SDK 24)

### Build Debug APK
```powershell
.\gradlew.bat assembleDebug
```
File APK biner akan dihasilkan di:
`app/build/outputs/apk/debug/app-debug.apk`

---

## 📦 Alur Rilis Pembaruan (GitHub Releases)

1. Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`.
2. Build APK baru:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
3. Buat Release di GitHub (`https://github.com/Zelldrys-thon/Music_APK/releases/new`):
   - Tag: `v1.0.1` (sesuai `versionName`)
   - Title: `Auralis 1.0.1`
   - Lampirkan `app-debug.apk` (dapat di-rename menjadi `auralis-v1.0.1.apk`) sebagai Release Asset.
4. Aplikasi Auralis pada perangkat pengguna akan mendeteksi pembaruan dan mengunduh APK secara langsung.

---

## 📄 Lisensi
Hak Cipta © 2026 Zelldrys-thon. Dikembangkan untuk pengalaman streaming musik yang lancar dan elegan.
