// Adapted from BitChord by Kushagra Singh and contributors, GPL-3.0.
// Upstream 7fea3d11b6e76d142ff78ce36fd24034c820cac0. See THIRD_PARTY.md.
// Modified 2026-12-20 for DrivePlayer's Android media session and lyric sources.
package online.driveplayer.lyrics

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.*

internal val PLAYER_GUTTER = 30.dp

internal fun Modifier.bleedHorizontally(gutter: Dp): Modifier = layout { measurable, constraints ->
    val extra = gutter.roundToPx() * 2
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(
            minWidth = constraints.minWidth + extra,
            maxWidth = constraints.maxWidth + extra,
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    val width = (placeable.width - extra).coerceAtLeast(0)
    layout(width, placeable.height) {
        placeable.place(-(placeable.width - width) / 2, 0)
    }
}
