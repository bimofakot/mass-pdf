# Peta Jalan Pengembangan Mass PDF (Roadmap)

Dokumen ini menjadi cetak biru resmi dan daftar periksa bertahap (*milestone*) pengembangan **Mass PDF** agar setiap perubahan besar dieksekusi terstruktur, aman dari *bug*, dan langsung dapat diuji pada perangkat Android di Indonesia dari **Android 8.0 (API 26) hingga Android 16 (API 36)**.

---

## Prinsip & Keputusan Produk yang Disepakati

- **Distribusi Mandiri via GitHub Releases (Non-Play Store):** Aplikasi tidak ditargetkan ke Google Play Store sehingga dioptimalkan memakai izin akses penuh (`MANAGE_EXTERNAL_STORAGE` di Android 11–16 dan izin penyimpanan standar di Android 8.0–10) untuk membaca seluruh file PDF di HP secara otomatis.
- **Tanpa Tombol Pilih File Manual:** Tombol melayang *"Buka File"* dan tombol *"Pilih File PDF"* dihapus karena seluruh PDF di ponsel sudah dipindai otomatis. Penerimaan PDF dari WhatsApp, Telegram, atau aplikasi lain tetap aktif melalui intent *"Buka dengan"*.
- **Penamaan & Penomoran Versi (`version.properties` sebagai *Single Source of Truth*):**
  - `versionName` mengikuti *Semantic Versioning* murni `MAJOR.MINOR.PATCH` tanpa nol di depan (mis. `1.4.0`, `1.10.0`).
  - `versionCode` dihitung otomatis di Gradle dengan skema slot 2 digit (`x.yy.zz.bb`): `(MAJOR × 1.000.000) + (MINOR × 10.000) + (PATCH × 100) + BUILD` agar aman dari tabrakan nomor dan tetap jauh di bawah batas Google Play (`2.100.000.000`). Panduan lengkapnya tercantum pada bagian [**Standar Penomoran Versi & Alur Rilis**](#standar-penomoran-versi--alur-rilis) di bawah.
- **Target Perangkat Indonesia:** Optimal dari HP RAM kecil 2–3 GB berlayar sempit (`320dp–360dp`) hingga tablet/layar lipat (`>= 600dp`), serta patuh penuh pada standar Android 15/16 (bebas pustaka native `.so` sehingga otomatis lolos ukuran halaman memori **16 KB**, mendukung *Edge-to-Edge*, *Display Cutout*, dan *Predictive Back*).
- **Dua Jalur Changelog:**
  1. **`CHANGELOG.md` di GitHub:** Dokumentasi rilis lengkap untuk repositori dan sumber catatan pembaruan (*Release Notes*) pada fitur pembaruan otomatis aplikasi.
  2. **Changelog Dalam APK (Menu Pengaturan):** Ringkasan fitur baru berbahasa ramah pengguna yang dapat dibaca *offline* kapan saja.
- **Arah Visual & Warna Profesional:** Palet editorial *slate* dan biru kobalt berstandar kontras **WCAG AAA** untuk Mode Terang, Mode Gelap OLED, dan Mode Baca Sepia Hangat, dipadukan dengan font lokal **Plus Jakarta Sans** dan **Inter**.

---

## Riwayat Rilis & Pencapaian (v1.0.0 – v1.4.1)

### [x] v1.4.1 [Patch] — Perampingan Dependensi, Pembersihan Resource, & Kualitas Kode *(Selesai)*
- [x] Melakukan audit baseline `ktlintCheck`, `detekt`, `lintDebug`, `:app:testDebugUnitTest`, dan `assembleDebug` pasca-`v1.4.0`.
- [x] Memangkas dependensi redundan (`kotlinx-coroutines-core`, `material-icons-core`) dan dependensi `androidTest` tak terpakai (`espresso-core`, `ui-test-junit4`) di `gradle/libs.versions.toml` dan `app/build.gradle.kts`.
- [x] Menghapus *unused resources* (`colors.xml`, `error_picked_pdf_unreadable`, `reader_feedback_bookmark_added`), memindahkan ikon adaptif dari `mipmap-anydpi-v26` ke `mipmap-anydpi`, menghapus `android:label` redundan, mengadopsi ekstensi KTX, dan menstandarkan parameter `modifier` Compose.

---

### [x] v1.4.0 [Minor] — Dukungan Bahasa Inggris, Arsitektur Modern, & Standar Kualitas Industri *(Selesai)*
- [x] Menyelaraskan seluruh kode sumber dan pengujian ke paket resmi `com.massbim.masspdf` dengan *manual dependency injection* (`AppContainer`, `ViewModelFactories`, `DispatcherProvider`).
- [x] Mengalihkan perutean layar ke **Navigation Compose** *type-safe* (`MassPdfRoute`) dengan dukungan *Predictive Back* Android 14+ serta memecah file berukuran besar menjadi modul di bawah 500 baris.
- [x] Menambahkan lokalisasi **Bahasa Inggris** (`values-en/strings.xml`) berparitas 100% dan konfigurasi bahasa per aplikasi (`locales_config.xml`).
- [x] Mengaktifkan ekspor skema Room (`exportSchema = true`, `2.json`) + uji migrasi v1→v2, `ktlintCheck`, `detekt` (`maxIssues: 0`), `lintDebug`, pengujian `MockWebServer` + **Compose UI**, serta workflow GitHub Actions CI, Dependabot, dan `CODEOWNERS`.

---

### [x] v1.3.2 [Patch] — Perbaikan Validasi Stream, Ganti Nama Scoped Storage, Thumbnail, & Isolasi Ruang Baca *(Selesai)*
- [x] Menambahkan *fallback* `DocumentsContract` dan `MediaStore` (`DISPLAY_NAME`) pada `PdfFileRenamer` serta deduplikasi bookmark saat perubahan `docKey` di `renameDocumentEntries`.
- [x] Menyempurnakan `PdfValidator` agar membaca 5 byte header `%PDF-` secara tuntas pada stream bertahap, dan memulihkan thumbnail rusak secara atomik di `ThumbnailCacheManager`.
- [x] Mengisolasi state dialog dan posisi gulir per dokumen di `ReaderScreen`, menahan kemunculan keyboard otomatis saat rotasi pada hasil pencarian, melindungi indeks sorotan Unicode, menuntaskan penutupan FD cetak sebelum callback, dan mengamankan unduhan APK lewat file sementara + validasi tag rilis.

---

### [x] v1.3.1 [Patch] — Perbaikan Stabilitas Ruang Baca, Hapus File, & Sinkronisasi *(Selesai)*
- [x] Memperbaiki akurasi `PdfFileDeleter` pada Scoped Storage serta rekonsiliasi riwayat terbaru dan deduplikasi bookmark di `syncScannedPdfs`.
- [x] Menjaga posisi halaman saat beralih Vertikal ↔ Horizontal, mempertahankan pencarian teks serta dialog kata sandi saat rotasi layar, menjaga penyimpanan progres baca saat keluar cepat, dan memperbaiki label kecerahan `5%`–`100%`.
- [x] Mengamankan impor PDF lewat file sementara, pemblokiran sentuhan pada *overlay loading*, pembaruan list dokumen atomik, dan pengecekan versi pada pembaruan tertunda.

---

### [x] v1.3.0 [Minor] — Pencarian Teks Dalam PDF (Semua Android 8–16), Password, Cetak, & Pemolesan Akhir *(Selesai)*
*Fokus: Menghadirkan fitur lanjutan yang bekerja konsisten di semua versi Android (8.0–16) dengan tetap menjaga ukuran APK ringan.*

- [x] **Pencarian Teks di Dalam Isi PDF — Mendukung SEMUA Versi Android (8.0–16):**
  - [x] Terapkan arsitektur *hybrid* bebas pustaka C/C++ `.so` (tetap patuh aturan **16 KB page size** Android 15/16):
    - [x] Gunakan API native `PdfRenderer.searchText` / `PdfRendererPreV` pada perangkat Android 15+ atau Android 11–14 dengan SDK Extension >= 13 bila tersedia.
    - [x] Gunakan pustaka *pure-JVM/Kotlin* (**`PdfBox-Android`** dengan optimasi R8/ProGuard) sebagai mesin ekstraksi & pencarian teks lintas semua versi **Android 8.0–16 (API 26–36)** sehingga fitur cari kata di dalam isi PDF beserta lompat ke halaman dan cuplikan teks match berfungsi di **seluruh HP pengguna**.
  - [x] Tampilkan bilah cari di dalam `ReaderScreen` dengan navigasi hasil (*Sebelumnya / Berikutnya*, daftar cuplikan halaman hasil, dan status jumlah temuan).
- [x] **Dukungan PDF Berpassword:**
  - [x] Ganti pesan penolakan `SecurityException` dengan dialog input kata sandi yang aman (gunakan `LoadParams` native pada Android 15+ / `PdfRendererPreV`, atau dekripsi sesi privat sementara untuk perangkat lama).
- [x] **Cetak Dokumen PDF (`PrintManager`):**
  - [x] Tambah opsi **Cetak PDF** di menu `⋮` `ReaderScreen` memakai `PrintDocumentAdapter`, dengan penanganan *stream* `ParcelFileDescriptor` aman anti-bocor dan dukungan `CancellationSignal`.
- [x] **Pemolesan Akhir, Lokalisasi, & Panduan Merek HP Indonesia:**
  - [x] Sentralisasikan 100% teks antarmuka ke `res/values/strings.xml`.
  - [x] Lengkapi panduan spesifik merek HP populer di Indonesia (*Samsung Auto Blocker*, *Xiaomi HyperOS/MIUI*, *OPPO ColorOS*, *Vivo FuntouchOS*) untuk pengaturan Default PDF, izin semua file, dan pembaruan APK GitHub.
  - [x] Hubungkan otomatisasi catatan rilis `.github/workflows/release.yml` dengan `CHANGELOG.md` agar jendela update di dalam aplikasi otomatis menampilkan catatan versi rapi.
  - [x] Perluas tes unit dan Robolectric untuk seluruh alur baru (`cached_pdfs`, penghapusan file, pencarian teks dalam PDF, catatan bookmark, dan pembersihan cache).

---

### [x] v1.2.1 [Patch] — Perbaikan Akurasi Zoom & Gestur Ruang Baca *(Selesai)*
- [x] Memperbaiki pembesaran halaman di `ReaderScreen` menggunakan transformasi `graphicsLayer` berbasis titik fokus (*focal-point*) melalui `ReaderZoomMath` untuk mode Vertikal maupun Geser Horizontal.
- [x] Menyelaraskan posisi gulir vertikal `LazyColumn` dan batas geser halaman `HorizontalPager` saat zoom berubah lewat gestur cubit, ketuk dua kali, maupun tombol `-` / `100%` / `+`.
- [x] Memisahkan ambang *touch slop* dan momentum gulir satu jari saat diperbesar serta menambahkan unit test `ReaderZoomMath`.

---

### [x] v1.2.0 [Minor] — Rombakan Ruang Baca (`ReaderScreen`), Kontrol Zoom, Mode Sepia, & Catatan Bookmark *(Selesai)*
*Fokus: Meningkatkan kenyamanan membaca dengan memindahkan kontrol sekunder ke header atas, menyediakan tombol zoom eksplisit di area jempol, serta memperkaya fitur ruang baca.*

- [x] **Header Atas Ruang Baca yang Jelas & Informatif:**
  - [x] Pastikan **nama file PDF yang sedang dibuka terbaca jelas di Header Atas** (proporsi lebar terjaga dan tidak tertutup ikon).
  - [x] Susun kontrol atas: Tombol Kembali `←`, Nama PDF, pil `Hal X / Y` (ketuk untuk lompat halaman), **Bookmark (+ Catatan)**, dan **Menu `⋮`** (*Layar Tetap Menyala*, *Kunci Rotasi*, *Potong Margin Putih*, *Slider Kecerahan Baca*, *Bagikan*, *Info Dokumen*).
- [x] **Bilah Melayang Bawah (*Compact* Area Jempol):**
  - [x] *Scrubber / Slider* halaman tipis di bagian atas bilah beserta gelembung pratinjau nomor halaman saat digeser.
  - [x] Tombol zoom eksplisit: **Zoom Out (`-`)**, **Indikator / Reset (`100%` / *Fit Width*)**, dan **Zoom In (`+`)** selain gestur cubit dua jari dan ketuk dua kali.
  - [x] Pengalih cepat tema baca: **Terang** • **Sepia Hangat** • **Mode Malam**.
  - [x] Pengalih cepat mode gulir: **Gulir Vertikal Berkelanjutan ↔ Geser Horizontal per Halaman**.
- [x] **Fitur Kenyamanan & Layar Penuh:**
  - [x] **Mode Sepia Hangat:** Kanvas krem buku (`#FBF0D9`) dengan tinta cokelat espresso (`#451A03`) dan *color filter* hangat untuk baca jangka panjang.
  - [x] **Potong Margin Putih (*Auto-Crop*):** Opsi memangkas tepi putih kosong pada halaman PDF agar teks jurnal atau e-book tampil lebih besar di layar HP.
  - [x] **Slider Kecerahan Layar Khusus Baca:** Mengatur kecerahan jendela pembaca tanpa mengubah setelan sistem permanen.
  - [x] **Aman Poni & Kamera (*Display Cutout*):** Terapkan `displayCutoutPadding()` pada `ReaderScreen` agar tampilan tidak terpotong lubang kamera saat membaca dalam mode *landscape*.
- [x] **Catatan Singkat Bookmark (`BookmarkEntity.note`):**
  - [x] Tambah dialog input/edit catatan singkat saat menandai halaman di `ReaderScreen` maupun dari daftar di tab `Bookmark`.

---

### [x] v1.1.1 [Patch] — Perbaikan Bug Loading Tidak Berhenti & Stabilitas Pemindai *(Selesai)*
- [x] Mengatasi pemindaian ganda saat app dibuka (`onAppLaunched` vs `onAppResumed`), membungkus seluruh status *loading* dalam `try/finally`, serta memisahkan state gestur *Pull-to-Refresh* di `LibraryScreen`.
- [x] Mempercepat `PdfFileScanner` (cek ekstensi `.pdf` lebih dulu, lewati folder media murni seperti *WhatsApp Stickers/Images* dan `DCIM`, saring entri `MediaStore` hantu/cache, dan dukungan `ensureActive()`).
- [x] Mengatasi *race condition* `closeDocument()` vs `openDocument()` di `ReaderViewModel`, menambah *fallback* `content://` URI, perlindungan `Throwable`/`OutOfMemoryError`, serta tombol *Coba Lagi* pada halaman gagal render.
- [x] Memperbaiki `openBookmarkItem` agar tidak menimpa ukuran file/sumber pada `reading_history`, dan menyelaraskan ulang `docKey` riwayat/bookmark saat indeks `MediaStore` berubah.

---

### [x] v1.1.0 [Minor] — Navigasi 3 Tab, Pencarian Auto-Keyboard, Pustaka Pro, & Changelog APK *(Selesai)*
*Fokus: Merombak tata letak utama menjadi jauh lebih rapi, modern, responsif di semua ukuran layar, dan mudah digunakan satu tangan.*

- [x] **Penghapusan Pemilih File Manual:**
  - [x] Hapus `ExtendedFloatingActionButton` *"Buka File"* dan tombol *"Pilih File PDF"* di layar kosong.
- [x] **Arsitektur Navigasi Baru (3 Tab + Pengaturan di Header):**
  - [x] **Ponsel (`< 600dp`):** Bottom Navigation Bar Material 3 dengan **3 tab lapang**: **`Pustaka`** • **`Cari`** • **`Bookmark`**.
  - [x] **Tablet / Foldable / Landscape Lebar (`>= 600dp`):** Otomatis beralih menjadi **`NavigationRail`** di sisi kiri dengan lebar konten terpusat.
  - [x] **Pengaturan (`⚙️`):** Pindahkan akses `SettingsScreen` ke ikon pojok kanan atas pada Header, lengkap dengan tombol kembali `←` dan dukungan `BackHandler`.
- [x] **Tab `Cari` Otomatis Buka Keyboard:**
  - [x] Saat tab `Cari` dibuka, otomatis memfokuskan kolom pencarian dan memunculkan keyboard lunak (`FocusRequester` + jeda ~110ms + `LocalSoftwareKeyboardController` + `Modifier.imePadding()`).
  - [x] Otomatis menyembunyikan keyboard saat pengguna mulai men-scroll daftar hasil (`focusManager.clearFocus()`).
  - [x] Sediakan chip filter cepat (*WhatsApp*, *Hari Ini*, *> 5 MB*) dan riwayat pencarian lokal saat kata kunci masih kosong.
- [x] **Halaman `Pustaka` Profesional & Responsif (`320dp`–Tablet):**
  - [x] **Karusel *Compact* `Terakhir Dibaca`:** Tampilkan maksimal **10–20 riwayat terbaru** di bagian paling atas `Pustaka` dengan kartu mini ringkas (sampul, judul, `Hal X/Y`, *progress bar* tipis), disertai tombol **`Lihat Semua >`** di header seksi.
  - [x] **Halaman Khusus Penuh `Terakhir Dibaca` (`RecentScreen`):** Terbuka saat mengetuk `Lihat Semua >` (dilengkapi tombol kembali `←`, `BackHandler`, seluruh daftar riwayat baca, hapus satuan, dan tombol *"Bersihkan Riwayat"* yang tidak menyentuh file PDF asli).
  - [x] **Tampilan Bawaan Daftar Ringkas + Tombol Ubah ke Grid:** Sediakan tombol pengalih **Daftar ↔ Grid Sampul** di header atas (`GridCells.Adaptive` aman untuk `320dp`, `360dp`, hingga tablet).
  - [x] **Filter Sumber, *Pull-to-Refresh*, & *Shimmer*:** Chip sumber (`Semua`, `WhatsApp`, `Telegram`, `Unduhan`, `Dokumen`, `Folder Lain`), sortir, tarik untuk menyegarkan (*Pull-to-Refresh*), dan *skeleton shimmer* saat memindai awal.
  - [x] **Kartu Informatif & Tahan Skala Font Besar:** Tampilkan jumlah halaman dan progres baca, serta gunakan `FlowRow` pada baris metadata agar teks tidak saling mendorong atau terpotong saat ukuran huruf sistem diperbesar di layar `320dp`.
  - [x] **Menu Kartu `⋮` & Aksi Berkas Aman:**
    - [x] Aksi: *Buka*, *Bagikan*, *Ganti Nama (`Rename`)* dengan sanitasi nama file, *Info Detail* (lokasi path lengkap, ukuran, jumlah halaman, tanggal ubah), dan **Hapus File Permanen**.
    - [x] **Dialog Konfirmasi Hapus Detail & Akurat:** Wajib menampilkan nama file, path folder lengkap, ukuran file, jumlah halaman, serta peringatan tegas bahwa file asli akan dihapus permanen dan tidak bisa dikembalikan, lalu memunculkan notifikasi konfirmasi yang profesional setelah terhapus.
- [x] **Penyegaran Warna Editorial & Changelog Dalam APK:**
  - [x] Terapkan palet warna **WCAG AAA** yang lebih tajam untuk Mode Terang (kobalt `#0061A4` / `#F8FAFC`) dan Mode Gelap OLED (`#0B0F19` / `#121212`).
  - [x] Tambah menu **"Riwayat Perubahan"** di Pengaturan untuk melihat ringkasan pembaruan tiap versi secara *offline*, terpisah dari `CHANGELOG.md` GitHub.
  - [x] Perbarui tampilan rincian Cache di Pengaturan agar hanya menampilkan sampah sementara (*Pratinjau Sampul*, *Salinan Sementara Berbagi*, *Sisa File Pembaruan*).

---

### [x] v1.0.4 [Patch] — Pemasang Native & Gradle Terbaru *(Selesai)*
- [x] Mengalihkan pemasangan APK pembaruan ke `PackageInstaller.Session` dengan fallback `FileProvider` serta `UpdateInstallReceiver`.
- [x] Menyaring sisa tag HTML, tautan markdown, dan teks teknis pada catatan rilis aplikasi.
- [x] Memperbarui Gradle Wrapper ke `9.9.4` untuk menghilangkan notice out-of-date di GitHub Actions.

### [x] v1.0.3 [Patch] — Catatan Pembaruan Rapi & Informatif *(Selesai)*
- [x] Menghubungkan otomatisasi catatan rilis `.github/workflows/release.yml` dengan `CHANGELOG.md`.
- [x] Membersihkan teks teknis pada popup update dan menampilkan perbandingan versi terpasang ke versi terbaru.

### [x] v1.0.2 [Patch] — Perbaikan Pembaruan Otomatis GitHub Releases *(Selesai)*
- [x] Menyimpan metadata rilis terbaru di lokal agar status `304 Not Modified` tidak menganggap aplikasi sudah terbaru sebelum diperbarui.
- [x] Fallback otomatis ke `github.com/.../releases/latest` ketika `api.github.com` mengembalikan `403` / `429` akibat batas permintaan per IP.
- [x] Indikator loading yang jelas saat mengunduh dan memverifikasi APK pembaruan.

### [x] v1.0.1 [Patch] — Fondasi Pemindaian Penuh, Isolasi Cache, & Optimasi RAM Kecil *(Selesai)*
- [x] Deklarasikan `MANAGE_EXTERNAL_STORAGE` untuk Android 11–16 (API 30+) serta `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) dan `requestLegacyExternalStorage="true"` untuk Android 8.0–10.
- [x] Pemindaian menyeluruh penyimpanan internal dan kartu SD via `StorageManager.storageVolumes` (WhatsApp, Telegram, Download, Documents, dll.).
- [x] Pemisahan tegas penyimpanan dokumen eksternal (`filesDir/saved_pdfs`) dengan cache sementara (`thumbnails/`, `shared_pdfs/`, `sample/`, `updates/`).
- [x] Indeks cepat Room `cached_pdfs` beserta sinkronisasi otomatis dan fondasi penghapusan file fisik aman.
- [x] *Low-RAM Guard* (`1440px` pada perangkat RAM kecil) dan thumbnail `Bitmap.Config.RGB_565`.

### [x] v1.0.0 — Rilis Awal & Penguatan Keamanan Dasar *(Selesai)*
- [x] Pembaca PDF native berbasis `PdfRenderer` dengan sinkronisasi `Mutex` dan `LruCache`.
- [x] Riwayat baca halaman terakhir dan bookmark halaman tersimpan lokal di Room Database.
- [x] Mode Baca Malam (`#121212`) dengan kanvas dasar putih solid agar PDF transparan tetap terbaca.
- [x] Pengaturan tema aplikasi (Sistem / Terang / Gelap), deteksi pembuka PDF default, dan pembaruan mandiri dari GitHub Releases.
- [x] Penguatan keamanan hasil audit awal (penghapusan izin/dependensi tak terpakai, penolakan HTTP cleartext, batas impor 100 MB, sanitasi *path traversal*, verifikasi SHA-256 & sertifikat APK, dan tes Robolectric dasar).

---

## Standar Penomoran Versi & Alur Rilis

Agar nomor versi di Android, GitHub Releases, pengecekan pembaruan dalam aplikasi, dan `CHANGELOG.md` selalu sinkron tanpa salah ketik manual, Mass PDF menggunakan berkas tunggal **`version.properties`** di root repositori.

### 1. Aturan `versionName` vs `versionCode`

| Komponen | Format & Sumber | Contoh | Aturan Penting |
| :--- | :--- | :--- | :--- |
| **`versionName`** | `MAJOR.MINOR.PATCH` *(SemVer murni, tanpa nol di depan)* | `1.4.0`, `1.4.1`, `1.10.0` | Dipakai untuk tampilan pengguna, `CHANGELOG.md`, tag GitHub (`v1.4.0`), dan pembanding `ReleaseNotesParser.isVersionNewer`. Jangan menulis nol di depan seperti `1.04.0`. |
| **`versionCode`** | `(MAJOR × 1.000.000) + (MINOR × 10.000) + (PATCH × 100) + BUILD` | `1040000`, `1040100`, `1100000` | Bilangan bulat wajib-naik untuk sistem Android & Google Play (maks. `2.100.000.000`). Slot 2 digit per segmen (`0..99`) mencegah tabrakan seperti `1.10.0` vs `2.0.0`. |

- **Kenapa tidak memakai rumus 1 digit (`x.y.z`)?** Rumus 1 digit (`MAJOR*100 + MINOR*10 + PATCH`) akan bertabrakan saat `MINOR` atau `PATCH` mencapai angka `10` (misal `1.10.0` bernilai `200`, sama dengan `2.0.0`).
- **Fungsi `VERSION_BUILD` (`0..99`):** Tetap `0` untuk rilis normal. Hanya dinaikkan (`1`, `2`, dst.) jika perlu membangun ulang APK atau mengunggah ulang build pada `versionName` yang sama tanpa menurunkan `versionCode`.
- **Riwayat transisi:** Pada rilis `v1.4.0`, `versionCode` beralih dari `13` ke `1040000`. Karena `1040000 > 13`, pembaruan bagi pengguna lama tetap berjalan mulus tanpa error *downgrade*.
- **Keamanan Gradle Configuration Cache:** `app/build.gradle.kts` membaca `version.properties` melalui `providers.fileContents(...)` dan memvalidasi rentang (`MAJOR 1..2000`, `MINOR/PATCH/BUILD 0..99`) agar perubahan file langsung terdeteksi tanpa merusak `org.gradle.configuration-cache=true`. Versi aplikasi **tidak** disimpan di `gradle/libs.versions.toml` karena berkas tersebut khusus untuk dependensi dan plugin.

### 2. Tabel Contoh Konversi

| `VERSION_MAJOR` | `VERSION_MINOR` | `VERSION_PATCH` | `VERSION_BUILD` | `versionName` | `versionCode` | Tag GitHub |
| :---: | :---: | :---: | :---: | :--- | :--- | :--- |
| `1` | `4` | `0` | `0` | `1.4.0` | `1040000` | `v1.4.0` |
| `1` | `4` | `1` | `0` | `1.4.1` | `1040100` | `v1.4.1` |
| `1` | `4` | `1` | `1` | `1.4.1` *(re-build)* | `1040101` | — |
| `1` | `10` | `0` | `0` | `1.10.0` | `1100000` | `v1.10.0` |
| `2` | `0` | `0` | `0` | `2.0.0` | `2000000` | `v2.0.0` |

### 3. Daftar Periksa Saat Merilis Versi Baru

1. **Perbarui `version.properties`** di root proyek:
   - Rilis *Patch* (perbaikan bug/keamanan): naikkan `VERSION_PATCH`, reset `VERSION_BUILD=0`.
   - Rilis *Minor* (fitur baru): naikkan `VERSION_MINOR`, reset `VERSION_PATCH=0` dan `VERSION_BUILD=0`.
   - Rilis *Major* (perombakan besar): naikkan `VERSION_MAJOR`, reset `VERSION_MINOR=0`, `VERSION_PATCH=0`, dan `VERSION_BUILD=0`.
2. **Perbarui catatan perubahan:**
   - Tambahkan bagian `## [x.y.z]` di `CHANGELOG.md` (dipakai otomatis oleh `.github/workflows/release.yml` sebagai *Release Notes*).
   - Tambahkan entri versi terbaru pada `AppChangelogCatalog.kt` beserta teks dwibahasa di `res/values/strings.xml` dan `res/values-en/strings.xml`.
3. **Verifikasi lokal sebelum push ke `main`:**
   - Jalankan `./gradlew ktlintCheck detekt lintDebug :app:testDebugUnitTest assembleDebug` untuk memastikan format, *lint*, serta sinkronisasi `BuildConfig.VERSION_NAME` dan `AppChangelogCatalog` lulus.
4. **Push ke `main`:**
   - Workflow `.github/workflows/release.yml` membaca `version.properties`, memeriksa apakah tag `v<versionName>` sudah ada, lalu membangun APK rilis bertanda tangan beserta checksum SHA-256 dan menerbitkannya ke GitHub Releases.

---

## Rencana Pengembangan Berikutnya (Pasca-v1.4.0)

Mengikuti praktik rekayasa perangkat lunak standar industri (*Stabilize & Clean First → Upgrade Separately → Build New Features*), pekerjaan setelah rilis **`v1.4.0`** disusun berurutan agar setiap fase terisolasi, minim risiko regresi, dan mudah diverifikasi di CI.

### Fase 1: `[x]` v1.4.1 [Patch] — Stabilisasi, Audit Dependensi, & Pembersihan Kode *(Selesai)*
*Fokus: Membersihkan sisa perubahan arsitektur v1.4.0 serta memangkas dependensi dan kode tak terpakai dalam commit terpisah sebelum melakukan pembaruan versi pustaka maupun penambahan fitur.*

- [x] **Langkah 1 — Audit Baseline Kualitas & Ukuran Build Pasca-v1.4.0:**
  - [x] Jalankan verifikasi penuh (`./gradlew ktlintCheck detekt lintDebug :app:testDebugUnitTest assembleDebug`) serta periksa laporan `lint-results-debug.html` untuk mendeteksi *unused resources*, API usang, dan peringatan performa.
  - [x] Periksa build rilis R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) dan pantau ukuran APK agar tetap efisien.
