package io.github.kylephillipsau.lumen.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale

internal data class PxSize(val width: Int, val height: Int)

/**
 * Same request the card and the hero display. Prefetch uses it too, so a
 * Left/Right press hits the memory cache instead of decoding again.
 * Crossfade stays off: Coil's fade draws the first frame at alpha 0, and on
 * this device that frame never advances, which leaves the art blank.
 */
internal fun artworkRequest(context: Context, data: Any, size: PxSize): ImageRequest =
    ImageRequest.Builder(context)
        .data(data)
        .size(size.width, size.height)
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .build()

internal fun prefetchArtwork(context: Context, data: Any, size: PxSize) {
    SingletonImageLoader.get(context).enqueue(artworkRequest(context, data, size))
}

@Composable
internal fun rememberPxSize(width: Dp, height: Dp): PxSize {
    val density = LocalDensity.current
    return remember(width, height, density) {
        PxSize(
            width = with(density) { width.roundToPx() }.coerceAtLeast(1),
            height = with(density) { height.roundToPx() }.coerceAtLeast(1),
        )
    }
}

@Composable
internal fun Artwork(
    data: Any?,
    size: PxSize,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    alpha: Float = 1f,
    contentScale: ContentScale = ContentScale.Crop,
) {
    if (data == null) return
    val context = LocalContext.current
    val request = remember(context, data, size) { artworkRequest(context, data, size) }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        alpha = alpha,
        modifier = modifier,
    )
}
