package com.example.ui.components

internal data class HorizontalZoomResult(
    val panX: Float,
    val panY: Float
)

internal data class VerticalZoomResult(
    val panX: Float,
    val scrollDeltaPx: Float
)

internal object ReaderZoomMath {

    fun computeHorizontalZoomAndPan(
        oldScale: Float,
        newScale: Float,
        oldPanX: Float,
        oldPanY: Float,
        focalX: Float,
        focalY: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        contentWidthPx: Float,
        contentHeightPx: Float
    ): HorizontalZoomResult {
        if (newScale <= 1.01f) {
            return HorizontalZoomResult(panX = 0f, panY = 0f)
        }
        val safeOldScale = oldScale.coerceAtLeast(1f)
        val ratio = newScale / safeOldScale
        val rawPanX = (focalX - viewportWidthPx / 2f) * (1f - ratio) + oldPanX * ratio + panDeltaX
        val rawPanY = (focalY - viewportHeightPx / 2f) * (1f - ratio) + oldPanY * ratio + panDeltaY

        val maxPanX = ((contentWidthPx * newScale - viewportWidthPx) / 2f).coerceAtLeast(0f)
        val maxPanY = ((contentHeightPx * newScale - viewportHeightPx) / 2f).coerceAtLeast(0f)

        return HorizontalZoomResult(
            panX = rawPanX.coerceIn(-maxPanX, maxPanX),
            panY = rawPanY.coerceIn(-maxPanY, maxPanY)
        )
    }

    fun computeVerticalZoomAndScroll(
        oldScale: Float,
        newScale: Float,
        oldPanX: Float,
        focalX: Float,
        focalY: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        viewportWidthPx: Float
    ): VerticalZoomResult {
        val safeOldScale = oldScale.coerceAtLeast(1f)
        val safeNewScale = newScale.coerceAtLeast(1f)
        val ratio = safeNewScale / safeOldScale

        val clampedPanX = if (safeNewScale <= 1.01f) {
            0f
        } else {
            val rawPanX = (focalX - viewportWidthPx / 2f) * (1f - ratio) + oldPanX * ratio + panDeltaX
            val maxPanX = ((viewportWidthPx * safeNewScale - viewportWidthPx) / 2f).coerceAtLeast(0f)
            rawPanX.coerceIn(-maxPanX, maxPanX)
        }

        val scrollDeltaPx = (focalY / safeOldScale) - ((focalY + panDeltaY) / safeNewScale)
        return VerticalZoomResult(
            panX = clampedPanX,
            scrollDeltaPx = scrollDeltaPx
        )
    }
}