- [x] **Langkah 2 — Audit & Perampingan Dependensi (`gradle/libs.versions.toml` & `app/build.gradle.kts`):**
  - [x] Lakukan inspeksi graf dependensi (`./gradlew :app:dependencies` atau *Dependency Analysis Gradle Plugin* / `buildHealth`) untuk memetakan dependensi terpakai, transitif, dan menganggur.
  - [x] Hapus atau rapikan deklarasi redundan setelah diverifikasi aman oleh test & build (evaluasi `kotlinx-coroutines-core` yang sudah terbawa `kotlinx-coroutines-android`, kebutuhan eksplisit `androidx-compose-material-icons-core` di samping `material-icons-extended`, serta kelayakan `androidx-profileinstaller` bila belum ada *Baseline Profile*).
  - [x] Pastikan dependensi `androidTest` yang belum dipakai dalam pipeline pengujian benar-benar dibutuhkan atau dirapikan agar sinkronisasi Gradle lebih cepat.
- [x] **Langkah 3 — Penghapusan *Dead Code* & Resource Tak Terpakai:**
  - [x] Bersihkan kelas, fungsi, properti, string (`values/` & `values-en/`), serta resource drawable/layout yang tidak lagi dirujuk melalui analisis *Android Lint* (`UnusedResources`), *Detekt*, dan *Safe Delete*.
  - [x] Pastikan seluruh file tetap modular (`< 500` baris) dan seluruh rangkaian tes unit, Robolectric, migrasi Room, serta Compose UI tetap lulus 100%.
