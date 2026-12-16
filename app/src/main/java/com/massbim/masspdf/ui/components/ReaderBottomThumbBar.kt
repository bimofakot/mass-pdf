package com.massbim.masspdf.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.massbim.masspdf.R
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.ui.theme.ReaderLightSwatch
import com.massbim.masspdf.ui.theme.ReaderNightSwatch
import com.massbim.masspdf.ui.theme.ReaderSepiaSwatch
import kotlin.math.roundToInt

@Composable
fun ReaderBottomThumbBar(
    currentPage: Int,
    totalPages: Int,
    zoomScale: Float,
    minZoom: Float,
    maxZoom: Float,
    readerColorTheme: ReaderColorTheme,
    scrollMode: ReaderScrollMode,
    onScrubToPage: (Int) -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onZoomIn: () -> Unit,
    onSelectColorTheme: (ReaderColorTheme) -> Unit,
    onToggleScrollMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var sliderValue by remember(totalPages) { mutableFloatStateOf(currentPage.toFloat()) }

    LaunchedEffect(currentPage, isScrubbing) {
        if (!isScrubbing) {
            sliderValue = currentPage.toFloat()
        }
    }

    val previewPageIndex = sliderValue.roundToInt().coerceIn(0, (totalPages - 1).coerceAtLeast(0))

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = isScrubbing && totalPages > 1,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = stringResource(R.string.page_progress_spaced, previewPageIndex + 1, totalPages),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reader_bottom_toolbar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (totalPages > 1) {
                    Slider(
                        value = sliderValue.coerceIn(0f, (totalPages - 1).toFloat()),
                        onValueChange = { value ->
                            isScrubbing = true
                            sliderValue = value
                        },
                        onValueChangeFinished = {
                            val target = sliderValue.roundToInt().coerceIn(0, totalPages - 1)
                            isScrubbing = false
                            onScrubToPage(target)
                        },
                        valueRange = 0f..(totalPages - 1).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .testTag("reader_page_scrubber")
                    )
                }

                ReaderZoomAndScrollRow(
                    zoomScale = zoomScale,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    scrollMode = scrollMode,
                    onZoomOut = onZoomOut,
                    onResetZoom = onResetZoom,
                    onZoomIn = onZoomIn,
                    onToggleScrollMode = onToggleScrollMode
                )

                ReaderColorThemeRow(
                    readerColorTheme = readerColorTheme,
                    onSelectColorTheme = onSelectColorTheme
                )
            }
        }
    }
}

@Composable
private fun ReaderZoomAndScrollRow(
    zoomScale: Float,
    minZoom: Float,
    maxZoom: Float,
    scrollMode: ReaderScrollMode,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleScrollMode: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onZoomOut,
                enabled = zoomScale > minZoom + 0.01f,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_zoom_out")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ZoomOut,
                    contentDescription = stringResource(R.string.reader_zoom_out_cd)
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (zoomScale > 1.02f) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onResetZoom)
                    .testTag("btn_zoom_reset")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.reader_zoom_percent, (zoomScale * 100f).roundToInt()),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (zoomScale > 1.02f) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            IconButton(
                onClick = onZoomIn,
                enabled = zoomScale < maxZoom - 0.01f,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_zoom_in")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ZoomIn,
                    contentDescription = stringResource(R.string.reader_zoom_in_cd)
                )
            }
        }

        val isHorizontal = scrollMode == ReaderScrollMode.HORIZONTAL
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isHorizontal) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggleScrollMode)
                .testTag("btn_scroll_mode")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (isHorizontal) {
                        Icons.Outlined.AutoStories
                    } else {
                        Icons.Outlined.ViewAgenda
                    },
                    contentDescription = stringResource(R.string.reader_scroll_mode_cd),
                    tint = if (isHorizontal) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isHorizontal) {
                        stringResource(R.string.scroll_mode_horizontal_short)
                    } else {
                        stringResource(R.string.scroll_mode_vertical_short)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isHorizontal) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun ReaderColorThemeRow(readerColorTheme: ReaderColorTheme, onSelectColorTheme: (ReaderColorTheme) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReaderColorThemeChip(
            label = stringResource(R.string.reader_theme_light),
            swatchColor = ReaderLightSwatch,
            selected = readerColorTheme == ReaderColorTheme.LIGHT,
            onClick = { onSelectColorTheme(ReaderColorTheme.LIGHT) },
            modifier = Modifier
                .weight(1f)
                .testTag("btn_theme_light")
        )
        ReaderColorThemeChip(
            label = stringResource(R.string.reader_theme_sepia_short),
            swatchColor = ReaderSepiaSwatch,
            selected = readerColorTheme == ReaderColorTheme.SEPIA,
            onClick = { onSelectColorTheme(ReaderColorTheme.SEPIA) },
            modifier = Modifier
                .weight(1f)
                .testTag("btn_theme_sepia")
        )
        ReaderColorThemeChip(
            label = stringResource(R.string.reader_theme_night_short),
            swatchColor = ReaderNightSwatch,
            selected = readerColorTheme == ReaderColorTheme.NIGHT,
            onClick = { onSelectColorTheme(ReaderColorTheme.NIGHT) },
            modifier = Modifier
                .weight(1f)
                .testTag("btn_theme_night")
        )
    }
}

@Composable
private fun ReaderColorThemeChip(
    label: String,
    swatchColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
