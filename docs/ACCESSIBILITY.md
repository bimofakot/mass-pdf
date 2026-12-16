# Pernyataan Aksesibilitas Mass PDF

**Mass PDF** (`com.massbim.masspdf`) dirancang agar nyaman diakses dan dioperasikan oleh semua pengguna Android, termasuk pengguna dengan kebutuhan penglihatan rendah, sensitivitas cahaya, maupun penggunaan perangkat satu tangan.

---

## Komitmen & Fitur Aksesibilitas

### 1. Kontras Warna Material 3 & Keterbacaan Dokumen
- **Palet Warna Kontras Tinggi (WCAG AAA):** Mengadopsi sistem warna **Material Design 3** dengan kombinasi biru kobalt tajam (`#0061A4`) pada latar netral terang (`#F8FAFC` / `#FFFFFF`), serta mode gelap OLED (`#0B0F19` / `#121212`) dengan aksen `#9ECAFF` dan lencana status berkontras jelas.
- **Pelindung Teks pada PDF Transparan:** Sebelum halaman dirender oleh `PdfRenderer`, kanvas `ARGB_8888` selalu diisi warna putih solid (`Color.WHITE`) agar teks hitam pada dokumen PDF berlatar transparan tidak hilang atau sulit dibaca.
- **Mode Baca Malam (`#121212`) & Mode Sepia Hangat (`#FBF0D9`):** Menggunakan filter `ColorMatrix` khusus untuk Mode Malam (latar `#121212`, teks `#E4E4E4`) serta Mode Sepia Hangat (latar krem `#FBF0D9`, teks cokelat espresso `#451A03`) guna mengurangi kelelahan mata saat membaca lama.

### 2. Tipografi Bersih & Skala Font Sistem
- Menggunakan pasangan font lokal **Plus Jakarta Sans** dan **Inter** yang bersih, tajam, serta mendukung ukuran font berbasis `sp` dan tata letak metadata responsif (`FlowRow`) sehingga tetap rapi saat pembesaran teks sistem Android diaktifkan.

### 3. Navigasi Ergonomis Satu Ibu Jari (*Thumb-Friendly*) & Adaptif
- **Navigasi 3 Tab Adaptif:** Menu utama di ponsel menggunakan bilah bawah 3 tab lapang (*Pustaka, Cari, Bookmark*) yang otomatis beralih menjadi **`NavigationRail`** di layar tablet atau perangkat lipat (`>= 600dp`). Akses **Pengaturan** berada di header atas lengkap dengan dukungan tombol kembali (`BackHandler`) dan pemindaian PDF otomatis tanpa tombol manual tambahan.
- **Bilah Kontrol Jempol di Ruang Baca:** Kontrol penting (slider halaman, tombol zoom `-` / `100%` / `+`, pengalih mode gulir Vertikal/Horizontal, serta pemilih cepat tema Terang/Sepia/Malam) berada di area jempol bawah layar baca dan dapat ditampilkan atau disembunyikan dengan satu ketukan.
- **Ukuran Target Sentuh, Pembaca Layar, & Aman Poni Kamera:** Seluruh tombol interaktif menerapkan ukuran minimal `48.dp` (`minimumInteractiveComponentSize`) serta menyertakan deskripsi konten (`contentDescription`) untuk dukungan **TalkBack**, dilengkapi penanganan *edge-to-edge* dan `displayCutoutPadding()` agar kontrol tidak tertutup *notch* maupun bilah navigasi sistem.

### 4. Dukungan Tema Terang, Gelap, & Ikuti Sistem
- Pengguna dapat memilih tema **Ikuti Sistem**, **Terang**, atau **Gelap** secara langsung melalui halaman **Pengaturan** (ikon gerigi di pojok kanan atas).

---

## Masukan & Pelaporan Kendala Aksesibilitas

Kami terus berupaya meningkatkan aksesibilitas **Mass PDF**. Jika Anda menemukan elemen antarmuka yang sulit dibaca oleh TalkBack, target sentuh yang terlalu kecil, atau masalah kontras warna:

- **Laporkan lewat GitHub Issues:** [Buat Laporan di Mass PDF](https://github.com/bimofakot/mass-pdf/issues/new/choose)
- **Kontak Langsung Pengelola:** `bimo@massbim.my.id`