- [x] **Langkah 4 — Rilis Patch `v1.4.1`:**
  - [x] Naikkan `version.properties` (`VERSION_MAJOR=1`, `VERSION_MINOR=4`, `VERSION_PATCH=1`, `VERSION_BUILD=0`) untuk menghasilkan `versionCode` baru yang monoton.
  - [x] Perbarui `CHANGELOG.md`, `AppChangelogCatalog.kt`, dan teks dwibahasa di `strings.xml` lalu siap di-push ke `main` untuk memicu rilis otomatis.

---

### Fase 2: `[ ]` v1.4.2 [Patch] — Pembaruan Dependensi Terkendali & Penguatan Supply-Chain
*Fokus: Memisahkan pembaruan library dan SDK dari pembersihan kode agar akar penyebab regresi mudah dilacak bila terjadi masalah.*

- [ ] **Langkah 5 — Pembaruan Pustaka Minor/Patch & BOM secara Bertahap:**
  - [ ] Tinjau PR mingguan dari `.github/dependabot.yml` (prioritaskan perbaikan keamanan/bug pada `okhttp`, `retrofit`, `room`, `datastore`, `navigationCompose`, dan `pdfbox-android`).
  - [ ] Evaluasi pembaruan `composeBom` (`2024.09.00` ke rilis stabil terbaru) dalam PR terisolasi disertai verifikasi `MassPdfComposeUiTest`.
  - [ ] Jaga pembaruan `agp`, `kotlin`, dan `googleDevtoolsKsp` dalam satu paket kompatibel yang diuji bersama `ktlint` dan `detekt`.
