<div align="center">

  <a href="https://github.com/bimofakot/mass-pdf/releases/latest">
    <img src=".github/assets/banner.svg" width="100%" alt="Mass PDF - Pembaca PDF Android Native" />
  </a>

  <br /><br />

  <p>
    <a href="https://github.com/bimofakot/mass-pdf/releases/latest/download/Mass-PDF-Terbaru.apk">
      <strong>⬇️ UNDUH APK RILIS TERBARU (Mass-PDF-Terbaru.apk)</strong>
    </a>
    &nbsp;&nbsp;•&nbsp;&nbsp;
    <a href="https://github.com/bimofakot/mass-pdf/releases">📦 Semua Rilis</a>
    &nbsp;&nbsp;•&nbsp;&nbsp;
    <a href="https://github.com/bimofakot/mass-pdf/issues/new/choose">🐛 Lapor Bug / Ide Fitur</a>
    &nbsp;&nbsp;•&nbsp;&nbsp;
    <a href="https://massbim.my.id">🌐 Massbim Dev</a>
  </p>

</div>

> [!TIP]
> **Siap Pakai & Bebas Ribet:** Pasang berkas **`Mass-PDF-Terbaru.apk`** di ponsel Android Anda (minimal Android 8.0 Oreo) untuk membuka dokumen WhatsApp, materi kuliah, dan berkas kerja tanpa iklan maupun koneksi internet.

---

## 📱 Pratinjau Antarmuka

