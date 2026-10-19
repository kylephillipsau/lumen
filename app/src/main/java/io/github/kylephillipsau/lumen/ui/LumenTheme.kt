package io.github.kylephillipsau.lumen.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

internal object LumenColors {
    val Background = Color(0xFF08080B)
    val Raised = Color(0xFF141418)
    val Ink = Color(0xFFF4F1EA)
    val InkMuted = Color(0xFFC8C4BC)
    val InkDim = Color(0xFF8E8A84)
    val Amber = Color(0xFFF2B65A)
    val AmberDeep = Color(0xFF1A1206)
    val Glow = Color(0xFF241C14)
}

@Composable
internal fun LumenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = LumenColors.Background,
            surface = LumenColors.Raised,
            onSurface = LumenColors.Ink,
            primary = LumenColors.Amber,
            onPrimary = LumenColors.AmberDeep,
        ),
        content = content,
    )
}
