package online.driveplayer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*

internal fun Modifier.topFade(state: LazyListState) = topFade {
    if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset else Int.MAX_VALUE
}

internal fun Modifier.topFade(state: ScrollState) = topFade { state.value }

// Mask only the scrolling layer. A fixed header, artwork or theme gradient
// underneath it remains visible, even when the list starts below the status bar.
private fun Modifier.topFade(scrolledPx: () -> Int) = graphicsLayer {
    compositingStrategy = if (scrolledPx() > 0) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithCache {
    val height = minOf(40f * density, size.height * .2f)
    val mask = Brush.verticalGradient(
        0f to Color.Black, .24f to Color.Black.copy(.84f),
        .65f to Color.Black.copy(.26f), 1f to Color.Transparent,
        endY = height
    )
    onDrawWithContent {
        drawContent()
        val offset = scrolledPx()
        if (offset > 0 && height > 0f) {
            drawRect(mask, size = Size(size.width, height),
                alpha = (offset / (height * .45f)).coerceAtMost(1f), blendMode = BlendMode.DstOut)
        }
    }
}
