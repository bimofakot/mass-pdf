package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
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

    val rangeErrorMsg = stringResource(R.string.jump_dialog_range_error, totalPages)

    fun submit() {
        val parsed = inputText.trim().toIntOrNull()
        if (parsed == null || parsed !in 1..totalPages) {
            errorMsg = rangeErrorMsg
        } else {
            onJump(parsed - 1)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.jump_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.jump_dialog_total, totalPages),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { value ->
                        inputText = value.filter { it.isDigit() }
                        errorMsg = null
                    },
                    label = { Text(stringResource(R.string.jump_dialog_label)) },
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
                Text(stringResource(R.string.action_open))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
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
        title = { Text(stringResource(R.string.brightness_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isSystem) {
                        stringResource(R.string.brightness_system_desc)
                    } else {
                        stringResource(R.string.brightness_custom_desc, (sliderVal * 100f).roundToInt())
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
                        text = stringResource(R.string.brightness_min_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.brightness_max_label),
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
                        Text(stringResource(R.string.brightness_reset_button))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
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
                text = if (isExistingBookmark) {
                    stringResource(R.string.bookmark_dialog_edit_title)
                } else {
                    stringResource(R.string.bookmark_dialog_add_title)
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        R.string.bookmark_dialog_meta,
                        docTitle,
                        pageOneBased,
                        totalPages.coerceAtLeast(1)
                    ),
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
                    label = { Text(stringResource(R.string.bookmark_dialog_note_label)) },
                    placeholder = { Text(stringResource(R.string.bookmark_dialog_note_placeholder)) },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text(
                            stringResource(
                                R.string.bookmark_dialog_char_count,
                                noteText.length,
                                MAX_BOOKMARK_NOTE_LENGTH
                            )
                        )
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
                        Text(stringResource(R.string.bookmark_dialog_delete_button))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(noteText.trim()) },
                modifier = Modifier.testTag("save_bookmark_note_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private const val MAX_BOOKMARK_NOTE_LENGTH = 160

@Composable
fun PdfPasswordDialog(
    docTitle: String,
    isIncorrectPassword: Boolean,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember(docTitle, isIncorrectPassword) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    fun submitIfValid() {
        if (password.isNotEmpty()) {
            onSubmit(password)
        }
    }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.password_dialog_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.password_dialog_desc, docTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password_dialog_label)) },
                    singleLine = true,
                    isError = isIncorrectPassword,
                    supportingText = if (isIncorrectPassword) {
                        { Text(stringResource(R.string.password_dialog_incorrect)) }
                    } else {
                        null
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("pdf_password_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (passwordVisible) {
                                    stringResource(R.string.password_dialog_hide_cd)
                                } else {
                                    stringResource(R.string.password_dialog_show_cd)
                                }
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { submitIfValid() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { submitIfValid() },
                enabled = password.isNotEmpty(),
                modifier = Modifier.testTag("pdf_password_submit_button")
            ) {
                Text(stringResource(R.string.action_open))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("pdf_password_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
