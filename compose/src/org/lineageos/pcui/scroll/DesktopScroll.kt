package org.lineageos.pcui.scroll

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/*
 * The scroll modifiers our apps use: the Compose one plus a mouse drag that scrolls (mouseDragScroll) and a
 * scrollbar (scrollbar). Use these in place of verticalScroll and horizontalScroll, and put desktopScroll in a
 * lazy list's or grid's modifier with the state the list uses.
 */

/** [verticalScroll] that a mouse can drag, with a scrollbar. */
@Composable
fun Modifier.desktopVerticalScroll(state: ScrollState, enabled: Boolean = true, reverseScrolling: Boolean = false): Modifier =
    scrollbar(rememberScrollbarAdapter(state), Orientation.Vertical, reverseScrolling)
        .mouseDragScroll(state, Orientation.Vertical, enabled, reverseScrolling)
        .verticalScroll(state, enabled, reverseScrolling = reverseScrolling)

/** [horizontalScroll] that a mouse can drag, with a scrollbar along the bottom. */
@Composable
fun Modifier.desktopHorizontalScroll(state: ScrollState, enabled: Boolean = true, reverseScrolling: Boolean = false): Modifier =
    scrollbar(rememberScrollbarAdapter(state), Orientation.Horizontal, reverseScrolling)
        .mouseDragScroll(state, Orientation.Horizontal, enabled, reverseScrolling)
        .horizontalScroll(state, enabled, reverseScrolling = reverseScrolling)

/** For a LazyColumn (or a LazyRow with [Orientation.Horizontal]) that uses [state]. */
@Composable
fun Modifier.desktopScroll(state: LazyListState, orientation: Orientation = Orientation.Vertical, reverseLayout: Boolean = false): Modifier =
    scrollbar(rememberScrollbarAdapter(state), orientation, reverseLayout)
        .mouseDragScroll(state, orientation, reverseScrolling = reverseLayout)

/** For a LazyVerticalGrid (or a LazyHorizontalGrid with [Orientation.Horizontal]) that uses [state]. */
@Composable
fun Modifier.desktopScroll(state: LazyGridState, orientation: Orientation = Orientation.Vertical, reverseLayout: Boolean = false): Modifier =
    scrollbar(rememberScrollbarAdapter(state), orientation, reverseLayout)
        .mouseDragScroll(state, orientation, reverseScrolling = reverseLayout)
