# Catatan Perubahan (Changelog) Mass PDF

Seluruh perubahan penting pada aplikasi **Mass PDF** dicatat di dokumen ini. Penomoran versi mengikuti standar [Semantic Versioning](https://semver.org/lang/id/) (`MAJOR.MINOR.PATCH`).

> Catatan: Rangkuman perubahan versi yang mudah dibaca pengguna awam juga disediakan langsung di dalam aplikasi melalui menu **Pengaturan → Riwayat Perubahan** (mulai `v1.1.0`), sementara peta jalan fitur mendatang dapat dilihat di [**ROADMAP.md**](ROADMAP.md).

---

## [Rencana Berikutnya] — Lihat [ROADMAP.md](ROADMAP.md)

### Rencana `v1.0.1` *(Patch — Fondasi Penyimpanan & Performa)*
- Akses pindai menyeluruh penyimpanan internal dan kartu SD untuk Android 8.0–16 (`MANAGE_EXTERNAL_STORAGE` di Android 11–16 + penyimpanan standar di Android 8–10), mencakup `WhatsApp Documents`, `Telegram`, `Download`, dan `Documents`.
- Pemisahan tegas antara pembersihan cache sementara di Pengaturan dengan penyimpanan file PDF agar dokumen pengguna tidak pernah ikut terhapus.
- Indeks metadata PDF inkremental di Room Database untuk mempercepat pemuatan daftar file.
- Optimasi memori (*Low-RAM Guard*) untuk ponsel berspesifikasi RAM 2–3 GB serta thumbnail `RGB_565`.
- Fondasi penghapusan file fisik PDF yang tersinkronisasi dengan `MediaStore` dan database aplikasi.

### Rencana `v1.1.0` *(Minor — Navigasi 3 Tab, Cari Auto-Keyboard & Pustaka Pro)*
- Menghapus tombol manual *"Buka File / Pilih File"* karena seluruh PDF sudah terpindai otomatis.
- Navigasi baru **3 Tab** (`Pustaka` • `Cari` • `Bookmark`) pada ponsel, otomatis menjadi `NavigationRail` pada tablet/layar lebar, dan pemindahan menu `Pengaturan` ke header atas.
- Tab `Cari` otomatis memunculkan keyboard saat dibuka dan turun otomatis saat daftar hasil digulir.
- Pembaruan halaman `Pustaka`: karusel *compact* `Terakhir Dibaca` (10–20 item) dengan tombol `Lihat Semua >` ke halaman riwayat penuh, pengalih tampilan Daftar ↔ Grid Sampul, chip filter sumber, *Pull-to-Refresh*, *shimmer loading*, ganti nama file, info path lengkap, serta dialog konfirmasi detail sebelum menghapus PDF permanen.
- Pembaruan palet warna profesional berstandar kontras tinggi dan penampil Riwayat Perubahan *offline* di dalam Pengaturan.

### Rencana `v1.2.0` *(Minor — Rombakan Ruang Baca & Catatan Bookmark)*
- Penataan ulang ruang baca: nama PDF yang sedang dibuka terbaca jelas di header atas bersama kontrol sekunder di menu `⋮`, sedangkan bilah jempol bawah berfokus pada *slider* halaman cepat, tombol **Zoom `-` / `100%` / `+`**, pilihan tema baca, dan mode gulir.
- Penambahan **Mode Sepia Hangat**, **Potong Margin Putih (*Auto-Crop*)**, **Slider Kecerahan Khusus Baca**, perlindungan *display cutout* saat mode mendatar, serta dukungan menambah/mengedit catatan singkat pada Bookmark.

### Rencana `v1.3.0` *(Minor — Fitur Lanjutan Native & Lintas Semua Versi Android)*
- **Pencarian teks di dalam isi PDF** yang berfungsi di seluruh versi **Android 8.0 hingga Android 16** (kombinasi native `PdfRenderer` dan parser *pure-JVM/Kotlin* tanpa pustaka `.so` sehingga tetap ringan dan kompatibel 16 KB *page size*).
- Dukungan membuka PDF berpassword, fitur **Cetak PDF** lewat `PrintManager`, sentralisasi penuh `strings.xml`, dan panduan khusus merek ponsel populer di Indonesia.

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
