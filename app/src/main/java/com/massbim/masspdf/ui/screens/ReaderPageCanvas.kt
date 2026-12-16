package com.massbim.masspdf.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.massbim.masspdf.R
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.pdf.PdfPageDimension
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.ui.theme.ReaderNightSwatch
import com.massbim.masspdf.ui.theme.ReaderPagePaperBg
import com.massbim.masspdf.ui.theme.ReaderSepiaSwatch
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel

@Composable
fun ReaderLoadingStatus(documentTitle: String, palette: ReaderThemePalette, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.reader_opening_title, documentTitle),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.statusText
        )
    }
}

@Composable
fun ReaderPasswordStatus(documentTitle: String, palette: ReaderThemePalette, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Text(
            text = stringResource(R.string.reader_locked_title),
            style = MaterialTheme.typography.titleMedium,
            color = palette.statusText
        )
        Text(
            text = stringResource(R.string.reader_locked_desc, documentTitle),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = palette.statusMuted
        )
    }
}

@Composable
fun ReaderErrorStatus(
    message: String,
    palette: ReaderThemePalette,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(56.dp)
        )
        Text(
            text = stringResource(R.string.reader_error_title),
            style = MaterialTheme.typography.titleMedium,
            color = palette.statusText
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = palette.statusMuted
        )
        Button(onClick = onClose) {
            Text(stringResource(R.string.reader_back_home))
        }
    }
}

@Composable
fun PdfPageItem(
    pageIndex: Int,
    maxWidthDp: Dp,
    maxHeightDp: Dp?,
    targetRenderWidthPx: Int,
    readerColorTheme: ReaderColorTheme,
    autoCropMargins: Boolean,
    viewModel: ReaderViewModel,
    isCurrentPage: Boolean = false,
    onAspectRatioResolved: ((Float) -> Unit)? = null
) {
    var dimension by remember(pageIndex) { mutableStateOf(PdfPageDimension(595, 842)) }
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(pageIndex) { mutableStateOf(false) }
    var retryTrigger by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(pageIndex) {
        dimension = viewModel.getPageDimension(pageIndex)
    }

    LaunchedEffect(pageIndex, targetRenderWidthPx, autoCropMargins, retryTrigger) {
        renderFailed = false
        val rendered = viewModel.renderPage(pageIndex, targetRenderWidthPx, autoCropMargins)
        if (rendered != null) {
            bitmap = rendered
            renderFailed = false
        } else if (bitmap == null || bitmap?.isRecycled == true) {
            renderFailed = true
        }
    }

    val currentBitmap = bitmap
    val activeAspectRatio = if (currentBitmap != null && !currentBitmap.isRecycled && currentBitmap.height > 0) {
        (currentBitmap.width.toFloat() / currentBitmap.height.toFloat()).coerceIn(0.35f, 3f)
    } else {
        dimension.aspectRatio.coerceIn(0.35f, 3f)
    }

    LaunchedEffect(activeAspectRatio, isCurrentPage) {
        if (isCurrentPage) {
            onAspectRatioResolved?.invoke(activeAspectRatio)
        }
    }

    val (pageWidthDp, pageHeightDp) = if (maxHeightDp != null) {
        val candidateHeight = maxWidthDp / activeAspectRatio
        if (candidateHeight <= maxHeightDp) {
            maxWidthDp to candidateHeight
        } else {
            (maxHeightDp * activeAspectRatio).coerceAtMost(maxWidthDp) to maxHeightDp
        }
    } else {
        maxWidthDp to (maxWidthDp / activeAspectRatio)
    }

    val pageBg = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> ReaderPagePaperBg
        ReaderColorTheme.SEPIA -> ReaderSepiaSwatch
        ReaderColorTheme.NIGHT -> ReaderNightSwatch
    }
    val activeColorFilter = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> null
        ReaderColorTheme.SEPIA -> PdfRenderEngine.SepiaModeColorFilter
        ReaderColorTheme.NIGHT -> PdfRenderEngine.NightModeColorFilter
    }
    val placeholderTextColor = readerThemePalette(readerColorTheme).statusMuted

    Surface(
        modifier = Modifier
            .width(pageWidthDp)
            .height(pageHeightDp),
        color = pageBg,
        shadowElevation = 2.dp
    ) {
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.reader_page_cd, pageIndex + 1),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = activeColorFilter
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (renderFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.reader_page_load_failed, pageIndex + 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = placeholderTextColor
                        )
                        TextButton(onClick = { retryTrigger++ }) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.reader_page_loading, pageIndex + 1),
                        style = MaterialTheme.typography.bodySmall,
                        color = placeholderTextColor
                    )
                }
            }
        }
    }
}
