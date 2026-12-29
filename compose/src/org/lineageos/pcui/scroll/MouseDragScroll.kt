package org.lineageos.pcui.scroll

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * A drag with the primary mouse button (or a touchpad click and drag) moves the content like a finger, as
 * framework lists and scroll views do. Compose's scrollable leaves mouse drags alone (CanDragCalculation in
 * foundation's Scrollable.kt), so without this a person without a wheel cannot scroll our apps.
 *
 * Put it on the same container as the scroll modifier, with the same [state]: before verticalScroll or
 * horizontalScroll in the chain, or in a lazy list's modifier. A drag that a child takes first stays with the
 * child: text selection, sliders, dragging items or a selection rectangle. Touch and stylus stay with the
 * scrollable. [reverseScrolling] is the container's reverseScrolling or reverseLayout.
 */
@Composable
fun Modifier.mouseDragScroll(
    state: ScrollableState,
    orientation: Orientation = Orientation.Vertical,
    enabled: Boolean = true,
    reverseScrolling: Boolean = false,
): Modifier {
    val fling by rememberUpdatedState(ScrollableDefaults.flingBehavior())
    val isReversed = ScrollableDefaults.reverseDirection(LocalLayoutDirection.current, orientation, reverseScrolling)
    // The content follows the pointer: a drag toward the end scrolls back, unless the layout runs the other way.
    val sign = (-1f).takeIf { isReversed } ?: 1f
    if (!enabled) return this
    return pointerInput(state, orientation, sign) {
        coroutineScope {
            var flingJob: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                var overSlop = 0f
                val start = awaitDragSlop(orientation, down.id) { change, over ->
                    change.consume()
                    overSlop = over
                } ?: return@awaitEachGesture
                flingJob?.cancel()
                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                tracker.addPointerInputChange(start)
                val deltas = Channel<Float>(Channel.UNLIMITED)
                deltas.trySend(overSlop * sign)
                val dragJob = launch {
                    state.scroll(MutatePriority.UserInput) {
                        for (delta in deltas) scrollBy(delta)
                    }
                }
                val isCompleted = awaitDragEnd(orientation, start.id) { change ->
                    tracker.addPointerInputChange(change)
                    deltas.trySend(AXIS_DELTA.getValue(orientation)(change.positionChange()) * sign)
                    change.consume()
                }
                deltas.close()
                val limit = viewConfiguration.maximumFlingVelocity
                val velocity = AXIS_VELOCITY.getValue(orientation)(tracker.calculateVelocity(Velocity(limit, limit)))
                val flingVelocity = (velocity * sign).takeIf { isCompleted } ?: 0f
                flingJob = launch {
                    dragJob.join()
                    state.scroll { with(fling) { performFling(flingVelocity) } }
                }
            }
        }
    }
}

private val AXIS_DELTA: Map<Orientation, (Offset) -> Float> = mapOf(
    Orientation.Vertical to { offset -> offset.y },
    Orientation.Horizontal to { offset -> offset.x },
)

private val AXIS_VELOCITY: Map<Orientation, (Velocity) -> Float> = mapOf(
    Orientation.Vertical to { velocity -> velocity.y },
    Orientation.Horizontal to { velocity -> velocity.x },
)

/** Waits for the touch slop along [orientation]: the mouse's own slop is so small that a click would scroll. */
private suspend fun AwaitPointerEventScope.awaitDragSlop(
    orientation: Orientation,
    pointerId: PointerId,
    onSlop: (PointerInputChange, Float) -> Unit,
): PointerInputChange? = when (orientation) {
    Orientation.Vertical -> awaitVerticalTouchSlopOrCancellation(pointerId, onSlop)
    Orientation.Horizontal -> awaitHorizontalTouchSlopOrCancellation(pointerId, onSlop)
}

/** Follows the drag until the button is released (true) or another gesture takes it (false). */
private suspend fun AwaitPointerEventScope.awaitDragEnd(
    orientation: Orientation,
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit,
): Boolean = when (orientation) {
    Orientation.Vertical -> verticalDrag(pointerId, onDrag)
    Orientation.Horizontal -> horizontalDrag(pointerId, onDrag)
}
