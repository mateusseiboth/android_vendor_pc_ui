package org.lineageos.pcui.scroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** The strip at the edge that answers the pointer. */
private val HIT_WIDTH = 12.dp

/** The thumb while it only shows where the view is. */
private val THIN = 4.dp

/** The thumb and its track under the pointer or while dragged. */
private val WIDE = 8.dp
private val EDGE_GAP = 2.dp
private val TRACK_INSET = 2.dp
private val MIN_THUMB = 32.dp
private const val IDLE_MILLIS = 1000L
private const val FADE_MILLIS = 250
private const val THUMB_ALPHA = 0.4f
private const val THUMB_HOVER_ALPHA = 0.6f
private const val THUMB_DRAG_ALPHA = 0.75f
private const val TRACK_ALPHA = 0.1f

/** A click in the track moves this share of the view. */
private const val PAGE_SHARE = 0.9f

/**
 * A thin scrollbar over the end edge of a scrolling container, drawn in the theme's onSurface color so it
 * follows light and dark themes. It shows while the content scrolls or the pointer moves over the container
 * and hides after a second of rest. Under the pointer it widens; its thumb can be dragged and a click in the
 * track moves a page. A touch can drag the thumb while it shows. Nothing shows when everything fits.
 *
 * Put it before the scroll modifier in the chain (or in a lazy list's modifier) so it sees the container's
 * size, not the content's. [reverseLayout] is the container's reverseScrolling or reverseLayout.
 */
@Composable
fun Modifier.scrollbar(
    adapter: ScrollbarAdapter,
    orientation: Orientation = Orientation.Vertical,
    reverseLayout: Boolean = false,
): Modifier {
    val bar = remember { BarState() }
    val color = MaterialTheme.colorScheme.onSurface
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val layout = remember(adapter, orientation, reverseLayout, isRtl) {
        BarLayout(adapter, BAR_AXES.getValue(orientation), reverseLayout, isAtStart = isRtl && orientation == Orientation.Vertical)
    }
    LaunchedEffect(bar) { bar.runAutoHide() }
    LaunchedEffect(adapter) { snapshotFlow { adapter.scrollOffset }.drop(1).collect { bar.reveal() } }
    return pointerInput(layout) {
        coroutineScope {
            val pointer = BarPointer(bar, layout, this, this@pointerInput)
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    pointer.handle(event, size.toSize())
                }
            }
        }
    }.drawWithContent {
        drawContent()
        drawBar(bar, layout, color)
    }
}

/** Shown or hidden, hovered and dragged: what the bar looks like right now. */
private class BarState {
    val alpha = Animatable(0f)
    var isHovered by mutableStateOf(false)
    var isDragged by mutableStateOf(false)
    private val activity = Channel<Unit>(Channel.CONFLATED)

    val isShown: Boolean get() = alpha.value > 0f

    fun reveal() {
        activity.trySend(Unit)
    }

    /** Each sign of activity shows the bar; it hides once the pointer has left it and a second has passed. */
    suspend fun runAutoHide() {
        activity.receiveAsFlow().collectLatest {
            alpha.animateTo(1f, tween(FADE_MILLIS))
            snapshotFlow { isHovered || isDragged }.first { isActive -> !isActive }
            delay(IDLE_MILLIS)
            alpha.animateTo(0f, tween(FADE_MILLIS))
        }
    }
}

/** Maps the bar's main axis (along the scroll) and cross axis to the container's x and y. */
private class BarAxis(
    val main: (Offset) -> Float,
    val cross: (Offset) -> Float,
    val mainLength: (Size) -> Float,
    val crossLength: (Size) -> Float,
    val point: (main: Float, cross: Float) -> Offset,
    val box: (main: Float, cross: Float) -> Size,
)

private val BAR_AXES: Map<Orientation, BarAxis> = mapOf(
    Orientation.Vertical to BarAxis(
        main = { position -> position.y },
        cross = { position -> position.x },
        mainLength = { size -> size.height },
        crossLength = { size -> size.width },
        point = { main, cross -> Offset(cross, main) },
        box = { main, cross -> Size(cross, main) },
    ),
    Orientation.Horizontal to BarAxis(
        main = { position -> position.x },
        cross = { position -> position.y },
        mainLength = { size -> size.width },
        crossLength = { size -> size.height },
        point = { main, cross -> Offset(main, cross) },
        box = { main, cross -> Size(main, cross) },
    ),
)

/** Where the thumb is on the track, in pixels from the track's start. */
private class Thumb(val start: Float, val length: Float, private val travel: Float, private val maxOffset: Float, private val isFlipped: Boolean) {
    fun contains(position: Float): Boolean = position >= start && position <= start + length

    /** The scroll offset that puts the thumb's start at [thumbStart]. */
    fun offsetAt(thumbStart: Float): Float {
        if (travel <= 0f) return 0f
        val share = (thumbStart / travel).coerceIn(0f, 1f)
        return maxOffset * ((1f - share).takeIf { isFlipped } ?: share)
    }
}

/** The bar of one container: its axis, its edge and the thumb for the container's current scroll. */
private class BarLayout(val adapter: ScrollbarAdapter, val axis: BarAxis, val isFlipped: Boolean, private val isAtStart: Boolean) {
    fun thumb(size: Size, density: Density): Thumb? {
        val track = axis.mainLength(size) - 2 * with(density) { TRACK_INSET.toPx() }
        val maxOffset = adapter.maxScrollOffset
        if (maxOffset <= 0f || track <= 0f) return null
        val minThumb = with(density) { MIN_THUMB.toPx() }
        val length = (track * adapter.viewportSize / adapter.contentSize).coerceIn(minOf(minThumb, track), track)
        val travel = track - length
        val share = (adapter.scrollOffset / maxOffset).coerceIn(0f, 1f)
        val shown = (1f - share).takeIf { isFlipped } ?: share
        return Thumb(travel * shown, length, travel, maxOffset, isFlipped)
    }

