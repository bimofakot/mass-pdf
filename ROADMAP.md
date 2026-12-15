# Peta Jalan Pengembangan Mass PDF (Roadmap)

Dokumen ini menjadi cetak biru resmi dan daftar periksa bertahap (*milestone*) pengembangan **Mass PDF** agar setiap perubahan besar dieksekusi terstruktur, aman dari *bug*, dan langsung dapat diuji pada perangkat Android di Indonesia dari **Android 8.0 (API 26) hingga Android 16 (API 36)**.

---

## Prinsip & Keputusan Produk yang Disepakati

- **Distribusi Mandiri via GitHub Releases (Non-Play Store):** Aplikasi tidak ditargetkan ke Google Play Store sehingga dioptimalkan memakai izin akses penuh (`MANAGE_EXTERNAL_STORAGE` di Android 11–16 dan izin penyimpanan standar di Android 8.0–10) untuk membaca seluruh file PDF di HP secara otomatis.
- **Tanpa Tombol Pilih File Manual:** Tombol melayang *"Buka File"* dan tombol *"Pilih File PDF"* dihapus karena seluruh PDF di ponsel sudah dipindai otomatis. Penerimaan PDF dari WhatsApp, Telegram, atau aplikasi lain tetap aktif melalui intent *"Buka dengan"*.
- **Penamaan Versi (*Semantic Versioning* `MAJOR.MINOR.PATCH`):**
  - `PATCH` (`1.0.x`) untuk perbaikan bug, pengamanan, dan fondasi penyimpanan/performa.
  - `MINOR` (`1.x.0`) untuk penambahan fitur baru dan pembaruan antarmuka utama.
- **Target Perangkat Indonesia:** Optimal dari HP RAM kecil 2–3 GB berlayar sempit (`320dp–360dp`) hingga tablet/layar lipat (`>= 600dp`), serta patuh penuh pada standar Android 15/16 (bebas pustaka native `.so` sehingga otomatis lolos ukuran halaman memori **16 KB**, mendukung *Edge-to-Edge*, *Display Cutout*, dan *Predictive Back*).
- **Dua Jalur Changelog:**
  1. **`CHANGELOG.md` di GitHub:** Dokumentasi rilis lengkap untuk repositori dan sumber catatan pembaruan (*Release Notes*) pada fitur pembaruan otomatis aplikasi.
  2. **Changelog Dalam APK (Menu Pengaturan):** Ringkasan fitur baru berbahasa ramah pengguna yang dapat dibaca *offline* kapan saja.
- **Arah Visual & Warna Profesional:** Palet editorial *slate* dan biru kobalt berstandar kontras **WCAG AAA** untuk Mode Terang, Mode Gelap OLED, dan Mode Baca Sepia Hangat, dipadukan dengan font lokal **Plus Jakarta Sans** dan **Inter**.

---

## Riwayat Basis Saat Ini

### [x] v1.2.1 [Patch] — Perbaikan Akurasi Zoom & Gestur Ruang Baca *(Selesai)*
- [x] Memperbaiki pembesaran halaman di `ReaderScreen` menggunakan transformasi `graphicsLayer` berbasis titik fokus (*focal-point*) melalui `ReaderZoomMath` untuk mode Vertikal maupun Geser Horizontal.
- [x] Menyelaraskan posisi gulir vertikal `LazyColumn` dan batas geser halaman `HorizontalPager` saat zoom berubah lewat gestur cubit, ketuk dua kali, maupun tombol `-` / `100%` / `+`.
- [x] Memisahkan ambang *touch slop* dan momentum gulir satu jari saat diperbesar serta menambahkan unit test `ReaderZoomMath`.