- [ ] **Langkah 6 — Evaluasi `targetSdk` & Keamanan Rantai Pasok (*Supply Chain*):**
  - [ ] Evaluasi kesiapan menaikkan `targetSdk` dari `35` ke `36` setelah seluruh perilaku sistem Android 16 terverifikasi penuh.
  - [ ] Pertimbangkan pengaktifan Gradle *Dependency Verification* (`gradle/verification-metadata.xml`) untuk memvalidasi integritas checksum artefak unduhan di CI.

---

### Fase 3: `[ ]` v1.5.0 [Minor] — Pengembangan Fitur Baru di Atas Fondasi Bersih
*Fokus: Menambahkan fitur bernilai tinggi bagi pengguna setelah fondasi kode bersih dan dependensi berada di versi stabil terbaru.*

- [ ] **Langkah 7 — Fitur Produktivitas Pembaca & Performa:**
  - [ ] **Daftar Isi / *Outline* PDF (*Table of Contents*):** Menampilkan struktur bab/heading PDF di ruang baca untuk navigasi cepat dokumen panjang atau buku elektronik.
  - [ ] **Optimasi Startup (*Baseline Profile*):** Tambahkan `baseline-prof.txt` yang terukur (atau hapus `profileinstaller` bila tidak digunakan) untuk mempercepat peluncuran awal pada perangkat RAM 2–3 GB.
  - [ ] **Pengorganisasian Dokumen & Penyempurnaan UX:** Evaluasi fitur lanjutan sesuai masukan pengguna (mis. sematkan/favorit dokumen, pratinjau cepat, atau filter lanjutan).
- [ ] **Langkah 8 — Rilis Minor `v1.5.0`:**
  - [ ] Naikkan `version.properties` (`VERSION_MAJOR=1`, `VERSION_MINOR=5`, `VERSION_PATCH=0`, `VERSION_BUILD=0`), lengkapi pengujian fitur baru, serta perbarui `CHANGELOG.md` dan `AppChangelogCatalog.kt`.
