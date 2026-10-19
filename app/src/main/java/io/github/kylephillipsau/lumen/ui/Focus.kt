package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal suspend fun FocusRequester.focusWhenReady() {
    repeat(4) {
        val focused = runCatching { requestFocus() }.getOrDefault(false)
        if (focused) return
        withFrameNanos { }
    }
}

internal suspend fun LazyListState.scrollToStart() {
    val count = withTimeoutOrNull(800) {
        snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    } ?: return
    if (count > 0) runCatching { scrollToItem(0) }
}

internal suspend fun LazyGridState.scrollToStart() {
    val count = withTimeoutOrNull(800) {
        snapshotFlow { layoutInfo.totalItemsCount }.first { it > 0 }
    } ?: return
    if (count > 0) runCatching { scrollToItem(0) }
}
