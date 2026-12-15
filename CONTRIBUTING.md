# Panduan Berkontribusi di Mass PDF

Terima kasih sudah tertarik ikut mengembangkan **Mass PDF**! Kontribusi dalam bentuk laporan bug, perbaikan kode, peningkatan antarmuka, maupun penyempurnaan dokumentasi sangat kami hargai.

---

## Arsitektur Singkat Proyek

Sebelum mengubah kode, kenali struktur utama Mass PDF:
- **Bahasa & UI:** 100% Kotlin, Jetpack Compose Material 3, arsitektur Single-Activity (`MainActivity`), tampilan *edge-to-edge* & *adaptive layout*.
- **Mesin PDF & Thumbnail:** `app/src/main/java/com/example/pdf/` (`PdfRenderEngine` berbasis `PdfRenderer` + `Mutex`, `PdfTextSearchEngine` + `PdfBoxSupport`, `PdfPrintHelper`, `PdfValidator`, `ThumbnailCacheManager`).
- **Penyimpanan & Pemindai:** `app/src/main/java/com/example/data/` (Room Database `reading_history`/`bookmarks`/`cached_pdfs`, DataStore Preferences, `PdfFileScanner`/`PdfFileRenamer`/`PdfFileDeleter`, `IntentPdfImporter` ke `saved_pdfs`, `FileProvider`).
- **Antarmuka & ViewModel:** `app/src/main/java/com/example/ui/` (3 tab utama *Pustaka, Cari, Bookmark*, `RecentScreen`, `SettingsScreen`, `DeviceBrandGuidesScreen`, `AppChangelogScreen`, & `ReaderScreen`).
- **Auto-Update:** `app/src/main/java/com/example/update/` (Retrofit + Moshi Codegen dengan `@Keep`, `OkHttp` privat, `PackageInstaller.Session`, verifikasi wajib `SHA-256` & tanda tangan APK).

---

## Langkah Berkontribusi (Pull Request)

1. **Fork & Clone Repositori**
   ```bash
   git clone https://github.com/<username-anda>/mass-pdf.git
   cd mass-pdf
   ```

2. **Buat Branch Baru dari `main`**
   Gunakan nama branch yang jelas sesuai perubahan, misalnya:
   ```bash
   git checkout -b fix/perbaikan-zoom-pdf
   # atau
   git checkout -b feat/dukungan-bookmark-catatan
   ```

3. **Siapkan Lingkungan Build**
   - Pastikan **JDK 17** dan **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`) sudah terpasang di Android Studio atau terminal.
   - Uji build debug dan unit test sebelum mengajukan perubahan:
     ```bash
     ./gradlew assembleDebug
     ./gradlew :app:testDebugUnitTest
     ```

4. **Aturan Penting Saat Mengubah Kode**
   - Gunakan Bahasa Indonesia yang hangat dan ramah pemula untuk teks UI, dialog, dan pesan kesalahan.
   - Jangan menyertakan berkas *keystore* (`.jks` / `.keystore`), `.env`, atau kunci rahasia apa pun.
   - **Jangan menaikkan `versionName` atau `versionCode`** di `app/build.gradle.kts` dalam Pull Request (penentuan versi rilis dikelola khusus oleh pengelola saat siap menerbitkan APK).
   - Pastikan seluruh kode baru menjaga aksesibilitas (`contentDescription`, target sentuh minimal `48.dp`) dan kompatibilitas R8/ProGuard.

5. **Ajukan Pull Request**
   - Push branch ke repositori fork Anda lalu buka **Pull Request** ke branch `main` di `bimofakot/mass-pdf`.
   - Isi templat Pull Request yang muncul dengan jelas dan sertakan tangkapan layar (*screenshot*) apabila mengubah tampilan UI.

---

Butuh diskusi lebih lanjut sebelum mulai mengerjakan fitur besar? Silakan buka [Issue Ide Fitur](https://github.com/bimofakot/mass-pdf/issues/new/choose) atau hubungi `bimo@massbim.my.id`.
