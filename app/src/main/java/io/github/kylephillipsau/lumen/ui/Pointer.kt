package io.github.kylephillipsau.lumen.ui

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Whether the mouse or the keys were used last.
 *
 * Compose repeats hover events when content moves under a resting cursor.
 * Only the activity and the menu set this, from real input, so a parked cursor
 * cannot take focus back from the remote.
 */
internal object InputMode {
    var pointer by mutableStateOf(false)

    fun onMotion(event: MotionEvent) {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_SCROLL,
            MotionEvent.ACTION_DOWN,
            -> pointer = true
        }
    }

    fun onKey(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN && !KeyEvent.isModifierKey(event.keyCode)) {
            pointer = false
        }
    }
}

/**
 * Mouse support for tv-material surfaces, which only handle keys: hover takes
 * focus, a click opens, and a right click or a held click is the long press.
 *
 * Other pointer types are ignored, because a remote with a touchpad can send a
 * touch along with its select key.
 */
@Composable
internal fun Modifier.mouseClickable(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val requester = remember { FocusRequester() }
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    return this
        .focusRequester(requester)
        .pointerInput(requester) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val hover = event.type == PointerEventType.Enter || event.type == PointerEventType.Move
                    val mouse = event.changes.any { it.type == PointerType.Mouse }
                    if (hover && mouse && InputMode.pointer) requester.focusExactly()
                }
            }
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                if (down.type != PointerType.Mouse) return@awaitEachGesture
                val secondary = currentEvent.buttons.isSecondaryPressed
                down.consume()
                requester.focusExactly()
                val up = try {
                    if (secondary || longClick == null) {
                        waitForUpOrCancellation()
                    } else {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    longClick?.invoke()
                    // Swallow the rest of the press, so its release does nothing.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    null
                }
                if (up != null) {
                    up.consume()
                    if (secondary) longClick?.invoke() else click()
                }
            }
        }
}

/**
 * Entering a `focusRestorer` row sends focus to the card it saved. Once focus
 * is inside the row, a second request reaches the card under the cursor.
 */
private fun FocusRequester.focusExactly() {
    repeat(2) { runCatching { requestFocus() } }
}

/** Shift and the wheel scroll a horizontal row. The wheel alone scrolls the page. */
@Composable
internal fun Modifier.wheelScrollsRow(state: ScrollableState): Modifier {
    val scope = rememberCoroutineScope()
    return pointerInput(state) {
        val step = 64.dp.toPx()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                val change = event.changes.firstOrNull() ?: continue
                val delta = change.scrollDelta
                if (!event.keyboardModifiers.isShiftPressed) continue
                if (change.isConsumed || delta.x != 0f || delta.y == 0f) continue
                change.consume()
                scope.launch { state.scrollBy(delta.y * step) }
            }
        }
    }
}

/**
 * Keeps lists still while the mouse moves focus. Otherwise the list scrolls to
 * the hovered card, which puts another card under the cursor, and so on.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class KeysOnlyBringIntoViewSpec(private val keys: BringIntoViewSpec) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (InputMode.pointer) 0f else keys.calculateScrollDistance(offset, size, containerSize)
}
