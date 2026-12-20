// Adapted from BitChord by Kushagra Singh and contributors, GPL-3.0.
// Upstream 7fea3d11b6e76d142ff78ce36fd24034c820cac0. See THIRD_PARTY.md.
// Modified 2026-12-20 for DrivePlayer's Android media session and lyric sources.
package online.driveplayer.lyrics

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate

internal const val supportsLyricStripMarquee = true

internal fun DrawScope.clipShiftedDown(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    dy: Float,
    block: DrawScope.() -> Unit,
) {
    clipRect(left = left, top = top, right = right, bottom = bottom) {
        translate(top = dy) { block() }
    }
}
