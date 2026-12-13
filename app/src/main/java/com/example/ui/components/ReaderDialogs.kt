package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun JumpToPageDialog(
    currentPageOneBased: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(currentPageOneBased.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val parsed = inputText.trim().toIntOrNull()
        if (parsed == null || parsed !in 1..totalPages) {
            errorMsg = "Masukkan angka antara 1 sampai $totalPages"
        } else {
            onJump(parsed - 1)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lompat ke Halaman") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Total dokumen ini $totalPages halaman.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { value ->
                        inputText = value.filter { it.isDigit() }
                        errorMsg = null
                    },
                    label = { Text("Nomor halaman") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jump_page_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                modifier = Modifier.testTag("confirm_jump_button")
            ) {
                Text("Buka")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun ReaderBrightnessDialog(
    currentBrightness: Float,
    onBrightnessChange: (Float) -> Unit,
    onResetToSystem: () -> Unit,
    onDismiss: () -> Unit
) {
    val isSystem = currentBrightness < 0f
    var sliderVal by remember(currentBrightness) {
        mutableFloatStateOf(if (isSystem) 0.5f else currentBrightness.coerceIn(0.05f, 1f))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kecerahan Layar Baca") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isSystem) {
                        "Mengikuti kecerahan sistem perangkat."
                    } else {
                        "Kecerahan khusus pembaca: ${(sliderVal * 100f).roundToInt()}%"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Slider(
                    value = sliderVal,
                    onValueChange = { value ->
                        sliderVal = value.coerceIn(0.05f, 1f)
                        onBrightnessChange(sliderVal)
                    },
                    valueRange = 0.05f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_brightness_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Redup (5%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Terang (100%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!isSystem) {
                    OutlinedButton(
                        onClick = onResetToSystem,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_system_brightness_button")
                    ) {
                        Text("Kembalikan ke Kecerahan Sistem")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Selesai")
            }
        }
    )
}

@Composable
fun BookmarkNoteDialog(
    docTitle: String,
    pageOneBased: Int,
    totalPages: Int,
    initialNote: String,
    isExistingBookmark: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDeleteBookmark: (() -> Unit)? = null
) {
    var noteText by remember(docTitle, pageOneBased, initialNote) {
        mutableStateOf(initialNote)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isExistingBookmark) "Edit Catatan Bookmark" else "Simpan Bookmark",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "$docTitle • Halaman $pageOneBased dari ${totalPages.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { value ->
                        if (value.length <= MAX_BOOKMARK_NOTE_LENGTH) {
                            noteText = value
                        }
                    },
                    label = { Text("Catatan singkat (opsional)") },
                    placeholder = { Text("Misal: Ringkasan bab 2 atau nomor rekening") },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text("${noteText.length}/$MAX_BOOKMARK_NOTE_LENGTH karakter")
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onSave(noteText.trim()) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookmark_note_input")
                )
                if (isExistingBookmark && onDeleteBookmark != null) {
                    TextButton(
                        onClick = onDeleteBookmark,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("delete_bookmark_from_dialog_button")
                    ) {
                        Text("Hapus Bookmark Halaman Ini")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(noteText.trim()) },
                modifier = Modifier.testTag("save_bookmark_note_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private const val MAX_BOOKMARK_NOTE_LENGTH = 160
