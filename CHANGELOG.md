# Catatan Perubahan (Changelog) Mass PDF

Seluruh perubahan penting pada aplikasi **Mass PDF** dicatat di dokumen ini. Penomoran versi mengikuti standar [Semantic Versioning](https://semver.org/lang/id/) (`MAJOR.MINOR.PATCH`).

> Catatan: Rangkuman perubahan versi yang mudah dibaca pengguna awam juga disediakan langsung di dalam aplikasi melalui menu **Pengaturan → Riwayat Perubahan** (mulai `v1.1.0`), sementara peta jalan fitur mendatang dapat dilihat di [**ROADMAP.md**](ROADMAP.md).

---

## [1.4.2] - 2026-12-24

### Diperbaiki & Ditingkatkan
- **Keamanan:** Validasi redirect manual per-hop (HTTPS & anti-SSRF) di `IntentPdfImporter` serta verifikasi sertifikat penandatanganan APK *fail-closed* di `ApkIntegrityVerifier`.
- **Stabilitas & Lifecycle:** Menjaga state Reader & sesi dekripsi saat rotasi/ubah tema, mengganti tumpukan `Reader(A)` → `Reader(B)` dengan `popUpTo` + `launchSingleTop`, dan *flush* progres halaman terakhir dengan `NonCancellable`.
- **Penyimpanan & Memori:** Menutup `ParcelFileDescriptor` dan menghapus file dekripsi sementara saat `PdfRenderer` gagal, mencegah *false-delete* di `PdfFileDeleter`, serta melindungi riwayat & bookmark saat volume (SD card/OTG) tidak ter-mount.
- **UI:** Memperbaiki judul `AppErrorAlertDialog` dari "Info Dokumen" menjadi "Terjadi Kendala" (`dialog_error_title`).
- **Pengujian:** Menambah uji Robolectric untuk proteksi SSRF, verifikasi sertifikat *fail-closed*, pencegahan *false-delete*, dan perlindungan riwayat/bookmark.

---

## [1.4.1] — Perampingan Dependensi, Pembersihan Resource, & Kualitas Kode

### Diperbaiki & Ditingkatkan
- **Perampingan Dependensi Gradle:** Menghapus deklarasi redundan (`kotlinx-coroutines-core`, `material-icons-core`) serta dependensi `androidTest` yang tidak terpakai (`espresso-core`, `ui-test-junit4`) dari `gradle/libs.versions.toml` dan `app/build.gradle.kts` sambil mempertahankan `profileinstaller` untuk optimasi runtime APK.
- **Pembersihan *Dead Resource* & Manifest:** Menghapus `colors.xml` serta string tak terpakai (`error_picked_pdf_unreadable`, `reader_feedback_bookmark_added`) di kedua lokalisasi (`values` & `values-en`), memindahkan ikon adaptif ke `mipmap-anydpi` (tanpa kualifier usang `-v26`), dan menghapus `android:label` redundan pada `MainActivity`.
- **Peningkatan Kualitas Kode & KTX:** Mengadopsi ekstensi Android KTX (`toUri()`, `toColorInt()`, `createBitmap()`), menghapus `super.onCleared()` kosong di `ReaderViewModel`, dan menstandarkan urutan parameter `modifier` pada `PdfDocumentListCard` serta `PdfDocumentGridCard`.

---

## [1.4.0] — Dukungan Bahasa Inggris, Arsitektur Modern, & Standar Kualitas Industri

### Ditambahkan
- **Dukungan Bahasa Inggris Penuh (`values-en`) & Per-App Language:** Aplikasi kini mendukung **Bahasa Indonesia** maupun **Bahasa Inggris** secara menyeluruh sesuai bahasa sistem atau pengaturan bahasa per aplikasi Android (`locales_config.xml`).
- **Navigasi Type-Safe & Predictive Back Android 14+:** Perpindahan antar layar kini menggunakan **Navigation Compose** (`@Serializable` `MassPdfRoute`) dengan dukungan *Predictive Back*, pembersihan state ruang baca yang rapi, serta arsitektur **AppContainer DI** dan `DispatcherProvider`.
- **Standarisasi Kualitas & CI Otomatis GitHub:** Integrasi penuh **ktlint**, **Detekt** (`maxIssues: 0`), **Android Lint**, ekspor skema Room (`schemas/.../2.json`) + uji migrasi v1→v2, serta alur **GitHub Actions CI**, **Dependabot**, dan **CODEOWNERS**.

### Diperbaiki & Ditingkatkan
- **Migrasi Paket Resmi & Modularisasi File:** Seluruh kode sumber dan pengujian diselaraskan ke paket resmi `com.massbim.masspdf`, memisahkan komponen besar (*Reader*, *PdfRenderEngine*, *AppUpdateManager*, dan *Library*) menjadi modul ringkas di bawah 500 baris per file.
- **Perluasan Pengujian Otomatis:** Penambahan pengujian `MockWebServer` untuk alur cek rilis/ETag/SHA-256 `AppUpdateManager`, uji migrasi skema Room v1→v2, serta pengujian antarmuka **Jetpack Compose UI** untuk layar utama dan Pengaturan.

---

## [1.3.2] — Perbaikan Validasi Stream, Ganti Nama Scoped Storage, Cache Thumbnail, & Isolasi Ruang Baca

### Diperbaiki & Ditingkatkan
- **Ganti Nama File Scoped Storage & Deduplikasi Bookmark:** Penggantian nama file (`PdfFileRenamer`) kini meneruskan ke jalur *fallback* `DocumentsContract` maupun pembaruan `MediaStore` (`DISPLAY_NAME`) ketika path lokal tidak dapat diakses langsung, serta `renameDocumentEntries` mencegah duplikasi bookmark pada halaman yang sama saat `docKey` berubah.
- **Validasi Header PDF & Pemulihan Cache Thumbnail:** `PdfValidator` membaca seluruh 5 byte header `%PDF-` secara berulang hingga tuntas agar tidak gagal palsu pada *stream* data bertahap. `ThumbnailCacheManager` menulis cache via file sementara atomik dan otomatis menghapus file thumbnail rusak agar dirender ulang.
- **Isolasi Ruang Baca, Pencarian Teks, Cetak PDF, & Keamanan Pembaruan:** Dialog dan state posisi gulir/halaman ruang baca diisolasi per `docKey` dan dipertahankan saat rotasi layar, keyboard bilah cari tidak lagi muncul mendadak saat memutar layar di hasil pencarian, sorotan cuplikan hasil cari aman terhadap indeks karakter Unicode, penutupan `ParcelFileDescriptor` pada cetak PDF diselesaikan sebelum *callback* sistem dipanggil, serta pengunduhan APK pembaruan memakai file sementara atomik dan validasi format tag rilis.

---

## [1.3.1] — Perbaikan Stabilitas Ruang Baca, Hapus File, & Sinkronisasi

### Diperbaiki & Ditingkatkan
- **Akurasi Hapus Permanen & Sinkronisasi Indeks:** Penghapusan file tanpa izin akses semua file tidak lagi memberi laporan berhasil palsu; proses diteruskan ke `ContentResolver`/`DocumentsContract`. Rekonsiliasi indeks kini mempertahankan riwayat baca terbaru serta mencegah duplikasi bookmark.
- **Stabilitas Ruang Baca & Rotasi Layar:** Ganti mode gulir Vertikal ↔ Horizontal tidak lagi mereset posisi halaman ke awal, bilah pencarian teks dan dialog kata sandi bertahan saat rotasi layar, progres halaman terakhir tetap tersimpan saat keluar cepat, dan label persentase kecerahan (`5%` dan `100%`) ditampilkan dengan benar.
- **Keamanan Pembaruan, Impor File, & Pembaruan Daftar:** Pembaruan tertunda dilewati otomatis jika versi terpasang sudah terbaru, impor PDF dan pengambilan metadata rilis memakai pembatasan ukuran serta file sementara agar dokumen lama tetap aman, *overlay loading* memblokir sentuhan di belakangnya, dan daftar dokumen diperbarui secara atomik.

---

## [1.3.0] — Cari Teks Dalam PDF (Semua Android 8–16), Password, Cetak, & Panduan Merek HP

### Ditambahkan
- **Pencarian Teks di Dalam Isi PDF (Android 8.0–16):** Bilah cari langsung di ruang baca (`ReaderScreen`) untuk memindai seluruh halaman PDF secara lokal (kombinasi API native Android 15+/Extension 13 dan mesin *pure-JVM* `PdfBox-Android` tanpa pustaka `.so`), lengkap dengan navigasi hasil *Sebelumnya / Berikutnya*, jumlah temuan, dan daftar cuplikan halaman hasil.
- **Dukungan PDF Berpassword:** Dialog input kata sandi yang aman untuk membuka file PDF terenkripsi dengan `LoadParams` native di Android terbaru maupun dekripsi sesi privat sementara di perangkat Android 8–14.
- **Cetak Dokumen PDF (`PrintManager`):** Opsi **Cetak PDF** di menu `⋮` ruang baca memakai `PrintDocumentAdapter` dengan pembacaan aliran file anti-bocor dan pembatalan cetak yang responsif.
- **Panduan Merek HP Indonesia di Pengaturan:** Halaman panduan langkah demi langkah yang mendeteksi otomatis merek perangkat (*Samsung Auto Blocker*, *Xiaomi HyperOS/MIUI*, *OPPO/realme ColorOS*, dan *Vivo/iQOO Funtouch OS*) untuk mengatur Default PDF, izin akses semua file, dan pemasangan pembaruan APK GitHub.

### Diperbaiki & Ditingkatkan
- **Sentralisasi Penuh Teks Antarmuka:** Memindahkan seluruh teks layar, dialog, tab, dan deskripsi aksesibilitas ke `res/values/strings.xml`.
- Memperluas cakupan pengujian unit dan Robolectric untuk pencarian teks dalam PDF, dekripsi PDF berpassword, pencetakan PDF, deteksi panduan merek HP, sinkronisasi `cached_pdfs`, catatan bookmark, dan isolasi pembersihan cache.

---

## [1.2.1] — Perbaikan Akurasi Zoom & Gestur Ruang Baca

### Diperbaiki & Ditingkatkan
- Mengganti logika pembesaran halaman di `ReaderScreen` ke transformasi layer berbasis titik fokus (*focal-point*) (`ReaderZoomMath`) sehingga posisi teks di bawah jari tetap terkunci akurat saat mencubit dua jari, mengetuk dua kali, maupun menekan tombol `-` / `100%` / `+`.
- Menyelaraskan posisi gulir vertikal `LazyColumn` (`TransformOrigin(0.5f, 0f)` + `dispatchRawDelta`) dan batas geser halaman pada mode Geser Horizontal (`HorizontalPager`) agar halaman tidak melompat atau terpotong saat diperbesar.
- Menambahkan pemisahan *touch slop* pada gestur sentuh agar ketukan kontrol, ketuk dua kali, dan geser satu jari saat zoom terasa responsif dan bebas konflik.

---

## [1.2.0] — Rombakan Ruang Baca, Mode Sepia, & Catatan Bookmark

### Ditambahkan
- **Header Atas Ruang Baca Lebih Jelas:** Nama file PDF tampil lebih lapang tanpa tertutup banyak ikon, disertai pil lompat halaman `Hal X / Y`, tombol Bookmark (+ catatan), dan menu `⋮` (*Layar Tetap Menyala*, *Kunci Rotasi*, *Potong Margin Putih*, *Kecerahan Baca*, *Bagikan PDF*, *Info Dokumen*).
- **Bilah Jempol Melayang Baru:** *Slider* halaman cepat dengan gelembung pratinjau nomor halaman, tombol **Zoom `-` / `100%` / `+`**, pengalih mode baca (**Gulir Vertikal ↔ Geser Horizontal** per halaman), serta pemilih cepat **Terang • Sepia • Malam**.
- **Mode Sepia Hangat:** Kanvas krem buku (`#FBF0D9`) dengan tinta cokelat espresso (`#451A03`) untuk kenyamanan membaca jangka panjang.
- **Potong Margin Putih (*Auto-Crop*):** Pemangkasan otomatis tepi putih kosong pada halaman PDF agar teks tampil lebih besar dan lega di layar ponsel.
- **Kecerahan Baca Khusus & Aman Poni Kamera:** Pengaturan kecerahan layar hanya saat berada di ruang baca dan dukungan *display cutout* untuk mode mendatar (*landscape*).
- **Catatan Singkat Bookmark:** Dialog tambah dan edit catatan singkat saat menandai halaman di ruang baca maupun langsung dari daftar di tab `Bookmark`.

---

## [1.1.1] — Perbaikan Bug Loading Tidak Berhenti & Stabilitas Pemindai

### Diperbaiki & Ditingkatkan
- Mengatasi bug indikator *loading* (`Pull-to-Refresh` / *shimmer* Pustaka serta `"Memuat halaman..."` di ruang baca) yang pada kondisi tertentu terus berputar tanpa berhenti akibat pemindaian ganda di awal buka, ketiadaan blok `finally`, serta kondisi balapan `closeDocument()` vs `openDocument()`.
- Mempercepat pemindaian `PdfFileScanner` secara drastis dengan memeriksa akhiran `.pdf` sebelum panggilan metadata file, melewati folder khusus media non-PDF (`DCIM`, `Pictures`, `Movies`, `Music`, `WhatsApp Stickers/Images/Voice Notes`), menyaring baris `MediaStore` hantu/cache internal, dan mendukung pembatalan korutin kooperatif.
- Menambahkan *fallback* pembacaan `content://` URI pada `PdfRenderEngine` dan `ThumbnailCacheManager` saat `localPath` belum memiliki izin baca langsung, serta tombol **Coba Lagi** jika satu halaman gagal dirender.
- Melindungi seluruh flag *loading* (`_isScanning`, `_isImportingExternal`, `_isCheckingUpdate`, `_isDownloadingUpdate`, dan `ReaderUiState.Loading`) dengan blok `try / finally` dan penanganan `Throwable`/`OutOfMemoryError`.
- Memperbaiki metadata `openBookmarkItem` agar membuka dari tab Bookmark tidak menimpa ukuran berkas riwayat baca menjadi `0 KB`, serta menyelaraskan ulang kunci riwayat & bookmark ketika file terindeks ulang oleh `MediaStore`.

---

## [1.1.0] — Navigasi 3 Tab, Pencarian Auto-Keyboard, Pustaka Pro, & Changelog APK

### Ditambahkan
- Navigasi adaptif **3 Tab** (`Pustaka` • `Cari` • `Bookmark`) di ponsel serta otomatis beralih menjadi `NavigationRail` pada layar tablet/lipat (`>= 600dp`), dan pemindahan `Pengaturan` ke ikon header atas lengkap dengan `BackHandler`.
- Tab **Cari** yang otomatis memunculkan keyboard saat dibuka, otomatis menutup keyboard saat daftar hasil digulir, chip filter cepat (*WhatsApp*, *Hari Ini*, *> 5 MB*), serta riwayat pencarian lokal.
- Karusel ringkas **Terakhir Dibaca** di bagian atas `Pustaka` beserta tombol **Lihat Semua** ke halaman riwayat penuh (`RecentScreen`) dengan opsi hapus satuan dan bersihkan seluruh riwayat tanpa menyentuh file PDF asli.
- Pengalih tampilan **Daftar ↔ Grid Sampul** (`GridCells.Adaptive`), chip filter sumber folder, *Pull-to-Refresh*, animasi *shimmer* saat memindai, dan progres baca per kartu yang aman terhadap skala font besar.
- Menu kartu `⋮` pada setiap dokumen (*Buka*, *Bagikan*, *Ganti Nama* aman dengan sanitasi & sinkronisasi indeks, *Info Detail* lokasi path lengkap, serta dialog konfirmasi detail sebelum *Hapus Permanen*).
- Penampil **Riwayat Perubahan** *offline* di dalam menu Pengaturan.

### Diperbaiki & Ditingkatkan
- Menghapus tombol manual *"Buka File / Pilih File PDF"* karena seluruh dokumen PDF sudah dipindai otomatis oleh aplikasi.
- Penyegaran palet warna editorial berstandar kontras tinggi **WCAG AAA** untuk Mode Terang dan Mode Gelap OLED (`#0B0F19` / `#121212`).

---

## [1.0.4] — Pemasangan Pembaruan Lebih Praktis & Pesan Rilis Bersih

### Diperbaiki & Ditingkatkan
- Pemasangan pembaruan di dalam aplikasi kini memakai pemasang bawaan Android langsung tanpa membungkus ulang lewat pemasang eksternal.
- Catatan pembaruan disaring lebih ketat agar tidak lagi menampilkan kode, tautan, atau teks teknis yang membingungkan.
- Penjelasan singkat mengenai pemindaian keamanan bawaan sistem Android saat memperbarui aplikasi.

---

## [1.0.3] — Catatan Pembaruan Rapi & Informatif

### Diperbaiki & Ditingkatkan
- Menghubungkan workflow rilis otomatis dengan `CHANGELOG.md` agar catatan rilis di GitHub dan jendela update aplikasi langsung menampilkan ringkasan fitur bahasa Indonesia yang rapi.
- Membersihkan teks teknis (`SHA-256`, `What's Changed`, tautan commit) pada tampilan popup pembaruan di dalam aplikasi dan mengambil catatan otomatis dari `CHANGELOG.md` bila rilis tidak memiliki ringkasan ramah pengguna.
- Menampilkan perbandingan versi terpasang dan versi terbaru (`v1.0.2 → v1.0.3`) di jendela pembaruan.

---

## [1.0.2] — Perbaikan Pembaruan Otomatis GitHub Releases

### Diperbaiki & Ditingkatkan
- Menyimpan metadata rilis terbaru (`CachedUpdateData`) di DataStore sehingga respons `304 Not Modified` tetap memunculkan notifikasi pembaruan selama aplikasi belum diperbarui.
- Menambahkan jalur cadangan (*fallback*) otomatis ke halaman web `github.com/.../releases/latest` saat `api.github.com` terkena batas permintaan (`403` / `429`).
- Menambahkan overlay loading yang jelas saat APK pembaruan sedang diunduh dan diverifikasi SHA-256.

---

## [1.0.1] — Fondasi Pemindaian Penuh, Isolasi Cache, & Optimasi RAM Kecil

### Ditambahkan
- Deklarasi izin akses penuh `MANAGE_EXTERNAL_STORAGE` (Android 11–16) dengan tombol langsung ke halaman izin Mass PDF serta dukungan izin penyimpanan Android 8.0–10 (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `requestLegacyExternalStorage`).
- Pemindai menyeluruh penyimpanan internal dan SD Card melalui `StorageManager.storageVolumes`, mencakup `WhatsApp Documents` (lokasi lama & `Android/media/com.whatsapp/...`), `Telegram`, `Download`, `Documents`, dan folder lain berisi `.pdf`.
- Tabel indeks cepat `cached_pdfs` di Room Database (`MIGRATION_1_2`) beserta ekstraksi jumlah halaman bertahap dan sinkronisasi otomatis bila file dihapus dari luar aplikasi.
- Fondasi penghapusan file fisik PDF yang membersihkan file asli, indeks `MediaStore`, entri Room, dan thumbnail terkait.
- *Low-RAM Guard* pada `PdfRenderEngine` (`1440px` pada perangkat RAM kecil) serta thumbnail `Bitmap.Config.RGB_565` dengan kompresi JPEG 85 untuk menghemat RAM dan ruang disk.

### Diperbaiki & Diamankan
- Pemisahan tegas penyimpanan dokumen PDF eksternal ke `filesDir/saved_pdfs` beserta migrasi otomatis dari `cacheDir/imported_pdfs` dan penghapusan batas kedaluwarsa 7 hari.
- Tombol **Bersihkan Cache** di Pengaturan kini hanya menghitung dan menghapus sampah sementara (*Pratinjau Sampul*, *Salinan Sementara Berbagi*, *Sisa File Pembaruan*) tanpa pernah menyentuh file PDF pengguna.

---

## [1.0.0] — Rilis Awal & Penguatan Keamanan Dasar

### Ditambahkan
- Pembaca PDF *offline* berbasis `PdfRenderer` native Android dengan dukungan Android 8.0 Oreo (API 26) ke atas.
- Pemindai folder `Unduhan` dan `Dokumen` dengan pratinjau sampul halaman pertama (`120×160px`), pencarian nama file, serta pengurutan (*Terbaru*, *Nama A-Z*, *Ukuran Terbesar*).
- Dukungan membuka PDF langsung dari WhatsApp maupun aplikasi lain melalui `ACTION_VIEW` serta fitur berbagi file asli lewat `FileProvider`.
- Ruang baca dengan Mode Baca Malam (`#121212`), *pinch-to-zoom*, ketuk dua kali untuk memperbesar, lompat halaman, simpan layar tetap menyala, kunci rotasi, dan penanda Bookmark halaman.
- Penyimpanan progres halaman terakhir dan bookmark secara lokal menggunakan Room Database dan Preferences DataStore.
- Deteksi status aplikasi pembuka PDF utama (*default*) beserta panduan pengaturannya, serta pemeriksa pembaruan otomatis dari GitHub Releases.

### Diperbaiki & Diamankan
- Penghapusan pustaka tidak terpakai (`logging-interceptor`, `moshi-kotlin`) dan izin `POST_NOTIFICATIONS` yang tidak diperlukan untuk menjaga ukuran APK tetap ~3 MB.
- Penolakan tautan `http://` tidak terenkripsi dan pengalihan HTTP demi keamanan, pembatasan impor PDF maksimal 100 MB, serta sanitasi nama file terhadap *path traversal*.
- Pemisahan folder sementara berbagi (`shared_pdfs`) agar file yang dibagikan tidak menduplikasi daftar PDF di pustaka.
- Pengunduhan APK pembaruan via `OkHttp` privat ke direktori cache internal dengan validasi domain resmi GitHub, verifikasi wajib checksum `SHA-256`, kecocokan paket `com.massbim.masspdf`, dan kecocokan tanda tangan digital APK.
- Perbaikan muat ulang halaman saat rotasi layar di ruang baca, perbaikan distorsi rasio aspek saat *zoom*, pengecualian basis data lokal dari cloud backup, dan penambahan tes Robolectric verifikasi keamanan.
