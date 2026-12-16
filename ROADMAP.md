# Peta Jalan Pengembangan Mass PDF (Roadmap)

Dokumen ini memetakan arah pengembangan **Mass PDF** (`Android 8.0 / API 26` hingga `Android 16 / API 36`) agar setiap rilis terencana, stabil, dan tetap ringan di perangkat RAM terbatas.

> Untuk rincian perubahan teknis tiap versi yang sudah dirilis, lihat [**CHANGELOG.md**](CHANGELOG.md). Untuk aturan penomoran versi dan alur rilis, lihat [**docs/RELEASING.md**](docs/RELEASING.md).

---

## Prinsip Produk & Teknis Inti

- **Distribusi Mandiri via GitHub Releases:** Aplikasi tidak ditargetkan ke Google Play Store sehingga menggunakan izin penyimpanan penuh (`MANAGE_EXTERNAL_STORAGE` di Android 11–16 dan izin penyimpanan standar di Android 8.0–10) untuk memindai seluruh PDF secara otomatis.
- **Tanpa Pemilih File Manual:** Pemindaian folder berjalan otomatis tanpa tombol *"Buka File / Pilih File PDF"*, sementara penerimaan PDF dari WhatsApp, Telegram, dan tautan web tetap aktif lewat `ACTION_VIEW`.
- **Target Perangkat Indonesia & Standar Sistem:** Optimal dari HP RAM 2–3 GB (`320dp–360dp`) hingga tablet/layar lipat (`>= 600dp`), bebas pustaka native `.so` (**16 KB page size ready**), serta mendukung *Edge-to-Edge*, *Display Cutout*, dan *Predictive Back*.
- **Dua Jalur Catatan Perubahan:** [**CHANGELOG.md**](CHANGELOG.md) sebagai arsip rilis repositori dan sumber popup pembaruan aplikasi, serta menu *Pengaturan → Riwayat Perubahan* untuk ringkasan offline berbahasa ramah pengguna.
- **Identitas Visual Konsisten:** Palet editorial kontras **WCAG AAA** untuk Mode Terang, Mode Gelap OLED (`#121212`), dan Mode Sepia Hangat (`#FBF0D9`), dipadukan dengan font lokal **Plus Jakarta Sans** dan **Inter**.

---

## Rencana Pengembangan Mendatang (*Upcoming*)

Mengikuti prinsip *Stabilize & Clean First → Upgrade Separately → Build New Features* (fondasi pembersihan `v1.4.1` telah selesai):

### `v1.4.2` [Patch] — Pembaruan Dependensi Terkendali & Keamanan *Supply-Chain*
*Fokus: Memperbarui pustaka dan SDK secara terisolasi setelah pembersihan kode `v1.4.1` agar potensi regresi mudah dilacak.*

- [ ] **Pembaruan Pustaka Minor/Patch & BOM Bertahap:**
  - [ ] Tinjau PR mingguan dari `.github/dependabot.yml` (prioritas perbaikan bug/keamanan pada `okhttp`, `retrofit`, `room`, `datastore`, `navigationCompose`, dan `pdfbox-android`).
  - [ ] Evaluasi pembaruan `composeBom` (`2024.09.00` ke rilis stabil terbaru) dalam PR terisolasi disertai verifikasi `MassPdfComposeUiTest`.
  - [ ] Jaga pembaruan `agp`, `kotlin`, dan `googleDevtoolsKsp` dalam satu paket kompatibel yang teruji bersama `ktlint` dan `detekt`.
- [ ] **Evaluasi `targetSdk` & Integritas Dependensi:**
  - [ ] Evaluasi kesiapan menaikkan `targetSdk` dari `35` ke `36` setelah perilaku sistem Android 16 terverifikasi penuh.
  - [ ] Evaluasi pengaktifan Gradle *Dependency Verification* (`gradle/verification-metadata.xml`) untuk memvalidasi checksum artefak di CI.

