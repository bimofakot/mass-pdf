# Pernyataan Aksesibilitas Mass PDF

**Mass PDF** (`com.massbim.masspdf`) dirancang agar nyaman diakses dan dioperasikan oleh semua pengguna Android, termasuk pengguna dengan kebutuhan penglihatan rendah, sensitivitas cahaya, maupun penggunaan perangkat satu tangan.

---

## Komitmen & Fitur Aksesibilitas

### 1. Kontras Warna Material 3 & Keterbacaan Dokumen
- **Palet Warna Kontras Tinggi:** Mengadopsi sistem warna **Material Design 3** dengan kombinasi biru bersih (`#2563EB`) pada latar netral terang (`#F8FAFC` / `#FFFFFF`) serta lencana status hijau berkontras jelas.
- **Pelindung Teks pada PDF Transparan:** Sebelum halaman dirender oleh `PdfRenderer`, kanvas `ARGB_8888` selalu diisi warna putih solid (`Color.WHITE`) agar teks hitam pada dokumen PDF berlatar transparan tidak hilang atau sulit dibaca.
- **Mode Baca Malam Anti-Silau (`#121212`):** Menggunakan filter `ColorMatrix` khusus yang mengubah latar kertas putih menjadi abu-abu gelap `#121212` dan teks gelap menjadi abu-abu terang lembut (`#E4E4E4`) untuk mengurangi kelelahan mata saat membaca lama.

### 2. Tipografi Bersih & Skala Font Sistem
- Menggunakan pasangan font lokal **Plus Jakarta Sans** dan **Inter** yang bersih, tajam, serta mendukung ukuran font berbasis `sp` sehingga tetap mengikuti preferensi pembesaran teks sistem Android pengguna.

### 3. Navigasi Ergonomis Satu Ibu Jari (*Thumb-Friendly*)
- **Bilah Navigasi Bawah 4 Tab:** Menu utama (*Semua, Terakhir, Bookmark, Pengaturan*) dan tombol **Buka File** ditempatkan di area bawah layar agar mudah dijangkau satu ibu jari pada ponsel berlayar besar.
- **Bilah Kontrol Mengambang di Layar Baca:** Kontrol penting (Mode Malam, Lompat Halaman, Layar Tetap Menyala, Kunci Rotasi, Bagikan) berada di bagian bawah layar baca dan dapat ditampilkan atau disembunyikan dengan satu ketukan.
- **Ukuran Target Sentuh & Pembaca Layar:** Seluruh tombol interaktif menerapkan ukuran minimal `48.dp` (`minimumInteractiveComponentSize`) serta menyertakan deskripsi konten (`contentDescription`) untuk dukungan **TalkBack**, dilengkapi penanganan *edge-to-edge* agar kontrol tidak tertutup *notch* maupun bilah navigasi sistem.

### 4. Dukungan Tema Terang, Gelap, & Ikuti Sistem
- Pengguna dapat memilih tema **Ikuti Sistem**, **Terang**, atau **Gelap** secara langsung melalui tab **Pengaturan**.

---

## Masukan & Pelaporan Kendala Aksesibilitas

Kami terus berupaya meningkatkan aksesibilitas **Mass PDF**. Jika Anda menemukan elemen antarmuka yang sulit dibaca oleh TalkBack, target sentuh yang terlalu kecil, atau masalah kontras warna:

- **Laporkan lewat GitHub Issues:** [Buat Laporan di Mass PDF](https://github.com/bimofakot/mass-pdf/issues/new/choose)
- **Kontak Langsung Pengelola:** `bimo@massbim.my.id`
