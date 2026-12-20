package com.fengbro.player.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.fengbro.player.core.gesture.DragKind
import com.fengbro.player.core.gesture.PlayerGestureMath
import com.fengbro.player.core.gesture.TapZone

fun Modifier.playerGestures(
    itemId: String,
    zoom: VideoZoomState?,
    onSingleTap: () -> Unit,
    onDoubleTap: (TapZone) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onDragStart: (DragKind) -> Unit,
    onDrag: (distance: Float, extent: Float) -> Unit,
    onDragEnd: (cancelled: Boolean) -> Unit,
): Modifier = pointerInput(itemId, zoom) {
    awaitEachGesture {
        var down = awaitFirstDown()
        var secondTap = false
        val width = size.width.toFloat()
        val height = size.height.toFloat()
        while (true) {
            val event = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                awaitMotionOrUp(down)
            }
            if (event == null) {
                onLongPressStart()
                val last = try {
                    var next: PointerEvent
                    do {
                        next = awaitPointerEvent()
                    } while (next.singlePointer(down)?.pressed == true)
                    next
                } finally {
                    onLongPressEnd()
                }
                if (zoom != null && last.multitouch()) trackVideoTransform(zoom, last)
                break
            }
            if (zoom != null && event.multitouch()) {
                trackVideoTransform(zoom, event)
                break
            }
            val first = event.singlePointer(down) ?: break
            val delta = first.position - down.position
            if (delta.getDistance() > viewConfiguration.touchSlop) {
                if (zoom != null && zoom.scale > 1f) {
                    trackVideoTransform(zoom, event, delta)
                    break
                }
                // Lock the axis and the side once. Crossing the middle must not change functions.
                val kind = PlayerGestureMath.classifyDrag(delta.x, delta.y, down.position.x, width)
                onDragStart(kind)
                var released = false
                var next: PointerEvent = event
                try {
                    while (true) {
                        val change = next.singlePointer(down) ?: break
                        change.consume()
                        val offset = change.position - down.position
                        if (kind == DragKind.Seek) onDrag(offset.x, width) else onDrag(offset.y, height)
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        next = awaitPointerEvent()
                    }
                } finally {
                    onDragEnd(!released)
                }
                // A second finger cancels a pending seek before the pinch takes over.
                if (zoom != null && next.multitouch()) trackVideoTransform(zoom, next)
                break
            }
            first.consume()
            if (secondTap) {
                onDoubleTap(PlayerGestureMath.tapZone(down.position.x, width))
                break
            }
            val next = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
            if (next == null) {
                onSingleTap()
                break
            }
            down = next
            secondTap = true
        }
    }
}

private fun PointerEvent.multitouch() = changes.count { it.pressed } >= 2

private suspend fun AwaitPointerEventScope.trackVideoTransform(
    zoom: VideoZoomState,
    first: PointerEvent,
    initialPan: Offset? = null,
) {
    zoom.manipulating = true
    try {
        var event = first
        while (event.changes.none { it.isConsumed }) {
            if (event === first && initialPan != null) {
                zoom.move(1f, Offset.Zero, initialPan)
            } else if (event.changes.all { it.pressed && it.previousPressed }) {
                // Ignore pointer-count transitions; lifting one finger must not shift the picture.
                zoom.move(event.calculateZoom(), event.calculateCentroid(useCurrent = false), event.calculatePan())
            }
            event.changes.forEach { it.consume() }
            if (event.changes.none { it.pressed }) break
            event = awaitPointerEvent()
        }
    } finally {
        zoom.finishGesture()
    }
}

private fun PointerEvent.singlePointer(down: PointerInputChange): PointerInputChange? =
    changes.singleOrNull()?.takeIf { it.id == down.id && !it.isConsumed }

private suspend fun AwaitPointerEventScope.awaitMotionOrUp(down: PointerInputChange): PointerEvent {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.singlePointer(down) ?: return event
        if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            return event
        }
    }
}
