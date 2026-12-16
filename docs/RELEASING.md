# Standar Penomoran Versi & Alur Rilis Mass PDF

Agar nomor versi di Android, GitHub Releases, pengecekan pembaruan dalam aplikasi, dan [`CHANGELOG.md`](../CHANGELOG.md) selalu sinkron tanpa salah ketik manual, **Mass PDF** menggunakan berkas tunggal **`version.properties`** di root repositori sebagai *Single Source of Truth*.

---

## 1. Aturan `versionName` vs `versionCode`

| Komponen | Format & Sumber | Contoh | Aturan Penting |
| :--- | :--- | :--- | :--- |
| **`versionName`** | `MAJOR.MINOR.PATCH` *(SemVer murni, tanpa nol di depan)* | `1.4.0`, `1.4.1`, `1.10.0` | Dipakai untuk tampilan pengguna, `CHANGELOG.md`, tag GitHub (`v1.4.0`), dan pembanding `ReleaseNotesParser.isVersionNewer`. Jangan menulis nol di depan seperti `1.04.0`. |
| **`versionCode`** | `(MAJOR × 1.000.000) + (MINOR × 10.000) + (PATCH × 100) + BUILD` | `1040000`, `1040100`, `1100000` | Bilangan bulat wajib-naik untuk sistem Android & Google Play (maks. `2.100.000.000`). Slot 2 digit per segmen (`0..99`) mencegah tabrakan seperti `1.10.0` vs `2.0.0`. |

- **Mengapa slot 2 digit (`x.yy.zz.bb`)?** Rumus 1 digit (`MAJOR*100 + MINOR*10 + PATCH`) akan bertabrakan saat `MINOR` atau `PATCH` mencapai angka `10` (misal `1.10.0` bernilai `200`, sama dengan `2.0.0`).
- **Fungsi `VERSION_BUILD` (`0..99`):** Tetap `0` untuk rilis normal. Hanya dinaikkan (`1`, `2`, dst.) jika perlu membangun ulang APK pada `versionName` yang sama tanpa menurunkan `versionCode`.
- **Riwayat transisi:** Pada rilis `v1.4.0`, `versionCode` beralih dari `13` ke `1040000` sehingga pembaruan bagi pengguna lama tetap berjalan mulus tanpa error *downgrade*.
- **Kompatibilitas Gradle Configuration Cache:** `app/build.gradle.kts` membaca `version.properties` melalui `providers.fileContents(...)` dan memvalidasi rentang (`MAJOR 1..2000`, `MINOR/PATCH/BUILD 0..99`) agar perubahan file langsung terdeteksi tanpa merusak `org.gradle.configuration-cache=true`. Versi aplikasi **tidak** disimpan di `gradle/libs.versions.toml` karena berkas tersebut khusus untuk dependensi dan plugin.

### Tabel Contoh Konversi

| `VERSION_MAJOR` | `VERSION_MINOR` | `VERSION_PATCH` | `VERSION_BUILD` | `versionName` | `versionCode` | Tag GitHub |
| :---: | :---: | :---: | :---: | :--- | :--- | :--- |
| `1` | `4` | `0` | `0` | `1.4.0` | `1040000` | `v1.4.0` |
| `1` | `4` | `1` | `0` | `1.4.1` | `1040100` | `v1.4.1` |
| `1` | `4` | `1` | `1` | `1.4.1` *(re-build)* | `1040101` | — |
| `1` | `10` | `0` | `0` | `1.10.0` | `1100000` | `v1.10.0` |
| `2` | `0` | `0` | `0` | `2.0.0` | `2000000` | `v2.0.0` |

---

## 2. Build APK Release Secara Lokal

Untuk membangun APK rilis bertanda tangan di mesin lokal (`./gradlew assembleRelease`), siapkan keystore rilis dan atur 4 *environment variable* berikut (jangan pernah menaruh berkas `.jks`/`.keystore` atau kata sandi ke Git):

- `KEYSTORE_FILE` (path ke berkas `.jks`)
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

---

## 3. Daftar Periksa Saat Merilis Versi Baru

1. **Perbarui `version.properties`** di root proyek:
   - Rilis *Patch* (perbaikan bug/keamanan): naikkan `VERSION_PATCH`, reset `VERSION_BUILD=0`.
   - Rilis *Minor* (fitur baru): naikkan `VERSION_MINOR`, reset `VERSION_PATCH=0` dan `VERSION_BUILD=0`.
   - Rilis *Major* (perombakan besar): naikkan `VERSION_MAJOR`, reset `VERSION_MINOR=0`, `VERSION_PATCH=0`, dan `VERSION_BUILD=0`.
2. **Perbarui dua jalur catatan perubahan:**
   - Tambahkan bagian `## [x.y.z]` di [`CHANGELOG.md`](../CHANGELOG.md) (dipakai otomatis oleh `.github/workflows/release.yml` sebagai *Release Notes* GitHub serta sumber pembaruan aplikasi).
   - Tambahkan ringkasan ramah pengguna untuk menu *Pengaturan → Riwayat Perubahan* pada `AppChangelogCatalog.kt` beserta teks dwibahasa di `res/values/strings.xml` dan `res/values-en/strings.xml`.
3. **Verifikasi lokal sebelum push ke `main`:**
   ```bash
   ./gradlew ktlintCheck detekt lintDebug :app:testDebugUnitTest assembleDebug
   ```
4. **Push ke `main`:**
   - Workflow `.github/workflows/release.yml` otomatis membaca `version.properties`, memeriksa apakah tag `v<versionName>` sudah ada, lalu membangun `Mass-PDF-Terbaru.apk` bertanda tangan beserta checksum `Mass-PDF-Terbaru.apk.sha256` dan menerbitkannya ke GitHub Releases.