### `v1.5.0` [Minor] — Produktivitas Pembaca & Optimasi Startup
*Fokus: Menghadirkan fitur navigasi dokumen tingkat lanjut di atas fondasi kode bersih dan dependensi terbaru.*

- [ ] **Daftar Isi / *Outline* PDF (*Table of Contents*):** Menampilkan struktur bab atau *heading* PDF di ruang baca untuk lompat cepat pada e-book dan dokumen panjang.
- [ ] **Optimasi Startup (*Baseline Profile*):** Menambahkan `baseline-prof.txt` yang terukur (atau meninjau ulang kebutuhan `profileinstaller`) guna mempercepat peluncuran awal pada perangkat RAM 2–3 GB.
- [ ] **Penyempurnaan Pengorganisasian Dokumen:** Evaluasi fitur yang paling dibutuhkan pengguna (mis. sematkan/favorit dokumen, pratinjau cepat, atau filter lanjutan).

### Eksplorasi Jangka Panjang (*Long-Term*)
- [ ] Peningkatan kenyamanan baca dokumen panjang dan manajemen koleksi lokal tanpa mengorbankan prinsip 100% offline, bebas iklan, dan ukuran APK ringan.

---

## Ringkasan Pencapaian Selesai (`v1.0.0` – `v1.4.1`)

| Versi | Fokus Utama | Ringkasan Pencapaian |
| :--- | :--- | :--- |
| **[x] v1.4.0 – v1.4.1** | **Lokalisasi, Arsitektur Modern, & Perampingan** | Dukungan penuh Bahasa Inggris (`values-en`) + *Per-App Language*, `AppContainer` DI, Navigation Compose *type-safe* + *Predictive Back*, Room schema export & uji migrasi, CI (`ktlint`, `detekt`, `MockWebServer`, Compose UI test), serta pembersihan dependensi dan *dead resources*. |
| **[x] v1.3.0 – v1.3.2** | **Cari Teks PDF, Password, Cetak, & Stabilitas** | Pencarian teks dalam isi PDF lintas Android 8–16 (hybrid native + `PdfBox-Android` bebas `.so`), dekripsi PDF berpassword, Cetak PDF (`PrintManager`), panduan merek HP Indonesia, isolasi state ruang baca, dan perbaikan *Scoped Storage*. |
| **[x] v1.2.0 – v1.2.1** | **Rombakan Ruang Baca & Akurasi Zoom** | Header atas informatif, bilah jempol bawah, Mode Sepia Hangat, *Auto-Crop Margin*, kecerahan khusus baca, aman *display cutout*, catatan Bookmark, dan zoom presisi berbasis titik fokus (`ReaderZoomMath`). |
| **[x] v1.1.0 – v1.1.1** | **Navigasi 3 Tab, Pustaka Adaptif, & Kecepatan** | Navigasi 3 tab / `NavigationRail` (`>= 600dp`), tab Cari auto-keyboard, karusel *Terakhir Dibaca* + `RecentScreen`, Daftar ↔ Grid, menu aksi & hapus permanen aman, *Changelog* dalam APK, dan optimasi pemindai. |
| **[x] v1.0.0 – v1.0.4** | **Fondasi Offline, Pemindai Penuh, & Auto-Update** | Pembaca `PdfRenderer` native, pemindaian internal & SD Card, isolasi `saved_pdfs` vs cache sementara, *Low-RAM Guard*, serta pembaruan mandiri GitHub Releases via `PackageInstaller.Session` + verifikasi `SHA-256`. |

*Detail lengkap perbaikan dan penambahan per versi tersedia di [**CHANGELOG.md**](CHANGELOG.md).*

---

## Usulan Fitur & Kontribusi

Punya saran fitur yang sesuai dengan visi **Mass PDF**? Ajukan melalui [GitHub Issues (Ide Fitur)](https://github.com/bimofakot/mass-pdf/issues/new/choose) atau baca [**CONTRIBUTING.md**](CONTRIBUTING.md) sebelum mengirim Pull Request.
