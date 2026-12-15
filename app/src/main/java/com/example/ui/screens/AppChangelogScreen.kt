package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R

data class ChangelogReleaseEntry(
    val version: String,
    val title: String,
    val highlights: List<String>
)

object AppChangelogCatalog {
    val entries: List<ChangelogReleaseEntry> = listOf(
        ChangelogReleaseEntry(
            version = "1.3.2",
            title = "Perbaikan Ganti Nama Scoped Storage, Thumbnail, & Isolasi Ruang Baca",
            highlights = listOf(
                "Menambahkan dukungan fallback sistem saat mengganti nama file tanpa izin akses semua file serta mencegah duplikasi bookmark ketika kunci dokumen berubah.",
                "Membuat pembacaan validasi PDF tahan terhadap aliran data bertahap dan memulihkan otomatis thumbnail sampul yang rusak melalui penyimpanan sementara atomik.",
                "Mengisolasi dialog dan posisi halaman per dokumen, menjaga keyboard pencarian tidak muncul mendadak saat layar diputar, serta memastikan penutupan berkas cetak selesai sebelum callback sistem.",
                "Mengunduh pembaruan APK ke file sementara terlebih dahulu dan memvalidasi format tag rilis sebelum memuat catatan pembaruan."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.3.1",
            title = "Perbaikan Stabilitas Ruang Baca, Hapus File, & Sinkronisasi",
            highlights = listOf(
                "Memperbaiki penghapusan permanen tanpa izin akses penuh agar status hapus akurat dan tidak menghapus catatan file yang gagal dihapus.",
                "Menjaga posisi halaman saat beralih antara mode Gulir Vertikal dan Geser Horizontal, serta mempertahankan pencarian teks dan dialog kata sandi saat layar berputar.",
                "Menjamin progres halaman terakhir tetap tersimpan meski pembaca langsung ditutup cepat, serta memperbaiki tampilan label kecerahan 5%–100%.",
                "Menyempurnakan keamanan impor PDF (menulis ke file sementara terlebih dahulu), memblokir ketukan di balik overlay loading, dan mencegah pembaruan tertunda berjalan ulang pada versi yang sudah terbaru."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.3.0",
            title = "Cari Teks Dalam PDF, Password, Cetak, & Panduan Merek HP",
            highlights = listOf(
                "Pencarian kata langsung di dalam isi halaman PDF pada seluruh perangkat Android 8.0 hingga Android 16, lengkap dengan daftar cuplikan temuan, tombol hasil sebelumnya/berikutnya, dan lompat ke halaman.",
                "Dukungan membuka dokumen PDF yang dilindungi kata sandi lewat dialog input kata sandi yang aman (bekerja baik di Android terbaru maupun perangkat Android 8–14).",
                "Fitur Cetak PDF langsung dari menu titik tiga di ruang baca melalui layanan cetak bawaan Android.",
                "Panduan praktis khusus pengguna HP Samsung (termasuk Auto Blocker), Xiaomi/Redmi/POCO (HyperOS/MIUI), OPPO/realme, dan Vivo/iQOO di menu Pengaturan untuk atur Default PDF, izin semua file, dan pembaruan APK.",
                "Pemusatan penuh seluruh teks antarmuka aplikasi agar lebih rapi dan konsisten di setiap layar."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.2.1",
            title = "Perbaikan Akurasi Zoom & Gestur Ruang Baca",
            highlights = listOf(
                "Memperbaiki bug zoom agar selalu mengunci titik fokus tepat di bawah jari saat mencubit, mengetuk dua kali, maupun memakai tombol - / 100% / +.",
                "Menghilangkan efek halaman bergeser atau melompat mendadak saat melakukan zoom pada mode gulir Vertikal maupun Geser Horizontal.",
                "Memperhalus pemisahan antara ketukan, gulir satu jari saat diperbesar, dan penyelarasan ukuran halaman agar proporsi PDF tetap presisi."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.2.0",
            title = "Rombakan Ruang Baca, Mode Sepia, & Catatan Bookmark",
            highlights = listOf(
                "Tata letak ruang baca lebih lega: nama file PDF terbaca jelas di header atas bersama pil halaman, tombol Bookmark + catatan, dan menu titik tiga untuk opsi lanjutan.",
                "Bilah jempol melayang baru di bagian bawah dengan slider lompat halaman cepat beserta gelembung nomor halaman, tombol Zoom (- / 100% / +), serta pengalih cepat mode gulir Vertikal atau Geser Horizontal.",
                "Mode Sepia Hangat dengan latar krem kertas buku dan tinta cokelat lembut untuk kenyamanan membaca jangka panjang, melengkapi Mode Terang dan Mode Malam.",
                "Fitur Potong Margin Putih otomatis, pengatur kecerahan layar khusus baca, dan perlindungan poni kamera (display cutout) saat membaca mendatar.",
                "Dukungan menulis dan mengedit catatan singkat pada setiap Bookmark baik langsung dari ruang baca maupun dari tab Bookmark."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.1.1",
            title = "Perbaikan Bug Loading Terjebak & Pindai Lebih Cepat",
            highlights = listOf(
                "Memperbaiki bug indikator loading di Pustaka maupun ruang baca yang kadang terus berputar dan tidak berhenti.",
                "Mencegah pemindaian ganda saat membuka aplikasi serta mempercepat pindai folder dengan melewati folder foto/video/stiker yang tidak berisi PDF.",
                "Menjamin seluruh overlay unduhan, impor tautan, dan pembukaan PDF selalu berhenti rapi bila terjadi kendala memori atau jaringan.",
                "Menjaga nama PDF dan data ukuran file pada Riwayat Terakhir Dibaca tidak tertimpa 0 KB saat dibuka lewat Bookmark."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.1.0",
            title = "Navigasi 3 Tab, Pencarian Instan, & Pustaka Pro",
            highlights = listOf(
                "Navigasi lebih lapang dengan 3 tab utama (Pustaka, Cari, Bookmark) di ponsel, dan otomatis menjadi bilah samping di tablet atau layar lipat.",
                "Menu Pengaturan kini praktis diakses dari ikon gerigi di pojok kanan atas.",
                "Tab Cari otomatis membuka keyboard saat disentuh, menutup keyboard saat daftar digulir, serta punya filter cepat (WhatsApp, Hari Ini, > 5 MB) dan riwayat pencarian.",
                "Bagian Terakhir Dibaca hadir di paling atas Pustaka bersama halaman Lihat Semua dan tombol bersihkan riwayat tanpa menyentuh file PDF asli.",
                "Tampilan Daftar dapat diubah ke Grid Sampul, lengkap dengan filter sumber folder, tarik untuk menyegarkan (Pull-to-Refresh), dan animasi shimmer saat memindai.",
                "Menu titik tiga pada setiap file untuk Ganti Nama, Info Detail lokasi penyimpanan, Bagikan, dan Hapus Permanen dengan dialog konfirmasi yang jelas.",
                "Penyegaran warna kontras tinggi untuk Mode Terang dan Mode Gelap OLED, serta penampil Riwayat Perubahan offline."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.4",
            title = "Pemasangan Pembaruan Lebih Praktis",
            highlights = listOf(
                "Pemasangan pembaruan aplikasi memakai pemasang bawaan Android langsung tanpa membungkus ulang file.",
                "Catatan rilis pembaruan disaring agar bebas dari teks teknis yang membingungkan.",
                "Penjelasan singkat terkait pemindaian keamanan bawaan sistem Android saat memperbarui."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.3",
            title = "Catatan Pembaruan Rapi & Informatif",
            highlights = listOf(
                "Menampilkan perbandingan versi terpasang dan versi terbaru pada jendela pembaruan.",
                "Menampilkan ringkasan perubahan berbahasa Indonesia yang rapi pada popup pembaruan."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.2",
            title = "Perbaikan Pembaruan Otomatis",
            highlights = listOf(
                "Pengingat pembaruan tetap tersimpan di perangkat hingga versi baru terpasang.",
                "Jalur cadangan otomatis jika pemeriksaan pembaruan sedang padat.",
                "Indikator proses saat mengunduh dan memverifikasi keaslian APK pembaruan."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.1",
            title = "Pemindaian Menyeluruh & Hemat RAM",
            highlights = listOf(
                "Pemindaian otomatis seluruh folder WhatsApp, Telegram, Unduhan, Dokumen, dan kartu SD.",
                "Pemisahan tegas antara cache sementara dan dokumen PDF tersimpan agar file Anda selalu aman.",
                "Indeks cepat database lokal dan optimasi hemat memori untuk HP dengan RAM 2–3 GB."
            )
        ),
        ChangelogReleaseEntry(
            version = "1.0.0",
            title = "Rilis Awal Mass PDF",
            highlights = listOf(
                "Pembaca PDF offline ringan berbasis mesin render native Android.",
                "Dukungan buka langsung dari WhatsApp/peramban, Mode Baca Malam, pinch-to-zoom, dan Bookmark halaman.",
                "Pemeriksa pembaruan mandiri lengkap dengan verifikasi keamanan SHA-256."
            )
        )
    )
}

@Composable
fun ChangelogScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("changelog_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.changelog_back_cd)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.changelog_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.changelog_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(AppChangelogCatalog.entries, key = { it.version }) { entry ->
                    val isCurrent = entry.version == BuildConfig.VERSION_NAME
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("changelog_card_${entry.version}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "v${entry.version}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.changelog_installed_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                entry.highlights.forEach { point ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = point,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}