### [x] v1.1.1 [Patch] — Perbaikan Bug Loading Tidak Berhenti & Stabilitas Pemindai *(Selesai)*
- [x] Mengatasi pemindaian ganda saat app dibuka (`onAppLaunched` vs `onAppResumed`), membungkus seluruh status *loading* dalam `try/finally`, serta memisahkan state gestur *Pull-to-Refresh* di `LibraryScreen`.
- [x] Mempercepat `PdfFileScanner` (cek ekstensi `.pdf` lebih dulu, lewati folder media murni seperti *WhatsApp Stickers/Images* dan `DCIM`, saring entri `MediaStore` hantu/cache, dan dukungan `ensureActive()`).
- [x] Mengatasi *race condition* `closeDocument()` vs `openDocument()` di `ReaderViewModel`, menambah *fallback* `content://` URI, perlindungan `Throwable`/`OutOfMemoryError`, serta tombol *Coba Lagi* pada halaman gagal render.
- [x] Memperbaiki `openBookmarkItem` agar tidak menimpa ukuran file/sumber pada `reading_history`, dan menyelaraskan ulang `docKey` riwayat/bookmark saat indeks `MediaStore` berubah.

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
*Fokus: Menyempurnakan lapisan penyimpanan, keandalan pindai seluruh HP/SD Card, pemisahan mutlak antara cache sampah dengan file PDF, serta perlindungan memori untuk HP berspesifikasi rendah.*

- [x] **Izin Akses Semua File (Android 8.0–16):**
  - [x] Deklarasikan `MANAGE_EXTERNAL_STORAGE` untuk Android 11–16 (API 30+) dengan alur tombol yang langsung membuka halaman toggle `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` khusus Mass PDF.
  - [x] Deklarasikan `READ_EXTERNAL_STORAGE` + `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="29"`) serta `android:requestLegacyExternalStorage="true"` untuk kompatibilitas Android 8.0–10.
- [x] **Pemindai Menyeluruh Internal & SD Card:**
  - [x] Gunakan `StorageManager.storageVolumes` untuk menelusuri penyimpanan internal maupun kartu SD eksternal secara dinamis.
  - [x] Cakup seluruh folder relevan secara otomatis: `WhatsApp Documents` (baik lokasi lama maupun `Android/media/com.whatsapp/...`), `Telegram`, `Download`, `Documents`, dan folder lain yang berisi `.pdf` (hapus filter yang membuang PDF di luar Unduhan/Dokumen).
- [x] **Pemisahan Tegas Cache Pengaturan vs File PDF:**
  - [x] Pindahkan penyimpanan file PDF eksternal/tautan yang perlu disimpan permanen dari `cacheDir/imported_pdfs` ke `filesDir/saved_pdfs` (serta hapus penghapusan otomatis 7 hari pada dokumen tersimpan).
  - [x] Pastikan **"Bersihkan Cache"** di Pengaturan **hanya** menghitung dan menghapus direktori sampah sementara (`thumbnails/`, `shared_pdfs/`, `sample/`, `updates/`), dan tidak pernah menyentuh dokumen PDF pengguna.
- [x] **Indeks Cepat Room (`cached_pdfs`) & Sinkronisasi:**
  - [x] Tambah tabel `cached_pdfs` di Room (menyimpan `docKey`, judul, URI, path lokal, kategori folder, ukuran, `lastModifiedMs`, dan `pageCount` yang diekstrak bertahap) untuk menghilangkan pindai ulang lambat saat aplikasi dibuka kembali.
  - [x] Sinkronkan otomatis penghapusan entri apabila file PDF dihapus dari luar aplikasi.
- [x] **Fondasi Hapus File Fisik Aman:**
  - [x] Sediakan operasi hapus fisik (`File.delete()` / `DocumentFile.delete()`) disertai pembersihan indeks `MediaStore.Files`, pembaruan `MediaScannerConnection.scanFile()`, dan pembersihan entri Room + cache thumbnail terkait.
- [x] **Optimasi HP RAM Kecil (2–3 GB) — *Low-RAM Guard*:**
  - [x] Deteksi `ActivityManager.isLowRamDevice` untuk membatasi lebar render maksimal ke `1440px` (dari `2048px`) dan memperketat ukuran cache bitmap agar bebas *OutOfMemoryError*.
  - [x] Ubah pembuatan thumbnail sampul di `ThumbnailCacheManager` menggunakan `Bitmap.Config.RGB_565` dan kompresi efisien (hemat ~50% RAM dan penyimpanan disk).

