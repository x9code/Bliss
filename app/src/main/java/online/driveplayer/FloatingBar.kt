// Layout and selection motion adapted from BitChord FloatingBottomBar.kt.
// GPL-3.0. See THIRD_PARTY.md for the revision and credits.
package online.driveplayer

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import kotlin.math.abs
import kotlin.math.roundToInt

internal val supportsBarBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
internal fun FrostedBar(page: GraphicsLayer, content: @Composable () -> Unit) {
    val accent = Accent
    Box(Modifier.fillMaxWidth().clip(CircleShape).border(.5.dp, White.copy(.16f), CircleShape)) {
        if (supportsBarBlur) {
            var origin by remember { mutableStateOf(Offset.Zero) }
            // Only blur the portion under this bar, at quarter resolution.
            Spacer(Modifier.matchParentSize().onGloballyPositioned { origin = it.positionInRoot() }
                .backdropBlur(20.dp).drawBehind {
                    drawRect(Ink)
                    withTransform({
                        scale(.25f, .25f, Offset.Zero)
                        translate(-origin.x, -origin.y)
                    }) { drawLayer(page) }
                })
        }
        val tint = if (supportsBarBlur) .55f else .88f
        Spacer(Modifier.matchParentSize().background(Card.copy(tint))
            .background(Brush.verticalGradient(listOf(White.copy(.075f), accent.copy(.035f), Color.Black.copy(.09f)))))
        content()
    }
}

private val tabMotion = spring<Float>(dampingRatio = .72f, stiffness = 320f)
private val tabs = listOf("Home" to Glyph.Home, "Library" to Glyph.LibraryMusic, "Search" to Glyph.Search)

@Composable
internal fun Dock(route: String, nav: NavHostController) {
    val selected = tabs.indexOfFirst { it.first == route }.coerceAtLeast(0)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val select: (Int) -> Unit = { index ->
        nav.navigate(tabs[index].first) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
        val gap = 6.dp
        val step = (maxWidth + gap) / tabs.size
        var drag by remember(selected) { mutableFloatStateOf(0f) }
        val target = (selected + drag).coerceIn(0f, tabs.lastIndex.toFloat())
        val position by animateFloatAsState(target, tabMotion, label = "Floating tab")
        val accent = Accent
        // Draw the selection behind the row without remeasuring its labels.
        Row(Modifier.fillMaxWidth().selectableGroup().pointerInput(selected, step, direction) {
            detectHorizontalDragGestures(
                onDragCancel = { drag = 0f },
                onDragEnd = {
                    val index = (selected + drag).roundToInt().coerceIn(tabs.indices)
                    drag = 0f
                    if (index != selected) select(index)
                }
            ) { change, dx ->
                change.consume()
                drag = (drag + direction * dx / step.toPx())
                    .coerceIn(-selected.toFloat(), (tabs.lastIndex - selected).toFloat())
            }
        }.drawBehind {
            val width = (step - gap).toPx()
            val stretch = .16f * abs(target - position).coerceAtMost(1f)
            val x = if (direction > 0f) position else tabs.lastIndex - position
            val height = size.height * (1f - stretch * .5f)
            drawRoundRect(accent.copy(.17f),
                topLeft = Offset(x * step.toPx() - width * stretch / 2, (size.height - height) / 2),
                size = androidx.compose.ui.geometry.Size(width * (1f + stretch), height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(height / 2))
        }, horizontalArrangement = Arrangement.spacedBy(gap)) {
            tabs.forEachIndexed { index, (title, icon) ->
                val active = index == selected
                val color by animateColorAsState(if (active) accent else White.copy(.78f),
                    tween(200), label = "Tab tint")
                val scale by animateFloatAsState(if (active) 1.08f else 1f, tabMotion, label = "Tab icon")
                Column(Modifier.weight(1f).clip(CircleShape)
                    .selectable(selected = active, role = Role.Tab, onClick = { select(index) })
                    .padding(vertical = 6.5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, Modifier.size(28.dp).graphicsLayer { scaleX = scale; scaleY = scale }, color)
                    Spacer(Modifier.height(1.dp))
                    Text(title, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = .5.sp,
                        fontWeight = FontWeight.Medium, color = color, maxLines = 1)
                }
            }
        }
    }
}
