# Kebijakan Keamanan Mass PDF

Keamanan dan privasi pengguna adalah prioritas utama **Mass PDF** (`com.massbim.masspdf`). Aplikasi ini berjalan sepenuhnya secara offline untuk membaca dokumen Anda tanpa pelacak maupun iklan.

---

## Versi yang Didukung

Pembaruan dan perbaikan keamanan hanya diberikan untuk rilis stabil terbaru di halaman [GitHub Releases](https://github.com/bimofakot/mass-pdf/releases). Pengguna yang masih memakai versi lama sangat disarankan untuk memperbarui ke rilis terbaru.

| Versi | Status Dukungan |
| :--- | :---: |
| **1.x (Rilis Terbaru)** | ✅ Didukung |
| **< 1.0.0** | ❌ Tidak didukung |

---

## Ruang Lingkup Keamanan

Kami sangat menghargai laporan kerentanan yang berkaitan dengan komponen berikut:

1. **Penanganan Berkas & URI Eksternal (`ACTION_VIEW`):**
   - Potensi *path traversal* atau penulisan berkas di luar direktori sementara `imported_pdfs` saat menerima dokumen dari aplikasi eksternal (seperti WhatsApp) atau tautan `http`/`https`.
   - Bypass validasi berkas (`%PDF-` dan batas ukuran) atau celah pada `FileProvider`.
2. **Mekanisme Pembaruan Mandiri (Auto-Update):**
   - Celah pada validasi nama paket (`PackageManager.getPackageArchiveInfo`), pengecekan integritas `SHA-256`, atau pengalihan sumber unduhan APK.
3. **Penyimpanan Lokal & Kebocoran Data:**
   - Paparan metadata dokumen sensitif dari database lokal Room atau DataStore ke aplikasi pihak ketiga tanpa izin.

*(Catatan: Crash pada satu berkas PDF tertentu yang tidak berdampak pada eksploitasi keamanan dapat langsung dilaporkan sebagai laporan bug biasa di GitHub Issues.)*

---

## Cara Melaporkan Celah Keamanan

> [!CAUTION]
> **Jangan pernah melaporkan celah atau kerentanan keamanan secara terbuka melalui GitHub Issues atau kolom komentar publik.**

Jika Anda menemukan potensi kerentanan keamanan, harap laporkan secara **privat** melalui:

- **Email:** `bimo@massbim.my.id`
- **Subjek Email:** `[SECURITY] Mass PDF - <Ringkasan Singkat>`

Sertakan informasi berikut agar tim dapat menindaklanjuti dengan cepat:
- Deskripsi jelas mengenai celah keamanan dan dampaknya.
- Langkah-langkah reproduksi (*proof of concept* atau berkas uji non-sensitif bila ada).
- Nomor versi Mass PDF serta versi Android yang digunakan.

---

## Komitmen Waktu Respons & Pengungkapan

- **Respons Awal:** Kami berkomitmen memberikan konfirmasi penerimaan laporan dalam **2–3 hari kerja**.
- **Investigasi & Perbaikan:** Setelah laporan terverifikasi, kami akan berkoordinasi secara privat hingga perbaikan dirilis di [GitHub Releases](https://github.com/bimofakot/mass-pdf/releases) sebelum informasi kerentanan dipublikasikan (*coordinated disclosure*).
