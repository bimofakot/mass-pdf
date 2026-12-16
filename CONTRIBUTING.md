# Panduan Berkontribusi di Mass PDF

Terima kasih sudah tertarik ikut mengembangkan **Mass PDF**! Kontribusi dalam bentuk laporan bug, perbaikan kode, peningkatan antarmuka, maupun penyempurnaan dokumentasi sangat kami hargai.

---

## Arsitektur Singkat Proyek

Sebelum mengubah kode, kenali struktur utama Mass PDF:
- **Bahasa, UI & Navigasi:** 100% Kotlin, Jetpack Compose Material 3, `AppContainer` DI, *Navigation Compose* (`MassPdfRoute`), *edge-to-edge* & *adaptive layout*.
- **Mesin PDF & Thumbnail:** `app/src/main/java/com/massbim/masspdf/pdf/` (`PdfRenderEngine` berbasis `PdfRenderer` + `Mutex`, `PdfTextSearchEngine` + `PdfBoxSupport`, `PdfPrintHelper`, `PdfValidator`, `ThumbnailCacheManager`).
- **Penyimpanan & Pemindai:** `app/src/main/java/com/massbim/masspdf/data/` (Room Database `reading_history`/`bookmarks`/`cached_pdfs` + migrasi & skema `app/schemas/`, DataStore Preferences, `PdfFileScanner`/`PdfFileRenamer`/`PdfFileDeleter`, `IntentPdfImporter` ke `saved_pdfs`, `FileProvider`).
- **Antarmuka & ViewModel:** `app/src/main/java/com/massbim/masspdf/ui/` (3 tab utama *Pustaka, Cari, Bookmark*, `RecentScreen`, `SettingsScreen`, `DeviceBrandGuidesScreen`, `AppChangelogScreen`, `ReaderScreen`, & `MainViewModel`/`ReaderViewModel`).
- **Auto-Update:** `app/src/main/java/com/massbim/masspdf/update/` (Retrofit + Moshi Codegen dengan `@Keep`, `OkHttp` privat, `ReleaseNotesParser`, `ApkIntegrityVerifier`, `PackageInstaller.Session`, `UpdateInstallReceiver`).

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
   - Pastikan **JDK 21** dan **Android SDK 35** (`minSdk = 26`, `targetSdk = 35`) sudah terpasang di Android Studio atau terminal.
   - Uji format kode, analisis statis, build debug, dan unit test sebelum mengajukan perubahan:
     ```bash
     ./gradlew ktlintCheck detekt lintDebug :app:testDebugUnitTest
     ./gradlew assembleDebug
     ```

4. **Aturan Penting Saat Mengubah Kode**
   - Sediakan teks UI secara dwibahasa pada `res/values/strings.xml` (Indonesia) dan `res/values-en/strings.xml` (Inggris) dengan kunci yang identik.
   - Jangan menyertakan berkas *keystore* (`.jks` / `.keystore`), `.env`, atau kunci rahasia apa pun.
   - **Jangan menaikkan versi di `version.properties`** (`VERSION_MAJOR`/`MINOR`/`PATCH`/`BUILD`) dalam Pull Request (penentuan `versionName` dan `versionCode` rilis dikelola khusus oleh pengelola saat siap menerbitkan APK).
   - Pastikan seluruh kode baru menjaga aksesibilitas (`contentDescription`, target sentuh minimal `48.dp`), panjang file di bawah 500 baris, dan kompatibilitas R8/ProGuard.

5. **Ajukan Pull Request**
   - Push branch ke repositori fork Anda lalu buka **Pull Request** ke branch `main` di `bimofakot/mass-pdf`.
   - Isi templat Pull Request yang muncul dengan jelas dan sertakan tangkapan layar (*screenshot*) apabila mengubah tampilan UI.

---

Butuh diskusi lebih lanjut sebelum mulai mengerjakan fitur besar? Silakan buka [Issue Ide Fitur](https://github.com/bimofakot/mass-pdf/issues/new/choose) atau hubungi `bimo@massbim.my.id`.
