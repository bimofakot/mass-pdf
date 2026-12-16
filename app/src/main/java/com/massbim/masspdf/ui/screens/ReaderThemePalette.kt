package com.massbim.masspdf.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.ui.theme.OnSurfaceDark
import com.massbim.masspdf.ui.theme.OnSurfaceLight
import com.massbim.masspdf.ui.theme.OnSurfaceVariantDark
import com.massbim.masspdf.ui.theme.OnSurfaceVariantLight
import com.massbim.masspdf.ui.theme.ReaderLightCanvas
import com.massbim.masspdf.ui.theme.ReaderNightCanvas
import com.massbim.masspdf.ui.theme.ReaderSepiaCanvas
import com.massbim.masspdf.ui.theme.WarningBadgeTextLight

@Immutable
data class ReaderThemePalette(val canvasBackground: Color, val statusText: Color, val statusMuted: Color)

fun readerThemePalette(theme: ReaderColorTheme): ReaderThemePalette = when (theme) {
    ReaderColorTheme.LIGHT -> ReaderThemePalette(
        canvasBackground = ReaderLightCanvas,
        statusText = OnSurfaceLight,
        statusMuted = OnSurfaceVariantLight
    )
    ReaderColorTheme.SEPIA -> ReaderThemePalette(
        canvasBackground = ReaderSepiaCanvas,
        statusText = WarningBadgeTextLight,
        statusMuted = WarningBadgeTextLight.copy(alpha = 0.8f)
    )
    ReaderColorTheme.NIGHT -> ReaderThemePalette(
        canvasBackground = ReaderNightCanvas,
        statusText = OnSurfaceDark,
        statusMuted = OnSurfaceVariantDark
    )
}
