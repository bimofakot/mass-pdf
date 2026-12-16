package com.massbim.masspdf.ui.screens

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

fun Modifier.readerTapAndDoubleTap(
    getZoomScale: () -> Float,
    onSingleTap: () -> Unit,
    onDoubleTapZoom: (targetScale: Float, focalPoint: Offset) -> Unit
): Modifier = pointerInput(Unit) {
    detectTapGestures(
        onTap = { onSingleTap() },
        onDoubleTap = { tapOffset ->
            val target = if (getZoomScale() > 1.1f) ReaderViewModel.MIN_ZOOM_SCALE else 2f
            onDoubleTapZoom(target, tapOffset)
        }
    )
}

fun Modifier.readerPinchAndPanGestures(
    scope: CoroutineScope,
    listState: LazyListState,
    getZoomScale: () -> Float,
    getScrollMode: () -> ReaderScrollMode,
    onApplyZoomAndPan: (targetScale: Float, focalPoint: Offset, panDelta: Offset) -> Unit
): Modifier = pointerInput(Unit) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pastTouchSlop = false
        var totalPan = Offset.Zero
        var isMultiTouch = false
        val velocityTracker = VelocityTracker()

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                scope.maybeFlingVerticalAfterPan(
                    pastTouchSlop = pastTouchSlop,
                    isMultiTouch = isMultiTouch,
                    scrollMode = getScrollMode(),
                    scale = getZoomScale(),
                    velocityTracker = velocityTracker,
                    listState = listState
                )
                break
            }

            if (pressed.size >= 2) {
                isMultiTouch = true
                pastTouchSlop = true
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                if (zoomChange != 1f || panChange != Offset.Zero) {
                    val target = (getZoomScale() * zoomChange).coerceIn(
                        ReaderViewModel.MIN_ZOOM_SCALE,
                        ReaderViewModel.MAX_ZOOM_SCALE
                    )
                    onApplyZoomAndPan(target, centroid, panChange)
                }
                event.changes.forEach { it.consume() }
            } else if (getZoomScale() > 1.02f) {
                val change = pressed.first()
                val panChange = event.calculatePan()
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                if (!pastTouchSlop) {
                    totalPan += panChange
                    if (totalPan.getDistance() > touchSlop) {
                        pastTouchSlop = true
                        onApplyZoomAndPan(getZoomScale(), change.position, totalPan)
                        event.changes.forEach { it.consume() }
                    }
                } else {
                    if (panChange != Offset.Zero) {
                        onApplyZoomAndPan(getZoomScale(), change.position, panChange)
                    }
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
}

private fun CoroutineScope.maybeFlingVerticalAfterPan(
    pastTouchSlop: Boolean,
    isMultiTouch: Boolean,
    scrollMode: ReaderScrollMode,
    scale: Float,
    velocityTracker: VelocityTracker,
    listState: LazyListState
) {
    if (!pastTouchSlop || isMultiTouch) return
    if (scrollMode != ReaderScrollMode.VERTICAL || scale <= 1.02f) return
    val vel = velocityTracker.calculateVelocity()
    if (abs(vel.y) > 80f) {
        launch { listState.animateScrollBy(-vel.y / scale * 0.25f) }
    }
}
