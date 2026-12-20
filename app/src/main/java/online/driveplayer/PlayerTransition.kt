// Adapted from BitChord PlayerSheetMotion, PlayerDock and NowPlayingScreen.
// GPL-3.0. See THIRD_PARTY.md. Adapted for a single Compose window on 2026-12-20.
package online.driveplayer

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.*
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val FLING_DP = 400f

internal fun releaseOpen(openFraction: Float, velocityDp: Float) =
    if (abs(velocityDp) >= FLING_DP) velocityDp < 0f else openFraction > .5f

internal fun dockFade(open: Float) = ((open - .15f) / .85f).coerceIn(0f, 1f)

internal fun edgeOpacity(open: Float, edge: Float): Float {
    val x = edge.coerceIn(0f, 1f)
    val smooth = x * x * x * (x * (x * 6f - 15f) + 10f)
    return 1f - open * smooth
}

/** BitChord interpolates in the moving sheet's coordinates, compensating for
 * the distance the sheet travels beyond the thumbnail. In root coordinates
 * its vertical path simplifies to a quadratic with zero slope at the dock. */
internal fun coverFrame(mini: Rect, expanded: Rect, fraction: Float): Rect {
    val t = fraction.coerceIn(0f, 1f)
    if (t == 0f) return mini
    if (t == 1f) return expanded
    val top = mini.top + (expanded.top - mini.top) * t * t
    return Rect(mini.left + (expanded.left - mini.left) * t, top,
        mini.right + (expanded.right - mini.right) * t, top + mini.height + (expanded.height - mini.height) * t)
}

@Stable
internal class PlayerMotion(private val scope: CoroutineScope, private val model: PlayerModel) {
    var miniArt by mutableStateOf(Rect.Zero)
    var panelArt by mutableStateOf(Rect.Zero)
    var panelHost: LayoutCoordinates? = null
    var height = 1f
    var fraction by mutableFloatStateOf(if (model.expanded) 1f else 0f)
        private set
    val onScreen by derivedStateOf { fraction > 0f }
    private var settling: Job? = null
    private var target = model.expanded
    private var holding = false
    private var started = 0L
    private var from = 0f
    private var speed = 0f

    fun sync(open: Boolean) {
        if (open != target) settle(open, speed)
    }

    fun drag(delta: Float) {
        if (!holding) {
            settling?.cancel()
            holding = true
            started = System.nanoTime()
            from = fraction
        }
        fraction = (fraction - delta / height).coerceIn(0f, 1f)
    }

    fun release(velocity: Float, density: Float, cancelled: Boolean) {
        if (!holding) return
        val elapsed = (System.nanoTime() - started) / 1e9f
        val average = if (elapsed > .016f) (from - fraction) * height / elapsed else 0f
        val v = if (abs(average) > abs(velocity)) average else velocity
        val open = if (cancelled) target else releaseOpen(fraction, v / density)
        model.expanded = open
        settle(open, if (cancelled) 0f else v)
    }

    private fun settle(open: Boolean, velocity: Float) {
        target = open
        holding = false
        settling?.cancel()
        val travel = height
        val end = if (open) 0f else travel
        settling = scope.launch {
            animate(
                initialValue = travel * (1f - fraction), targetValue = end, initialVelocity = velocity,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 195f, visibilityThreshold = .5f)
            ) { value, v ->
                speed = v
                fraction = (1f - value / travel).coerceIn(0f, 1f)
            }
            speed = 0f
            fraction = if (open) 1f else 0f
        }
    }
}

internal val LocalMotion = staticCompositionLocalOf<PlayerMotion> { error("Missing player motion") }

/** Track in screen-stable coordinates. The player itself moves with the
 * finger, so accumulating local positions would feed the motion back in. */
