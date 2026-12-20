package online.driveplayer

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import androidx.navigation.NavHostController
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.*
import androidx.compose.ui.graphics.layer.drawLayer
import kotlin.math.pow

val Ink = Color(0xFF0D0D10)
val Card = Color(0xFF202024)
val Muted = Color(0xFFB2AFBA)
val Accent: Color @Composable get() = MaterialTheme.colorScheme.primary
val Glass = Color.White.copy(alpha = .11f)
val White = Color.White
val Glyph = Icons.Rounded
val LocalModel = staticCompositionLocalOf<PlayerModel> { error("Missing player") }
val LocalNav = staticCompositionLocalOf<NavHostController> { error("Missing navigation") }
val vm: PlayerModel @Composable get() = LocalModel.current
val nav: NavHostController @Composable get() = LocalNav.current

fun NavHostController.open(type: String, id: String = "_") {
    navigate("browse/$type/${Uri.encode(id)}") { launchSingleTop = true }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(0), navigationBarStyle = SystemBarStyle.dark(0))
        setContent {
            val model: PlayerModel = viewModel()
            val controller = rememberNavController()
            val display = rememberDisplayRates(window, model.refreshHz)
            val palette = rememberPlayerColors(model)
            MaterialTheme(colorScheme = darkColorScheme(primary = palette.accent, primaryContainer = palette.header,
                onPrimary = Ink, surface = Card,
                background = Ink, onBackground = White, onSurface = White, surfaceContainerHigh = Card)) {
                CompositionLocalProvider(LocalModel provides model, LocalNav provides controller,
                    LocalContentColor provides White) { Bliss(model, controller, display) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun Bliss(m: PlayerModel, n: NavHostController, display: State<DisplayRates>) {
    val notice = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val motion = remember(m) { PlayerMotion(scope, m) }
    LaunchedEffect(Unit) { m.lib.messages.collect { notice.showSnackbar(it) } }
    Box(Modifier.fillMaxSize().background(Ink)) {
        val state by n.currentBackStackEntryAsState()
        val route = state?.destination?.route
        val hasMusic = m.lib.catalog.tracks.isNotEmpty()
        if (hasMusic) {
            // Record the page only, so neither floating surface samples itself.
            val page = rememberGraphicsLayer()
            val content = if (supportsBarBlur) Modifier.drawWithContent {
                page.record { this@drawWithContent.drawContent() }
                drawLayer(page)
            } else Modifier
            NavHost(n, "Home", Modifier.fillMaxSize().then(content), enterTransition = { fadeIn() }, exitTransition = { fadeOut() }) {
                composable("Home") { Home() }
                composable("Settings") { SettingsPage(display.value) }
                composable("Search") { Search() }
                composable("Library") { LibraryPage() }
                composable("browse/{type}/{key}") { entry ->
                    Browse(entry.arguments!!.getString("type")!!, entry.arguments!!.getString("key")!!)
                }
            }
            val tabsVisible = route != "Settings" && !WindowInsets.isImeVisible
            if (m.song != null || tabsVisible) {
                Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 500.dp).fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = 15.dp)))
                    .padding(horizontal = 19.dp).padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.song?.let { song ->
                        FrostedBar(page) {
                            CompositionLocalProvider(LocalMotion provides motion) { MiniPlayer(song) }
                        }
                    }
                    if (tabsVisible) FrostedBar(page) {
                        Dock(if (route?.startsWith("browse/") == true) "Library" else route ?: "Home", n)
                    }
                }
            }
        } else Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.disc), null, Modifier.size(74.dp))
            Spacer(Modifier.height(18.dp))
            Label(stringResource(R.string.app_name), 31, bold = true)
            Spacer(Modifier.height(12.dp))
            if (m.lib.connectionError) {
                Label("Couldn't load your music", 16, Muted)
                Spacer(Modifier.height(14.dp))
                Button(onClick = { m.lib.refresh() }) { Text("Try again") }
            } else {
                Label("Opening your Drive library…", 16, Muted)
                Spacer(Modifier.height(20.dp))
                LinearProgressIndicator(Modifier.width(146.dp))
            }
        }
        m.song?.let { PlayerTransition(m, it, motion) }
        StatusBarFade(motion)
        if (m.offsetDialog) LyricOffsetDialog(m)
        BackHandler(m.expanded) { if (m.panel != 0) m.panel = 0 else m.expanded = false }
        Dialogs()
        SnackbarHost(notice, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
    }
}

@Composable
private fun StatusBarFade(motion: PlayerMotion) {
    // Keep the fade anchored to the status bar while the sheet moves.
    val height = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 48.dp
    val fade = remember {
        Brush.verticalGradient(List(8) { i ->
            Color.Black.copy(alpha = (1f - i / 7f).pow(1.5f))
        })
    }
    Spacer(Modifier.fillMaxWidth().height(height).drawBehind {
        drawRect(fade, alpha = .48f + .36f * motion.fraction)
    })
}

