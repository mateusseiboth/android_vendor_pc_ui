package org.lineageos.pcui.scroll

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What a scrollbar needs from a scrolling container, in pixels along the scroll axis. A lazy list only lays out
 * what is on screen, so its sizes are estimated from the visible lines.
 */
interface ScrollbarAdapter {
    /** How far the content is scrolled from its start. */
    val scrollOffset: Float

    /** The length of all the content; 0 while it is not known yet. */
    val contentSize: Float

    /** The length of the part on screen. */
    val viewportSize: Float

    suspend fun scrollTo(offset: Float)
}

val ScrollbarAdapter.maxScrollOffset: Float get() = (contentSize - viewportSize).coerceAtLeast(0f)

@Composable
fun rememberScrollbarAdapter(state: ScrollState): ScrollbarAdapter = remember(state) { ScrollStateAdapter(state) }

@Composable
fun rememberScrollbarAdapter(state: LazyListState): ScrollbarAdapter = remember(state) { LazyListAdapter(state) }

@Composable
fun rememberScrollbarAdapter(state: LazyGridState): ScrollbarAdapter = remember(state) { LazyGridAdapter(state) }

private class ScrollStateAdapter(private val state: ScrollState) : ScrollbarAdapter {
    override val scrollOffset: Float get() = state.value.toFloat()

    override val viewportSize: Float get() = state.viewportSize.toFloat()

    // maxValue is Int.MAX_VALUE until the first layout.
    override val contentSize: Float
        get() = state.maxValue.takeIf { it < Int.MAX_VALUE }?.let { it + viewportSize } ?: 0f

    override suspend fun scrollTo(offset: Float) {
        state.scrollTo(offset.roundToInt())
    }
}

/** The visible part of a lazy list or grid, by lines: a line is an item of a list or a row of a grid. */
private class Lines(
    val first: Int,
    val firstOffset: Int,
    val count: Int,
    val lineSize: Float,
    val spacing: Int,
    val padding: Int,
    val viewport: Int,
)

private val MAIN_AXIS: Map<Orientation, (IntSize) -> Int> = mapOf(
    Orientation.Vertical to { size -> size.height },
    Orientation.Horizontal to { size -> size.width },
)

/** Sizes from the visible lines; a jump of more than a screen goes to the line it lands on. */
private abstract class LazyLinesAdapter(private val state: ScrollableState) : ScrollbarAdapter {
    abstract fun lines(): Lines?

    abstract suspend fun scrollToLine(line: Int, offset: Int)

    override val scrollOffset: Float
        get() {
            val lines = lines() ?: return 0f
            if (!state.canScrollForward) return maxScrollOffset
            return lines.first * lines.lineSize + lines.firstOffset
        }

    override val contentSize: Float
        get() {
            val lines = lines() ?: return 0f
            return lines.count * lines.lineSize - lines.spacing + lines.padding
        }

    override val viewportSize: Float get() = lines()?.viewport?.toFloat() ?: 0f

    override suspend fun scrollTo(offset: Float) {
        val delta = offset - scrollOffset
        if (abs(delta) < viewportSize) {
            state.scrollBy(delta)
            return
        }
        val lines = lines() ?: return
        val target = offset.coerceIn(0f, maxScrollOffset)
        val line = (target / lines.lineSize).toInt().coerceIn(0, (lines.count - 1).coerceAtLeast(0))
        scrollToLine(line, (target - line * lines.lineSize).roundToInt())
    }
}

private class LazyListAdapter(private val state: LazyListState) : LazyLinesAdapter(state) {
    override fun lines(): Lines? {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return null
        val spacing = info.mainAxisItemSpacing
        return Lines(
            first = state.firstVisibleItemIndex,
            firstOffset = state.firstVisibleItemScrollOffset,
            count = info.totalItemsCount,
            lineSize = visible.sumOf { it.size }.toFloat() / visible.size + spacing,
            spacing = spacing,
            padding = info.beforeContentPadding + info.afterContentPadding,
            viewport = MAIN_AXIS.getValue(info.orientation)(info.viewportSize),
        )
    }

    override suspend fun scrollToLine(line: Int, offset: Int) = state.scrollToItem(line, offset)
}

/** A grid line is a row of a vertical grid or a column of a horizontal one. */
private val GRID_LINE: Map<Orientation, (LazyGridItemInfo) -> Int> = mapOf(
    Orientation.Vertical to { item -> item.row },
    Orientation.Horizontal to { item -> item.column },
)

/** The place of an item inside its line. */
private val GRID_CELL: Map<Orientation, (LazyGridItemInfo) -> Int> = mapOf(
    Orientation.Vertical to { item -> item.column },
    Orientation.Horizontal to { item -> item.row },
)

private class LazyGridAdapter(private val state: LazyGridState) : LazyLinesAdapter(state) {
    private var itemsPerLine = 1

    override fun lines(): Lines? {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return null
        val lineOf = GRID_LINE.getValue(info.orientation)
        val cellOf = GRID_CELL.getValue(info.orientation)
        val mainAxis = MAIN_AXIS.getValue(info.orientation)
        val perLine = (visible.maxOf(cellOf) + 1).coerceAtLeast(1)
        itemsPerLine = perLine
        val lineSizes = visible.groupBy(lineOf).values.map { items -> items.maxOf { mainAxis(it.size) } }
        val spacing = info.mainAxisItemSpacing
        return Lines(
            first = state.firstVisibleItemIndex / perLine,
            firstOffset = state.firstVisibleItemScrollOffset,
            count = (info.totalItemsCount + perLine - 1) / perLine,
            lineSize = lineSizes.average().toFloat() + spacing,
            spacing = spacing,
            padding = info.beforeContentPadding + info.afterContentPadding,
            viewport = mainAxis(info.viewportSize),
        )
    }

    override suspend fun scrollToLine(line: Int, offset: Int) = state.scrollToItem(line * itemsPerLine, offset)
}
