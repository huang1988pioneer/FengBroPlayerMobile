package com.fengbro.player.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import com.fengbro.player.core.gesture.DragKind
import com.fengbro.player.core.gesture.PlayerGestureMath
import com.fengbro.player.core.gesture.TapZone

fun Modifier.playerGestures(
    itemId: String,
    onSingleTap: () -> Unit,
    onDoubleTap: (TapZone) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onDragStart: (DragKind) -> Unit,
    onDrag: (distance: Float, extent: Float) -> Unit,
    onDragEnd: (cancelled: Boolean) -> Unit,
): Modifier = pointerInput(itemId) {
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
                try {
                    while (awaitPointerEvent().singlePointer(down)?.pressed == true) { /* wait for release */ }
                } finally {
                    onLongPressEnd()
                }
                break
            }
            val first = event.singlePointer(down) ?: break
            val delta = first.position - down.position
            if (delta.getDistance() > viewConfiguration.touchSlop) {
                // Lock the axis and the side once. Crossing the middle must not change functions.
                val kind = PlayerGestureMath.classifyDrag(delta.x, delta.y, down.position.x, width)
                onDragStart(kind)
                var released = false
                try {
                    var change = first
                    while (true) {
                        change.consume()
                        val offset = change.position - down.position
                        if (kind == DragKind.Seek) onDrag(offset.x, width) else onDrag(offset.y, height)
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        change = awaitPointerEvent().singlePointer(down) ?: break
                    }
                } finally {
                    onDragEnd(!released)
                }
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
            // A swipe immediately after tapping the screen is still a swipe.
            down = next
            secondTap = true
        }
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
