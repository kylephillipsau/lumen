package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Text

internal data class MenuEntry(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
internal fun ActionMenu(
    title: String,
    entries: List<MenuEntry>,
    onDismiss: () -> Unit,
) {
    val firstEnabled = entries.indexOfFirst { it.enabled }.coerceAtLeast(0)
    val firstFocus = remember { FocusRequester() }
    // The long press is still held when this opens, and its repeats and release arrive
    // here. They would click the row that just took focus, so wait for a new press.
    // Asking the activity whether the key is up doesn't work: Android sends it a made-up
    // release as soon as this window takes focus.
    var pressedHere by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // The window's own outside-click handling stays off, so only a real
        // mouse press beside the menu closes it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Move) InputMode.pointer = true
                        }
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (down.type == PointerType.Mouse && waitForUpOrCancellation() != null) dismiss()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(340.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LumenColors.Raised)
                    // Clicks on the title or the padding are not outside clicks.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(vertical = 8.dp)
                    .onPreviewKeyEvent { event ->
                        InputMode.onKey(event.nativeKeyEvent)
                        if (!event.isSelect()) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                            pressedHere = true
                        }
                        !pressedHere
                    },
            ) {
                Text(
                    text = title,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    color = LumenColors.Ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                entries.forEachIndexed { index, entry ->
                    val modifier = if (index == firstEnabled) {
                        Modifier.focusRequester(firstFocus)
                    } else {
                        Modifier
                    }
                    val choose = {
                        entry.onClick()
                        onDismiss()
                    }
                    ListItem(
                        selected = false,
                        onClick = choose,
                        enabled = entry.enabled,
                        headlineContent = {
                            Text(
                                text = entry.label,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = modifier
                            .fillMaxWidth()
                            .mouseClickable(enabled = entry.enabled, onClick = choose),
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            contentColor = LumenColors.Ink,
                            focusedContainerColor = LumenColors.Amber,
                            focusedContentColor = LumenColors.AmberDeep,
                        ),
                    )
                }
            }
        }
        LaunchedEffect(firstEnabled) {
            firstFocus.focusWhenReady()
        }
    }
}

// Compare native codes. Key.keyCode is packed differently and never equals a KEYCODE constant.
private fun KeyEvent.isSelect(): Boolean = when (nativeKeyEvent.keyCode) {
    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
    android.view.KeyEvent.KEYCODE_ENTER,
    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
    android.view.KeyEvent.KEYCODE_SPACE,
    android.view.KeyEvent.KEYCODE_BUTTON_A,
    -> true
    else -> false
}
