package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun FocusRequester.focusWhenReady(frames: Int = 4) {
    repeat(frames) {
        val focused = runCatching { requestFocus() }.getOrDefault(false)
        if (focused) return
        withFrameNanos { }
    }
}

/**
 * Waits for the row to be drawn, then scrolls only if the card is off screen. Scrolling a row
 * that isn't drawn yet can wait forever when a second request replaces the first.
 */
internal suspend fun LazyListState.bringItemIntoView(index: Int) {
    val visible = withTimeoutOrNull(800) {
        snapshotFlow { layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
    } ?: return
    if (visible.none { it.index == index }) runCatching { scrollToItem(index) }
}

internal suspend fun LazyGridState.scrollToStart() {
    val count = withTimeoutOrNull(800) {
        snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    } ?: return
    if (count > 0) runCatching { scrollToItem(0) }
}