### [x] v1.0.0 — Rilis Awal & Penguatan Keamanan Dasar *(Selesai)*
- [x] Pembaca PDF native berbasis `PdfRenderer` dengan sinkronisasi `Mutex` dan `LruCache`.
- [x] Riwayat baca halaman terakhir dan bookmark halaman tersimpan lokal di Room Database.
- [x] Mode Baca Malam (`#121212`) dengan kanvas dasar putih solid agar PDF transparan tetap terbaca.
- [x] Pengaturan tema aplikasi (Sistem / Terang / Gelap), deteksi pembuka PDF default, dan pembaruan mandiri dari GitHub Releases.
- [x] Penguatan keamanan hasil audit awal:
  - [x] Penghapusan dependensi tidak terpakai (`logging-interceptor`, `moshi-kotlin`) dan izin `POST_NOTIFICATIONS` yang tidak diperlukan.
  - [x] Penolakan tautan `http://` tidak terenkripsi dan pengalihan HTTP, batas impor maksimal 100 MB, serta sanitasi *path traversal* pada nama file.
  - [x] Pemisahan direktori berbagi sementara (`shared_pdfs`) agar tidak menduplikasi daftar PDF luar.
  - [x] Pengunduhan pembaruan APK lewat `OkHttp` privat ke `cacheDir/updates` dengan validasi domain GitHub, verifikasi **SHA-256 wajib**, serta kecocokan nama paket dan sertifikat tanda tangan digital APK.
  - [x] Perbaikan bug muat ulang halaman saat rotasi layar, perbaikan distorsi rasio aspek saat *pinch-to-zoom*, pengecualian database/preferensi dari cloud backup, dan tes Robolectric keamanan dasar.

---

## Rencana Pengembangan Bertahap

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

### [x] v1.2.0 [Minor] — Rombakan Ruang Baca (`ReaderScreen`), Kontrol Zoom, Mode Sepia, & Catatan Bookmark *(Selesai)*
*Fokus: Meningkatkan kenyamanan membaca dengan memindahkan kontrol sekunder ke header atas, menyediakan tombol zoom eksplisit di area jempol, serta memperkaya fitur ruang baca.*

- [x] **Header Atas Ruang Baca yang Jelas & Informatif:**
  - [x] Pastikan **nama file PDF yang sedang dibuka terbaca jelas di Header Atas** (proporsi lebar terjaga dan tidak tertutup ikon).
  - [x] Susun kontrol atas: Tombol Kembali `←`, Nama PDF, pil `Hal X / Y` (ketuk untuk lompat halaman), **Bookmark (+ Catatan)**, dan **Menu `⋮`** (*Layar Tetap Menyala*, *Kunci Rotasi*, *Potong Margin Putih*, *Slider Kecerahan Baca*, *Bagikan*, *Info Dokumen*). *(Tombol Cari Teks dalam PDF diaktifkan bersamaan dengan mesin pencariannya di v1.3.0 agar tidak ada tombol non-aktif).*
- [x] **Bilah Melayang Bawah (*Compact* Area Jempol):**
  - [x] *Scrubber / Slider* halaman tipis di bagian atas bilah beserta gelembung pratinjau nomor halaman saat digeser.
  - [x] Tombol zoom eksplisit: **Zoom Out (`-`)**, **Indikator / Reset (`100%` / *Fit Width*)**, dan **Zoom In (`+`)** selain gestur cubit dua jari dan ketuk dua kali.
  - [x] Pengalih cepat tema baca: **Terang** • **Sepia Hangat** • **Mode Malam**.
  - [x] Pengalih cepat mode gulir: **Gulir Vertikal Berkelanjutan ↔ Geser Horizontal per Halaman**.