    /** The pointer's place along the track. */
    fun trackPosition(position: Offset, density: Density): Float = axis.main(position) - with(density) { TRACK_INSET.toPx() }

    fun isInStrip(position: Offset, size: Size, density: Density): Boolean {
        val hit = with(density) { HIT_WIDTH.toPx() }
        val cross = axis.cross(position)
        if (isAtStart) return cross <= hit
        return cross >= axis.crossLength(size) - hit
    }

    /** Where a bar [thickness] thick starts across the container. */
    fun crossStart(size: Size, thickness: Float, gap: Float): Float =
        gap.takeIf { isAtStart } ?: (axis.crossLength(size) - gap - thickness)
}

private fun DrawScope.drawBar(bar: BarState, layout: BarLayout, color: Color) {
    val alpha = bar.alpha.value
    if (alpha <= 0f) return
    val thumb = layout.thumb(size, this) ?: return
    val isActive = bar.isHovered || bar.isDragged
    val thickness = WIDE.toPx().takeIf { isActive } ?: THIN.toPx()
    val cross = layout.crossStart(size, thickness, EDGE_GAP.toPx())
    val inset = TRACK_INSET.toPx()
    val radius = CornerRadius(thickness / 2)
    val axis = layout.axis
    val trackColor = color.copy(alpha = TRACK_ALPHA * alpha).takeIf { isActive } ?: Color.Transparent
    drawRoundRect(trackColor, axis.point(inset, cross), axis.box(axis.mainLength(size) - 2 * inset, thickness), radius)
    val thumbAlpha = listOf(bar.isDragged to THUMB_DRAG_ALPHA, bar.isHovered to THUMB_HOVER_ALPHA)
        .firstOrNull { it.first }?.second ?: THUMB_ALPHA
    drawRoundRect(color.copy(alpha = thumbAlpha * alpha), axis.point(inset + thumb.start, cross), axis.box(thumb.length, thickness), radius)
}

/**
 * The pointer over the container, seen before its children (initial pass). A press in the strip while the bar
 * shows belongs to the bar: on the thumb it drags it, in the track (mouse only) it moves a page. Every other
 * event goes on to the content untouched.
 */
private class BarPointer(
    private val bar: BarState,
    private val layout: BarLayout,
    private val scope: CoroutineScope,
    private val density: Density,
) {
    private var isOwned = false
    private var grab = 0f
    private var scrollJob: Job? = null

    private val byType: Map<PointerEventType, (PointerEvent, PointerInputChange, Size) -> Unit> = mapOf(
        PointerEventType.Press to ::onPress,
        PointerEventType.Move to ::onMove,
        PointerEventType.Enter to ::onMove,
        PointerEventType.Release to ::onRelease,
        PointerEventType.Exit to ::onExit,
    )

    fun handle(event: PointerEvent, size: Size) {
        val change = event.changes.firstOrNull() ?: return
        byType[event.type]?.invoke(event, change, size)
    }

    private fun onPress(event: PointerEvent, change: PointerInputChange, size: Size) {
        if (!bar.isShown || !layout.isInStrip(change.position, size, density)) return
        val isMouse = change.type == PointerType.Mouse
        if (isMouse && !event.buttons.isPrimaryPressed) return
        val thumb = layout.thumb(size, density) ?: return
        val position = layout.trackPosition(change.position, density)
        val isOnThumb = thumb.contains(position)
        if (!isOnThumb && !isMouse) return
        change.consume()
        isOwned = true
        bar.reveal()
        if (!isOnThumb) return page(thumb, position)
        grab = position - thumb.start
        bar.isDragged = true
    }

    private fun onMove(event: PointerEvent, change: PointerInputChange, size: Size) {
        bar.reveal()
        if (bar.isDragged) return drag(change, size)
        if (isOwned) return change.consume()
        bar.isHovered = layout.isInStrip(change.position, size, density)
    }

    private fun onRelease(event: PointerEvent, change: PointerInputChange, size: Size) {
        if (!isOwned) return
        change.consume()
        isOwned = false
        bar.isDragged = false
        bar.isHovered = layout.isInStrip(change.position, size, density)
        bar.reveal()
    }

    private fun onExit(event: PointerEvent, change: PointerInputChange, size: Size) {
        if (bar.isDragged) return
        bar.isHovered = false
        bar.reveal()
    }

    private fun drag(change: PointerInputChange, size: Size) {
        change.consume()
        val thumb = layout.thumb(size, density) ?: return
        scrollTo(thumb.offsetAt(layout.trackPosition(change.position, density) - grab))
    }

    /** One page toward the click: forward below (or after) the thumb, unless the layout is reversed. */
    private fun page(thumb: Thumb, position: Float) {
        val adapter = layout.adapter
        val isAfter = position > thumb.start
        val direction = (1f.takeIf { isAfter } ?: -1f) * ((-1f).takeIf { layout.isFlipped } ?: 1f)
        val target = adapter.scrollOffset + direction * adapter.viewportSize * PAGE_SHARE
        scrollTo(target.coerceIn(0f, adapter.maxScrollOffset))
    }

    private fun scrollTo(offset: Float) {
        scrollJob?.cancel()
        scrollJob = scope.launch { layout.adapter.scrollTo(offset) }
    }
}
