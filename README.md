<div align="center">

  <img src=".github/assets/banner.svg" width="100%" alt="Mass PDF - Pembaca PDF Android Native" />

  <p>
    <img src="https://readme-typing-svg.demolab.com?font=Plus+Jakarta+Sans&weight=700&size=18&duration=2800&pause=1100&color=38BDF8&center=true&vCenter=true&width=760&height=34&lines=%E2%9A%A1+Buka+PDF+WhatsApp+dalam+1+ketukan+%E2%80%A2+Tanpa+iklan;%F0%9F%8C%99+Mode+Baca+Malam+%23121212+%E2%80%A2+Nyaman+di+mata;%F0%9F%94%92+100%25+Offline+%26+Open+Source+%E2%80%A2+Bebas+Pustaka+.so+(16+KB+Ready)" alt="Mass PDF Highlights" />
  </p>

  <p>
    <strong>Pembaca PDF Android native yang ringan, cepat, bebas iklan, bebas pustaka C/C++ (<code>.so</code>), dan 100% offline — nyaman untuk dokumen WhatsApp, materi kuliah, dan berkas kerja.</strong>
  </p>

  <p>
    <a href="https://github.com/bimofakot/mass-pdf/releases/latest/download/Mass-PDF-Terbaru.apk"><img src="https://img.shields.io/badge/Unduh_APK_Terbaru-Mass_PDF-2563EB?style=for-the-badge&logo=android&logoColor=white" alt="Unduh APK Terbaru" /></a>
    <a href="https://github.com/bimofakot/mass-pdf/issues/new/choose"><img src="https://img.shields.io/badge/Lapor_Bug_%2F_Fitur-Issues-334155?style=for-the-badge&logo=githubsponsors&logoColor=white" alt="Lapor Bug atau Ide Fitur" /></a>
    <a href="https://massbim.my.id"><img src="https://img.shields.io/badge/Massbim_Dev-Website-0284C7?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Website Massbim Dev" /></a>
  </p>

  <p>
    <a href="https://github.com/bimofakot/mass-pdf/releases/latest"><img src="https://img.shields.io/github/v/release/bimofakot/mass-pdf?label=Rilis&color=0F172A&style=for-the-badge" alt="Rilis Terbaru" /></a>
    <a href="https://github.com/bimofakot/mass-pdf/releases"><img src="https://img.shields.io/github/downloads/bimofakot/mass-pdf/total?label=Unduhan&color=1D4ED8&style=for-the-badge" alt="Total Unduhan" /></a>
    <a href="https://github.com/bimofakot/mass-pdf/stargazers"><img src="https://img.shields.io/github/stars/bimofakot/mass-pdf?label=Stars&color=F59E0B&style=for-the-badge" alt="GitHub Stars" /></a>
    <a href="https://github.com/bimofakot/mass-pdf/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/bimofakot/mass-pdf/ci.yml?branch=main&label=CI&style=for-the-badge" alt="Status CI" /></a>
    <a href="https://github.com/bimofakot/mass-pdf/actions/workflows/release.yml"><img src="https://img.shields.io/github/actions/workflow/status/bimofakot/mass-pdf/release.yml?branch=main&label=Release&style=for-the-badge" alt="Status Rilis" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/Lisensi-GPLv3-15803D?style=for-the-badge" alt="Lisensi GNU GPLv3" /></a>
  </p>

  <p>
    <a href="#-demo--pratinjau-antarmuka">🎬 Demo</a> •
    <a href="#-fitur-lengkap-mass-pdf">✨ Fitur</a> •
    <a href="#-cara-pemasangan-di-android">📥 Pasang APK</a> •
    <a href="#-arsitektur--teknologi">🏛️ Arsitektur</a> •
    <a href="#-pertanyaan-umum-faq">❓ FAQ</a> •
    <a href="#-dokumentasi-kontribusi--keamanan">🤝 Dokumentasi</a>
  </p>