- [x] **Fitur Kenyamanan & Layar Penuh:**
  - [x] **Mode Sepia Hangat:** Kanvas krem buku (`#FBF0D9`) dengan tinta cokelat espresso (`#451A03`) dan *color filter* hangat untuk baca jangka panjang.
  - [x] **Potong Margin Putih (*Auto-Crop*):** Opsi memangkas tepi putih kosong agar teks jurnal atau e-book tampil lebih besar di layar HP.
  - [x] **Slider Kecerahan Layar Khusus Baca:** Mengatur kecerahan jendela pembaca tanpa mengubah setelan sistem permanen.
  - [x] **Aman Poni & Kamera (*Display Cutout*):** Terapkan `displayCutoutPadding()` pada `ReaderScreen` agar tampilan tidak terpotong lubang kamera saat membaca dalam mode *landscape*.
- [x] **Catatan Singkat Bookmark (`BookmarkEntity.note`):**
  - [x] Tambah dialog input/edit catatan singkat saat menandai halaman di `ReaderScreen` maupun dari daftar di tab `Bookmark`.

---

### [x] v1.3.0 [Minor] — Pencarian Teks Dalam PDF (Semua Android 8–16), Password, Cetak, & Pemolesan Akhir *(Selesai)*
*Fokus: Menghadirkan fitur lanjutan yang bekerja konsisten di semua versi Android (8.0–16) dengan tetap menjaga ukuran APK ringan.*

- [x] **Pencarian Teks di Dalam Isi PDF — Mendukung SEMUA Versi Android (8.0–16):**
  - [x] Terapkan arsitektur *hybrid* bebas pustaka C/C++ `.so` (tetap patuh aturan **16 KB page size** Android 15/16):
    - [x] Gunakan API native `PdfRenderer.searchText` / `PdfRendererPreV` pada perangkat Android 15+ atau Android 11–14 dengan SDK Extension >= 13 bila tersedia.
    - [x] Gunakan pustaka *pure-JVM/Kotlin* (**`PdfBox-Android`** dengan optimasi R8/ProGuard) sebagai mesin ekstraksi & pencarian teks lintas semua versi **Android 8.0–16 (API 26–36)** sehingga fitur cari kata di dalam isi PDF beserta lompat ke halaman dan cuplikan teks match berfungsi di **seluruh HP pengguna**.
  - [x] Tampilkan bilah cari di dalam `ReaderScreen` dengan navigasi hasil (*Sebelumnya / Berikutnya*, daftar cuplikan halaman hasil, dan status jumlah temuan).
- [x] **Dukungan PDF Berpassword:**
  - [x] Ganti pesan penolakan `SecurityException` dengan dialog input kata sandi yang aman (gunakan `LoadParams` native pada Android 15+ / `PdfRendererPreV`, atau dekripsi *in-memory* / sesi privat sementara untuk perangkat lama).
- [x] **Cetak Dokumen PDF (`PrintManager`):**
  - [x] Tambah opsi **Cetak PDF** di menu `⋮` `ReaderScreen` memakai `PrintDocumentAdapter`, dengan penanganan *stream* `ParcelFileDescriptor` aman anti-bocor dan dukungan `CancellationSignal`.
- [x] **Pemolesan Akhir, Lokalisasi, & Panduan Merek HP Indonesia:**
  - [x] Sentralisasikan 100% teks antarmuka ke `res/values/strings.xml`.
  - [x] Lengkapi panduan spesifik merek HP populer di Indonesia (*Samsung Auto Blocker*, *Xiaomi HyperOS/MIUI*, *OPPO ColorOS*, *Vivo FuntouchOS*) untuk pengaturan Default PDF, izin semua file, dan pembaruan APK GitHub.
  - [x] Hubungkan otomatisasi catatan rilis `.github/workflows/release.yml` dengan `CHANGELOG.md` agar jendela update di dalam aplikasi otomatis menampilkan catatan versi rapi.
  - [x] Perluas tes unit dan Robolectric untuk seluruh alur baru (`cached_pdfs`, penghapusan file, pencarian teks dalam PDF, catatan bookmark, dan pembersihan cache).