internal fun Modifier.playerSwipe(model: PlayerModel, motion: PlayerMotion, mini: Boolean) =
    pointerInput(motion, mini) {
        val tracker = VelocityTracker()
        val threshold = 48.dp.toPx()
        var distance = Offset.Zero
        var vertical = false
        var dragging = false
        detectDragGestures(
            onDragStart = {
                distance = Offset.Zero
                dragging = false
                vertical = false
                tracker.resetTracking()
            },
            onDragCancel = { if (dragging) motion.release(0f, density, true) },
            onDragEnd = {
                if (dragging) {
                    val limit = viewConfiguration.maximumFlingVelocity
                    motion.release(tracker.calculateVelocity().y.coerceIn(-limit, limit), density, false)
                } else if (!vertical && abs(distance.x) > threshold) {
                    if (distance.x < 0f) model.next() else model.previous()
                } else if (!mini && distance.y < -threshold) model.panel = 2
            }
        ) { change, delta ->
            change.consume()
            if (distance == Offset.Zero) vertical = abs(delta.y) > abs(delta.x)
            distance += delta
            tracker.addPosition(change.uptimeMillis, distance)
            if (vertical && !dragging) {
                dragging = if (mini) distance.y < 0f else distance.y > 0f || motion.fraction < 1f
            }
            if (dragging) motion.drag(delta.y)
        }
    }

@Composable
internal fun PlayerTransition(m: PlayerModel, track: Song, motion: PlayerMotion) {
    LaunchedEffect(m.expanded) { motion.sync(m.expanded) }
    Box(Modifier.fillMaxSize().onSizeChanged { motion.height = it.height.coerceAtLeast(1).toFloat() }) {
        val showing = motion.onScreen || m.expanded
        if (showing) {
            Box(Modifier.matchParentSize().drawBehind { drawRect(Color.Black, alpha = .32f * motion.fraction) })
            Box(Modifier.matchParentSize().graphicsLayer {
                translationY = size.height * (1f - motion.fraction)
                alpha = dockFade(motion.fraction)
            }.background(Color(0xff30202a))) {
                AsyncImage(track.cover, null, Modifier.matchParentSize().backdropBlur(45.dp), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Color.Black.copy(if (m.panel == 0) .33f else .73f)))
            }
        }
        // One image stays mounted through both endpoints. It is above the sheet
        // during travel, and behind the overlaid controls once fully open.
        val moving by remember { derivedStateOf { motion.fraction < .68f } }
        PlayerCover(track, m.panel, motion, Modifier.zIndex(if (moving) 2f else 0f))
        if (showing) NowPlaying(track, motion)
    }
}

@Composable
private fun PlayerCover(track: Song, panel: Int, motion: PlayerMotion, modifier: Modifier) {
    val painter = rememberAsyncImagePainter(track.cover, contentScale = ContentScale.Crop)
    Box(modifier.layout { measurable, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val mini = motion.miniArt
        val open = when {
            panel != 0 && !motion.panelArt.isEmpty -> motion.panelArt
            w > h -> Rect(0f, 0f, w * .46f, h.toFloat())
            else -> Rect(0f, 0f, w.toFloat(), (w / .92f).coerceAtMost(h.toFloat()))
        }
        val frame = coverFrame(mini, open, motion.fraction)
        val item = measurable.measure(Constraints.fixed(frame.width.roundToInt().coerceAtLeast(0),
            frame.height.roundToInt().coerceAtLeast(0)))
        layout(w, h) { item.place(frame.left.roundToInt(), frame.top.roundToInt()) }
    }.graphicsLayer {
        val p = motion.fraction
        val corner = if (panel == 0) 12f * (1f - p) else 12f - 2f * p
        shape = RoundedCornerShape(corner.dp)
        clip = true
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithContent {
        drawContent()
        val t = motion.fraction
        if (panel == 0 && t > 0f) {
            // DstIn masks the entire layer. Only the trailing edge should soften.
            val stops = Array(17) { i ->
                val x = i / 16f
                x to White.copy(alpha = edgeOpacity(t, x))
            }
            val edge = if (size.height > size.width * 1.25f) {
                Brush.horizontalGradient(colorStops = stops, startX = size.width * .58f, endX = size.width)
            } else {
                Brush.verticalGradient(colorStops = stops, startY = size.height * .58f, endY = size.height)
            }
            drawRect(edge, blendMode = BlendMode.DstIn)
        }
    }.background(Card)) {
        IconPlaceholder()
        Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun BoxScope.IconPlaceholder() {
    androidx.compose.material3.Icon(Glyph.MusicNote, null,
        Modifier.align(androidx.compose.ui.Alignment.Center).fillMaxSize(.39f), White.copy(.55f))
}
