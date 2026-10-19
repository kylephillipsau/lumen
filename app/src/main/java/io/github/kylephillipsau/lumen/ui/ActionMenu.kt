package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LumenColors.Raised)
                .padding(vertical = 8.dp),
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
                ListItem(
                    selected = false,
                    onClick = {
                        entry.onClick()
                        onDismiss()
                    },
                    enabled = entry.enabled,
                    headlineContent = {
                        Text(
                            text = entry.label,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = modifier.fillMaxWidth(),
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent,
                        contentColor = LumenColors.Ink,
                        focusedContainerColor = LumenColors.Amber,
                        focusedContentColor = LumenColors.AmberDeep,
                    ),
                )
            }
        }
        LaunchedEffect(firstEnabled) {
            firstFocus.focusWhenReady()
        }
    }
}