@Composable
fun Label(value: String, size: Int = 15, tint: Color = White, modifier: Modifier = Modifier, bold: Boolean = false, lines: Int = 1) {
    Text(value, modifier, color = tint, fontSize = size.sp, lineHeight = (size * 1.22).sp,
        letterSpacing = (if (size >= 24) -.85 else -.18).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Action(icon: ImageVector, name: String, size: Int = 23, tint: Color = White,
           bg: Color = Color.Transparent, width: Int = 44, onTap: () -> Unit) {
    IconButton(onClick = onTap, modifier = Modifier.size(width.dp).background(bg, CircleShape)) {
        Icon(icon, name, Modifier.size(size.dp), tint)
    }
}

// Blur only a quarter-resolution layer along each axis. The outer layer
// restores the original bounds, so cover sizing and motion stay unchanged.
internal fun Modifier.backdropBlur(radius: Dp) = layout { measurable, constraints ->
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    val child = measurable.measure(Constraints.fixed((w / 4).coerceAtLeast(1), (h / 4).coerceAtLeast(1)))
    layout(w, h) {
        child.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = w.toFloat() / child.width
            scaleY = h.toFloat() / child.height
        }
    }
}.blur(radius / 4f)

@Composable
fun Art(song: Song?, mod: Modifier, radius: Int = 10, circle: Boolean = false, icon: ImageVector = Glyph.MusicNote) {
    val colors = listOf(0xff6c3850, 0xff616b98, 0xff794c3e, 0xff27524e, 0xff594476)
    val tint = Color(colors[(song?.id.hashCode() and Int.MAX_VALUE) % colors.size])
    Box(mod.clip(if (circle) CircleShape else RoundedCornerShape(radius.dp))
        .background(Brush.linearGradient(listOf(tint, Card))), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.fillMaxSize(.39f), White.copy(.55f))
        if (song != null) AsyncImage(song.cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun Header(title: String, back: Boolean = false, extra: @Composable RowScope.() -> Unit = {}) {
    val n = nav
    Row(Modifier.fillMaxWidth().padding(start = if (back) 6.dp else 19.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (back) Action(Glyph.ArrowBackIosNew, "Back", 21) { n.popBackStack() }
        Label(title, if (back) 23 else 33, modifier = Modifier.weight(1f), bold = true)
        extra()
    }
}

@Composable
fun Section(name: String, action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (action == null) Modifier else Modifier.clickable { action() })
        .padding(start = 19.dp, end = 18.dp, top = 22.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(name, 24, modifier = Modifier.weight(1f), bold = true)
        if (action != null) Icon(Glyph.ChevronRight, "Show all", tint = Muted)
    }
}

@Composable
fun Chips(titles: List<String>, selected: String, pick: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(titles) { title ->
            val active = selected == title
            Label(title, 14, if (active) Ink else White, Modifier.clip(CircleShape)
                .background(if (active) White else Glass).clickable { pick(title) }
                .padding(horizontal = 17.dp, vertical = 9.dp), true)
        }
    }
}

@Composable
fun bottomSpace() = PaddingValues(bottom = (if (vm.song == null) 110.dp else 185.dp) +
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())

@Composable
fun SongRow(track: Song, subtitle: String = track.artist, end: (@Composable () -> Unit)? = null, click: () -> Unit) {
    val m = vm
    val active = m.song?.id == track.id
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(start = 19.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            Art(track, Modifier.size(54.dp), 8)
            if (active) Box(Modifier.size(54.dp).background(Color.Black.copy(.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center) { Icon(Glyph.GraphicEq, "Current song") }
        }
        Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
            Label(track.title, 16, if (active) Accent else White, bold = true)
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                m.lib.transfers[track.id]?.let { amount ->
                    CircularProgressIndicator(progress = { amount }, modifier = Modifier.padding(end = 5.dp).size(15.dp), strokeWidth = 2.dp)
                }
                if (track.id in m.lib.saved) Icon(Glyph.OfflinePin, "Downloaded", Modifier.padding(end = 4.dp).size(15.dp), Accent)
                if (track.id in m.lib.favorites) Icon(Glyph.Star, "Favorite", Modifier.padding(end = 4.dp).size(15.dp), Accent)
                Label(subtitle, 14, Muted)
            }
        }
        if (end == null) Action(Glyph.MoreHoriz, "Options for ${track.title}", tint = Muted) { m.options = track }
        else end()
    }
}

fun LazyListScope.songRows(m: PlayerModel, tracks: List<Song>) {
    itemsIndexed(tracks, key = { _, s -> "song" + s.id }) { index, track ->
        SongRow(track) { m.play(tracks, index) }
    }
}