<div align="center">
  <img src=".github/assets/showcase.svg" width="100%" alt="Pratinjau 4 Layar Antarmuka Mass PDF" />
  <p><em>Dari kiri ke kanan: Beranda Daftar PDF, Layar Baca Penuh, Mode Baca Malam (#121212), dan Pengaturan Update.</em></p>
</div>

---

## ✨ Fitur Lengkap Mass PDF

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>📄 Mesin Render Native & Anti-Lag</h3>
      <p>Menggunakan <code>PdfRenderer</code> bawaan Android dengan sinkronisasi Kotlin Coroutine <code>Mutex</code> dan memori <code>LruCache</code> (batas 2048px) sehingga membuka dokumen tebal tetap cepat, stabil, dan bebas <em>crash</em>.</p>
    </td>
    <td width="50%" valign="top">
      <h3>📲 Integrasi WhatsApp & Pemindai Otomatis</h3>
      <p>Otomatis memindai berkas PDF di folder <em>Unduhan</em> dan <em>Dokumen</em> lengkap dengan pratinjau halaman pertama (<code>120x160px</code>), serta membuka berkas langsung dari WhatsApp maupun peramban lewat <code>ACTION_VIEW</code>.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>👍 Navigasi Ergonomis Satu Ibu Jari</h3>
      <p>Empat tab utama di bagian bawah (<em>Semua, Terakhir, Bookmark, Pengaturan</em>) serta bilah alat mengambang di layar baca yang tersembunyi/muncul saat layar diketuk agar mudah dijangkau satu ibu jari.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🌙 Mode Baca Malam & Kontrol Penuh</h3>
      <p>Latar gelap pekat <code>#121212</code> dengan pengisian kanvas putih solid agar teks hitam pada PDF transparan tetap terbaca jelas. Dilengkapi <em>pinch-to-zoom</em>, lompat halaman, kunci layar menyala, kunci rotasi, dan bagikan berkas asli.</p>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>⭐ Jadikan Pembuka PDF Utama</h3>
      <p>Deteksi otomatis status aplikasi default untuk berkas PDF, lengkap dengan panduan langkah demi langkah dalam bahasa Indonesia yang ramah pemula jika pembuka PDF masih terkunci ke aplikasi lain.</p>
    </td>
    <td width="50%" valign="top">
      <h3>🔄 Pembaruan Mandiri dari GitHub</h3>
      <p>Pengecekan rilis otomatis dari <strong>GitHub Releases</strong> (hemat kuota dengan header <code>ETag</code>), validasi integritas checksum <code>SHA-256</code>, dan pemasangan pembaruan langsung dari menu <em>Pengaturan</em>.</p>
    </td>
  </tr>
</table>

---

## 📊 Mass PDF vs Pembaca PDF Umum

| Aspek | Mass PDF | Aplikasi PDF Umum |
| :--- | :---: | :---: |
| **Ukuran Aplikasi** | **Sangat Ringan (Tanpa NDK)** | 50 MB – 120+ MB |
| **Iklan & Pop-up** | **0% (Bebas Iklan)** | Sering muncul iklan layar penuh |
| **Privasi & Koneksi** | **100% Offline Tanpa Pelacak** | Mengirim analitik & telemetri |
| **Buka PDF WhatsApp** | **Instan + Pratinjau Halaman 1** | Lambat memuat daftar berkas |
| **Pembaruan Aplikasi** | **Mandiri via GitHub Releases** | Bergantung pada toko aplikasi |

---

## 📥 Cara Pemasangan di Android

1. Ketuk tautan **⬇️ UNDUH APK RILIS TERBARU (Mass-PDF-Terbaru.apk)** di atas atau buka halaman [Releases](https://github.com/bimofakot/mass-pdf/releases).
2. *(Opsional)* Anda dapat memverifikasi keutuhan berkas unduhan memakai checksum **`Mass-PDF-Terbaru.apk.sha256`** yang tersedia di setiap rilis (fitur update di dalam aplikasi otomatis melakukan verifikasi SHA-256 ini).
3. Buka berkas APK yang telah diunduh di ponsel Android Anda (**Android 8.0 Oreo / API 26** ke atas).
4. Apabila muncul konfirmasi *Install unknown apps*, aktifkan izin untuk peramban atau pengelola berkas Anda, lalu ketuk **Pasang**.

> [!NOTE]
> **Pengguna Samsung Galaxy:** Jika muncul peringatan dari fitur *Pemblokir Otomatis (Auto Blocker)* saat memasang APK dari luar Play Store, nonaktifkan sementara melalui **Pengaturan → Keamanan dan privasi → Pemblokir Otomatis**.

---

## 🏛️ Arsitektur & Teknologi

* **Package ID:** `com.massbim.masspdf` (`minSdk = 26`, `targetSdk = 35`)
* **Bahasa & UI:** 100% Kotlin, Jetpack Compose Material 3, Single-Activity, Edge-to-Edge
* **Mesin PDF:** Native `android.graphics.pdf.PdfRenderer` + Coroutine `Mutex` + `LruCache`
* **Penyimpanan & Jaringan:** Room Database, Preferences DataStore, Retrofit + Moshi
* **Otomatisasi Build:** GitHub Actions (JDK 17, optimasi R8/ProGuard, penandatanganan rilis, & verifikasi `SHA-256`)

<details>
<summary><strong>🛠️ Kompilasi Manual &amp; Alur Rilis Otomatis</strong></summary>
<br />
<p><strong>Prasyarat:</strong> JDK 17 dan Android SDK 35 (<code>minSdk = 26</code>, <code>targetSdk = 35</code>).</p>
<pre><code>git clone https://github.com/bimofakot/mass-pdf.git
cd mass-pdf
./gradlew assembleDebug</code></pre>
<p><em>Otomatisasi Rilis:</em> Setiap kali <code>versionName</code> di <code>app/build.gradle.kts</code> dinaikkan dan di-push ke branch <code>main</code>, GitHub Actions otomatis membuat tag <code>v&lt;versionName&gt;</code>, membangun APK rilis bertanda tangan, dan menerbitkan <code>Mass-PDF-Terbaru.apk</code> beserta <code>Mass-PDF-Terbaru.apk.sha256</code> ke GitHub Releases.</p>
</details>

---

## ❓ Pertanyaan Umum (FAQ)

<details>
<summary><strong>Apakah Mass PDF benar-benar offline dan aman untuk dokumen pribadi?</strong></summary>
<br />
Ya. Seluruh proses pemindaian, pembacaan, dan penyimpanan riwayat maupun bookmark berjalan 100% secara lokal di perangkat menggunakan Room Database dan DataStore. Koneksi internet hanya digunakan saat Anda membuka tautan PDF web atau memeriksa pembaruan aplikasi ke GitHub Releases.
</details>

<details>
<summary><strong>Bagaimana cara membuka berkas PDF dari WhatsApp menggunakan Mass PDF?</strong></summary>
<br />
Ketuk berkas PDF di WhatsApp lalu pilih <strong>Mass PDF</strong>. Agar tidak perlu memilih setiap kali membuka dokumen, buka tab <strong>Semua</strong> atau <strong>Pengaturan</strong> di Mass PDF lalu ketuk <strong>Jadikan Pembuka PDF Utama</strong>.
</details>

<details>
<summary><strong>Bagaimana cara kerja fitur Cek Pembaruan otomatis di aplikasi?</strong></summary>
<br />
Saat aplikasi dibuka, Mass PDF memeriksa rilis terbaru di GitHub secara senyap maksimal setiap 12 jam sekali (hemat kuota memakai header <code>ETag</code>), atau Anda bisa menekan tombol <strong>Cek Pembaruan</strong> di tab <strong>Pengaturan</strong> kapan saja. Sebelum memasang pembaruan, aplikasi memvalidasi kecocokan nama paket <code>com.massbim.masspdf</code> serta checksum <code>SHA-256</code> secara otomatis.
</details>

---

## 🔒 Kebijakan Keamanan

Menemukan potensi celah keamanan pada aplikasi? **Jangan** melaporkannya secara terbuka di GitHub Issues. Silakan baca panduan lengkap pada [**SECURITY.md**](SECURITY.md) dan kirimkan laporan secara privat ke **`bimo@massbim.my.id`** (respons awal 2–3 hari kerja).

<div align="center">
  <br />
  <p>Dirilis di bawah lisensi <a href="LICENSE"><strong>GNU General Public License v3.0 (GPLv3)</strong></a> • Dikembangkan oleh <a href="https://massbim.my.id"><strong>Massbim Dev</strong></a></p>
</div>
