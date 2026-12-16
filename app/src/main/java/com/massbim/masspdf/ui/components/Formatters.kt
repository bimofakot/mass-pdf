package com.massbim.masspdf.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.massbim.masspdf.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val locale = Locale.getDefault()
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(locale, "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    return String.format(locale, "%.1f MB", mb)
}

fun formatDateShort(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())
    return Instant.ofEpochMilli(timestampMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

fun formatDateTimeDetailed(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(timestampMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

@Composable
fun localizedFolderLabel(rawLabel: String): String = when (rawLabel) {
    "WhatsApp" -> stringResource(R.string.folder_label_whatsapp)
    "Telegram" -> stringResource(R.string.folder_label_telegram)
    "Unduhan" -> stringResource(R.string.folder_label_downloads)
    "Dokumen" -> stringResource(R.string.folder_label_documents)
    "SD Card" -> stringResource(R.string.folder_label_sd_card)
    "Tersimpan" -> stringResource(R.string.folder_label_saved)
    "Dipilih" -> stringResource(R.string.folder_label_picked)
    "Dari Tautan Web" -> stringResource(R.string.folder_label_web_link)
    "Contoh" -> stringResource(R.string.folder_label_sample)
    "Penyimpanan" -> stringResource(R.string.folder_label_storage)
    "Bookmark" -> stringResource(R.string.folder_label_bookmark)
    else -> rawLabel
}