</div>

> [!TIP]
> **Siap Pakai Tanpa Ribet:** Pasang **`Mass-PDF-Terbaru.apk`** di perangkat Android Anda (minimal Android 8.0 Oreo / API 26) untuk pengalaman membaca PDF yang cepat, bersih, dan ramah satu ibu jari.

---

## 🎬 Demo & Pratinjau Antarmuka

<div align="center">
  <img src=".github/assets/demo.gif" width="100%" alt="Demo Alur Penggunaan Mass PDF" />
  <p><em>Alur penggunaan: Beranda &amp; WhatsApp PDF → Layar Baca Toolbar Ibu Jari → Mode Baca Malam (#121212) → Cek Update GitHub.</em></p>
  <br />
  <img src=".github/assets/showcase.svg" width="100%" alt="Pratinjau 4 Layar Antarmuka Mass PDF" />
  <p><em>Tampilan 4 layar utama: Pustaka PDF, Layar Baca Penuh, Mode Baca Malam (#121212), dan Pengaturan Update.</em></p>
</div>

---

## ✨ Fitur Lengkap Mass PDF

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>📄 Mesin Render Native &amp; Cari Teks PDF</h3>
      <p>Menggunakan <code>PdfRenderer</code> native Android ber-<code>Mutex</code> dengan <em>Low-RAM Guard</em> (hemat memori hingga RAM 2–3 GB), ditambah <strong>Cari Teks di Dalam PDF</strong> yang bekerja lintas Android 8.0–16 tanpa pustaka C/C++ <code>.so</code>.</p>
    </td>
    <td width="50%" valign="top">
      <h3>📲 Pemindai Penuh &amp; Buka PDF Terkunci</h3>
      <p>Otomatis memindai seluruh folder <em>WhatsApp</em>, <em>Telegram</em>, <em>Unduhan</em>, <em>Dokumen</em>, hingga kartu SD dengan pratinjau sampul, menerima tautan/file dari luar, serta mendukung dokumen <strong>PDF berpassword</strong>.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>👍 Navigasi 3 Tab &amp; Tampilan Adaptif</h3>
      <p>Tiga tab utama lapang di ponsel (<em>Pustaka, Cari, Bookmark</em>) yang otomatis menjadi <code>NavigationRail</code> di tablet/layar lipat, tampilan <em>Daftar ↔ Grid Sampul</em>, karusel <em>Terakhir Dibaca</em>, dan aksi berkas lengkap.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🌙 Ruang Baca Nyaman &amp; Cetak PDF</h3>
      <p>Pilihan tema baca <strong>Terang • Sepia Hangat • Mode Malam (<code>#121212</code>)</strong>, tombol zoom <code>- / 100% / +</code>, gulir vertikal/geser halaman, <em>Auto-Crop Margin</em>, kecerahan baca, catatan Bookmark, dan <strong>Cetak PDF</strong> via <code>PrintManager</code>.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>⭐ Default PDF &amp; Panduan Merek HP</h3>
      <p>Deteksi otomatis pembuka PDF utama disertai halaman <strong>Panduan Merek HP Indonesia</strong> khusus untuk Samsung (<em>Auto Blocker</em>), Xiaomi/POCO (<em>HyperOS/MIUI</em>), OPPO/realme, dan Vivo/iQOO.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🔄 Pembaruan Mandiri dari GitHub</h3>
      <p>Pengecekan rilis otomatis dari <strong>GitHub Releases</strong> (hemat kuota dengan header <code>ETag</code>), validasi integritas checksum <code>SHA-256</code>, pemasangan native, dan penampil <em>Riwayat Perubahan</em> offline.</p>
    </td>
  </tr>
</table>

---

## 📊 Mass PDF vs Pembaca PDF Umum

| Aspek | Mass PDF | Aplikasi PDF Umum |
| :--- | :---: | :---: |
| **Ukuran &amp; Arsitektur** | **Ringan, 100% Bebas `.so` (16 KB Ready)** | 50 MB – 120+ MB |
| **Iklan &amp; Pop-up** | **0% (Bebas Iklan)** | Sering muncul iklan layar penuh |
| **Privasi &amp; Koneksi** | **100% Offline Tanpa Pelacak** | Mengirim analitik &amp; telemetri |
| **Buka &amp; Cari PDF** | **Instan + Cari Teks Lintas Android 8–16** | Lambat memuat daftar berkas |
| **Pembaruan Aplikasi** | **Mandiri via GitHub Releases** | Bergantung pada toko aplikasi |

---

## 📥 Cara Pemasangan di Android

1. Ketuk tombol **⬇️ UNDUH APK TERBARU** di bagian atas halaman ini (atau pilih versi tertentu melalui lencana **Rilis** / **Unduhan** di atas).
2. *(Opsional)* Anda dapat memverifikasi keutuhan berkas unduhan memakai checksum **`Mass-PDF-Terbaru.apk.sha256`** yang tersedia di setiap rilis (fitur update di dalam aplikasi otomatis melakukan verifikasi SHA-256 ini).
3. Buka berkas APK yang telah diunduh di ponsel Android Anda (**Android 8.0 Oreo / API 26** ke atas).
4. Apabila muncul konfirmasi *Install unknown apps*, aktifkan izin untuk peramban atau pengelola berkas Anda, lalu ketuk **Pasang**.

> [!NOTE]
> **Pengguna Samsung Galaxy:** Jika muncul peringatan dari fitur *Pemblokir Otomatis (Auto Blocker)* saat memasang APK dari luar Play Store, nonaktifkan sementara melalui **Pengaturan → Keamanan dan privasi → Pemblokir Otomatis**, lalu aktifkan kembali setelah pembaruan selesai.

---

## 🏛️ Arsitektur & Teknologi

<div align="center">
  <p>
    <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-100%25-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" /></a>
    <a href="https://developer.android.com/compose"><img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" /></a>
    <a href="https://developer.android.com/"><img src="https://img.shields.io/badge/Android-API_26%E2%80%9335-3DDC84?style=for-the-badge&logo=android&logoColor=black" alt="Android API 26 to 35" /></a>
    <a href="https://developer.android.com/jetpack"><img src="https://img.shields.io/badge/Room_%26_DataStore-Lokal-0F172A?style=for-the-badge&logo=sqlite&logoColor=white" alt="Room & DataStore" /></a>
    <a href="https://square.github.io/retrofit/"><img src="https://img.shields.io/badge/Retrofit_%26_Moshi-Update_API-1E293B?style=for-the-badge" alt="Retrofit & Moshi" /></a>
    <a href="https://github.com/features/actions"><img src="https://img.shields.io/badge/GitHub_Actions-CI%2FCD-2088FF?style=for-the-badge&logo=githubactions&logoColor=white" alt="GitHub Actions" /></a>
  </p>
  <img src=".github/assets/architecture.svg" width="100%" alt="Diagram Alur Data dan Arsitektur Mass PDF" />
</div>

* **Package ID & DI:** `com.massbim.masspdf` (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`, kompatibel Android 8.0–16) dengan `AppContainer` DI & `DispatcherProvider`
* **Bahasa, UI & Navigasi:** 100% Kotlin, Jetpack Compose Material 3, dwibahasa **Indonesia & Inggris** (*Per-App Language*), Single-Activity, **Navigation Compose** *type-safe*, *Edge-to-Edge*, *Display Cutout*, & *Predictive Back*
* **Mesin PDF & Pencarian:** Hybrid native `PdfRenderer` / `PdfRendererPreV` + pure-JVM `PdfBox-Android` (ekstraksi teks & dekripsi password lintas API 26–36) + `PrintManager`
* **Penyimpanan & Jaringan:** Room Database dengan ekspor skema & migrasi teruji (`cached_pdfs`, `reading_history`, `bookmarks`), Preferences DataStore, Retrofit, OkHttp, & Moshi Codegen
* **Kualitas & Otomatisasi CI/CD:** GitHub Actions CI (`ktlintCheck`, `detekt`, `lintDebug`, unit/migrasi/`MockWebServer`/Compose UI test) + rilis otomatis R8/ProGuard & checksum `SHA-256`

<details>
<summary><strong>🗂️ Peta Struktur Paket Kode Sumber</strong></summary>
<br />
<pre><code>app/src/main/java/com/massbim/masspdf/
├── MassPdfApplication.kt  # Inisialisasi AppContainer &amp; PDFBox
├── MainActivity.kt        # Entry point Single-Activity &amp; penanganan ACTION_VIEW
├── di/                    # AppContainer, ViewModelFactories, DispatcherProvider
├── pdf/                   # PdfRenderEngine, PdfTextSearchEngine, PdfBoxSupport, PdfPrintHelper, PdfValidator, ThumbnailCacheManager
├── data/
│   ├── files/             # Pemindai internal/SD Card, importer saved_pdfs, renamer/deleter, FileProvider, DefaultPdfHelper
│   ├── local/             # Room Database (v2 + MIGRATION_1_2 + exported schema), Entity &amp; DAO
│   └── prefs/             # DataStore Preferences (tema, preferensi baca, ETag, status pembaruan)
├── ui/                    # Navigation Compose (MassPdfRoute), layar Compose, ViewModel, &amp; komponen M3
└── update/                # GitHubUpdateApi (@Keep), AppUpdateManager, ReleaseNotesParser, ApkIntegrityVerifier, UpdateInstallReceiver</code></pre>
</details>

<details>
<summary><strong>🛠️ Kompilasi Manual &amp; Alur Rilis Otomatis</strong></summary>
<br />
<p><strong>Prasyarat:</strong> JDK 21 dan Android SDK 35 (<code>minSdk = 26</code>, <code>targetSdk = 35</code>, <code>compileSdk = 35</code>).</p>
<pre><code>git clone https://github.com/bimofakot/mass-pdf.git
cd mass-pdf
./gradlew ktlintCheck detekt lintDebug :app:testDebugUnitTest
./gradlew assembleDebug</code></pre>
<p>Perintah <code>./gradlew assembleDebug</code> langsung berjalan tanpa memerlukan keystore rilis. Untuk membangun rilis bertanda tangan secara lokal (<code>./gradlew assembleRelease</code>), atur 4 <em>environment variable</em>: <code>KEYSTORE_FILE</code>, <code>SIGNING_STORE_PASSWORD</code>, <code>SIGNING_KEY_ALIAS</code>, dan <code>SIGNING_KEY_PASSWORD</code>.</p>
<p>Ingin ikut berkontribusi? Baca panduan lengkap di <code>CONTRIBUTING.md</code> pada bagian dokumentasi di bawah sebelum membuka Pull Request.</p>
<p><em>Otomatisasi Rilis:</em> Setiap kali versi di <code>version.properties</code> dinaikkan dan di-push ke branch <code>main</code>, GitHub Actions otomatis menghitung <code>versionName</code> &amp; <code>versionCode</code>, membuat tag <code>v&lt;versionName&gt;</code>, membangun APK rilis bertanda tangan, dan menerbitkan <code>Mass-PDF-Terbaru.apk</code> beserta <code>Mass-PDF-Terbaru.apk.sha256</code> ke GitHub Releases.</p>
</details>

---

## ❓ Pertanyaan Umum (FAQ)

<details>
<summary><strong>Apakah Mass PDF benar-benar offline dan aman untuk dokumen pribadi?</strong></summary>
<br />
Ya. Seluruh proses pemindaian, pembacaan, pencarian teks dalam PDF, dekripsi kata sandi, dan penyimpanan riwayat maupun bookmark berjalan 100% secara lokal di perangkat menggunakan Room Database dan DataStore. Koneksi internet hanya digunakan saat Anda membuka tautan PDF web atau memeriksa pembaruan aplikasi ke GitHub Releases.
</details>

<details>
<summary><strong>Bagaimana cara membuka berkas PDF dari WhatsApp menggunakan Mass PDF?</strong></summary>
<br />
Ketuk berkas PDF di WhatsApp lalu pilih <strong>Mass PDF</strong> (atau cari langsung file WhatsApp di tab <strong>Pustaka</strong> maupun filter cepat di tab <strong>Cari</strong>). Agar tidak perlu memilih setiap kali membuka dokumen, buka <strong>Pustaka</strong> atau ikon <strong>Pengaturan (⚙️)</strong> lalu ketuk <strong>Jadikan Pembuka PDF Utama</strong>.
</details>

<details>
<summary><strong>Bagaimana cara kerja fitur Cek Pembaruan otomatis di aplikasi?</strong></summary>
<br />
Saat aplikasi dibuka, Mass PDF memeriksa rilis terbaru di GitHub secara senyap maksimal setiap 12 jam sekali (hemat kuota memakai header <code>ETag</code>), atau Anda bisa menekan tombol <strong>Cek Pembaruan</strong> di menu <strong>Pengaturan</strong> kapan saja. Sebelum memasang pembaruan, aplikasi memvalidasi kecocokan nama paket <code>com.massbim.masspdf</code> serta checksum <code>SHA-256</code> secara otomatis.
</details>

<details>
<summary><strong>Apakah salinan PDF dari WhatsApp menumpuk atau terhapus saat Bersihkan Cache?</strong></summary>
<br />
Tidak. PDF yang dibuka dari aplikasi luar atau tautan web disimpan aman secara terpisah di folder dokumen permanen (<code>saved_pdfs</code>) sehingga tidak pernah ikut terhapus saat Anda menekan <strong>Pengaturan → Bersihkan Cache</strong>. Fitur Bersihkan Cache hanya menghapus pratinjau sampul, salinan sementara berbagi, dan sisa unduhan pembaruan.
</details>

---

## 🤝 Dokumentasi, Kontribusi & Keamanan

- **Peta Jalan Pengembangan:** Lihat [**ROADMAP.md**](ROADMAP.md) untuk riwayat penyelesaian bertahap (`v1.0.0` hingga `v1.4.1`).
- **Catatan Perubahan:** Daftar rilis resmi dan perbaikan tiap versi tersedia di [**CHANGELOG.md**](CHANGELOG.md).
- **Panduan Kontribusi:** Baca [**CONTRIBUTING.md**](CONTRIBUTING.md) untuk tata cara fork, branch, uji build, dan pengajuan Pull Request.
- **Kode Etik Komunitas:** Seluruh interaksi di repositori ini mengikuti [**CODE_OF_CONDUCT.md**](CODE_OF_CONDUCT.md) (*Contributor Covenant v2.1*).
- **Aksesibilitas:** Detail dukungan kontras Material 3, mode malam `#121212`, ergonomi satu ibu jari, dan TalkBack tersedia di [**ACCESSIBILITY.md**](ACCESSIBILITY.md).
- **Kebijakan Keamanan:** Menemukan celah keamanan? **Jangan** laporkan di GitHub Issues publik—lihat [**SECURITY.md**](SECURITY.md) dan kirimkan secara privat ke **`bimo@massbim.my.id`** (respons awal 2–3 hari kerja).

<div align="center">
  <br />
  <p>Dirilis di bawah lisensi <strong>GNU General Public License v3.0 (GPLv3)</strong> • Dikembangkan oleh <strong>Massbim Dev</strong></p>
  <img src=".github/assets/footer-wave.svg" width="100%" alt="Mass PDF Footer" />
</div>
