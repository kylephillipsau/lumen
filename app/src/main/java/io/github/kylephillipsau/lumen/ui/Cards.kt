package io.github.kylephillipsau.lumen.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults

internal val CardCorner = RoundedCornerShape(6.dp)

@Composable
internal fun PosterCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onFocusChange: (Boolean) -> Unit = {},
    aspectRatio: Float = 16f / 9f,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocusChange(focused) }
    val focusModifier = if (focusRequester != null) {
        Modifier.focusRequester(focusRequester)
    } else {
        Modifier
    }
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .then(focusModifier)
            .mouseClickable(onLongClick = onLongClick, onClick = onClick),
        interactionSource = interaction,
        shape = CardDefaults.shape(shape = CardCorner),
        colors = CardDefaults.colors(
            containerColor = LumenColors.Raised,
            focusedContainerColor = LumenColors.Raised,
        ),
        // The library eases this back over 500ms, so the row lags the remote.
        scale = CardDefaults.scale(focusedScale = 1f),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, LumenColors.Ink),
                shape = CardCorner,
            ),
        ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(aspectRatio), content = content)
    }
}
