package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.files.DefaultPdfStatus
import com.example.pdf.ThumbnailCacheManager
import com.example.ui.theme.SuccessBadgeBgDark
import com.example.ui.theme.SuccessBadgeBgLight
import com.example.ui.theme.SuccessBadgeTextDark
import com.example.ui.theme.SuccessBadgeTextLight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PdfThumbnailBox(
    docKey: String,
    uriString: String,
    localPath: String?,
    thumbnailCache: ThumbnailCacheManager,
    modifier: Modifier = Modifier
) {
    var thumbnail by remember(docKey) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(docKey, uriString, localPath) {
        thumbnail = thumbnailCache.getThumbnail(docKey, uriString, localPath)
    }

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        val img = thumbnail
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = "Pratinjau halaman pertama PDF",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                imageVector = Icons.Filled.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun DefaultPdfHandlerCard(
    status: DefaultPdfStatus,
    compactBanner: Boolean,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme() || MaterialTheme.colorScheme.background == Color(0xFF121212)

    when (status) {
        is DefaultPdfStatus.IsDefault -> {
            if (compactBanner) return
            val bg = if (isDark) SuccessBadgeBgDark else SuccessBadgeBgLight
            val fg = if (isDark) SuccessBadgeTextDark else SuccessBadgeTextLight
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = bg
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Sudah default",
                        tint = fg
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pembuka PDF Utama Aktif",
                            style = MaterialTheme.typography.titleSmall,
                            color = fg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Semua file PDF otomatis terbuka cepat menggunakan Mass PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = fg.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }
        is DefaultPdfStatus.NotSet -> {
            Card(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Jadikan Pembuka PDF Utama",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Saat jendela pilihan muncul, pilih Mass PDF lalu ketuk 'Selalu' agar PDF dari WhatsApp langsung terbuka di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Atur Sekarang")
                    }
                }
            }
        }
        is DefaultPdfStatus.LockedToOther -> {
            Card(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Jadikan Pembuka PDF Utama",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Saat ini PDF terkunci ke aplikasi ${status.appLabel}. Cara menggantinya:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "1. Ketuk tombol 'Buka Info Aplikasi' di bawah.\n2. Pilih menu 'Buka secara default' lalu ketuk 'Hapus default'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = onActionClick,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Buka Info ${status.appLabel}")
                    }
                }
            }
        }
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale("id", "ID"), "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    return String.format(Locale("id", "ID"), "%.1f MB", mb)
}

fun formatDateShort(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val formatter = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
    return formatter.format(Date(timestampMs))
}
