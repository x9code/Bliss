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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.navigation.NavHostController
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.semantics.*
import androidx.media3.common.Player
import androidx.compose.animation.core.tween
import kotlin.math.abs

@Composable
fun MiniPlayer(song: Song) {
    val motion = LocalMotion.current
    val m = vm
    Box(Modifier.fillMaxWidth().height(56.dp)
        .playerSwipe(m, motion, true).clickable { m.expanded = true }) {
        Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(40.dp).onGloballyPositioned { motion.miniArt = it.boundsInRoot() })
            Column(Modifier.padding(start = 11.dp, end = 6.dp).weight(1f)) {
                Label(song.title, 15, bold = true)
                Label(if (m.failed) "Playback failed · Retry" else song.artist, 13, if (m.failed) Accent else White.copy(.73f))
            }
            PlayButton(false)
            Action(Glyph.FastForward, "Next", 31) { m.next() }
        }
        val progressColor = Accent
        Canvas(Modifier.align(Alignment.BottomStart).padding(horizontal = 26.dp).fillMaxWidth().height(2.dp)) {
            if (m.duration > 0) {
                val progress = (m.position.toFloat() / m.duration).coerceIn(0f, 1f)
                drawRect(progressColor, size = size.copy(width = size.width * progress))
            }
        }
    }
}

@Composable
fun PlayButton(large: Boolean) {
    val m = vm
    Box(contentAlignment = Alignment.Center) {
        if (m.buffering) CircularProgressIndicator(Modifier.size(if (large) 72.dp else 40.dp), color = White.copy(.7f), strokeWidth = 2.dp)
        Action(if (m.failed) Glyph.Refresh else if (m.playing) Glyph.Pause else Glyph.PlayArrow,
            if (m.failed) "Retry" else if (m.playing) "Pause" else "Play",
            if (large) 68 else 34, width = if (large) 78 else 44) { m.toggle() }
    }
}

@Composable
internal fun NowPlaying(track: Song, motion: PlayerMotion) {
    val m = vm
    var controls by remember(m.panel, track.id) { mutableStateOf(true) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 660.dp
        val landscape = maxWidth > maxHeight
        // BitChord centers the transport in a 58 dp gap without a volume
        // slider, then lifts it by half the 9 dp scrubber label offset.
        val spread = ((maxHeight - 660.dp) / 140.dp).coerceIn(0f, 1f)
        val gap = if (compact) 0.dp else 14.dp + 15.dp * spread
        val lift = 4.5.dp * spread
        val bottomGap = if (compact) 0.dp else 12.dp + 6.dp * spread
        val drag = Modifier.playerSwipe(m, motion, false)
        Box(Modifier.fillMaxSize()
            .then(if (m.panel == 0) drag else Modifier)
            .graphicsLayer {
                translationY = size.height * (1f - motion.fraction)
                alpha = dockFade(motion.fraction)
            }) {
        if (m.panel == 0) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = ((motion.fraction - .68f) / .32f).coerceIn(0f, 1f)
            }.background(Brush.verticalGradient(.32f to Color.Transparent,
                .57f to Color.Black.copy(.32f), 1f to Color.Black.copy(.57f))))
        }
        Column(Modifier.fillMaxSize().onGloballyPositioned { motion.panelHost = it }
            .systemBarsPadding().padding(horizontal = if (m.panel == 1) 30.dp else if (landscape) 14.dp else 22.dp)) {
            Box(Modifier.fillMaxWidth().height(if (m.panel == 2 && !compact) 66.dp else 48.dp).then(if (m.panel == 0) Modifier else drag)
                .clickable { if (m.panel != 0) m.panel = 0 else m.expanded = false }, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(40.dp).height(5.dp).background(White.copy(.55f), CircleShape))
                    if (m.panel == 2) {
                        Spacer(Modifier.height(if (compact) 5.dp else 10.dp))
                        Label("Up next", 14, bold = true)
                    }
                }
            }
            if (m.panel == 0) {
                Spacer(Modifier.fillMaxWidth().weight(1f).combinedClickable(onClick = { m.panel = 1 },
                    onDoubleClick = { m.lib.star(track) }, onLongClick = { m.options = track }))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { m.panel = 0 }.padding(vertical = 10.dp)) {
                    Spacer(Modifier.size(53.dp).onGloballyPositioned { child ->
                        val host = motion.panelHost
                        if (host != null && host.isAttached) {
                            motion.panelArt = Rect(host.localPositionOf(child, Offset.Zero), child.size.toSize())
                        }
                    })
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Label(track.title, 18, bold = true)
                        Label(track.artist, 15, White.copy(.65f))
                    }
                    if (m.panel == 1) Action(Glyph.Timer, "Lyrics timing") { m.offsetDialog = true }
                    Action(Glyph.MoreHoriz, "Song options") { m.options = track }
                }
                Box(Modifier.weight(1f)) {
                    if (m.panel == 1) Lyrics(m, track, controls) { controls = it } else Queue()
                }
            }
            AnimatedVisibility(
                visible = m.panel != 1 || controls,
                enter = fadeIn(tween(220)) + expandVertically(tween(340), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(340), shrinkTowards = Alignment.Bottom),
                modifier = Modifier.align(Alignment.End)
            ) {
            Column(Modifier.fillMaxWidth(if (landscape && m.panel == 0) .56f else 1f)) {
                if (m.panel == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 7.dp)) {
                            Label(track.title, if (compact) 21 else 25, bold = true)
                            val n = nav
                            Label(track.artist, if (compact) 18 else 21, White.copy(.72f), Modifier.clickable {
                                m.expanded = false
                                n.open("Artist", track.artists.firstOrNull() ?: track.artist)
                            })
                        }
                        val starred = track.id in m.lib.favorites
                        Action(if (starred) Glyph.Star else Glyph.StarBorder, "Favorite", tint = if (starred) Accent else White,
                            bg = Glass, width = 40) { m.lib.star(track) }
                        Spacer(Modifier.width(9.dp))
                        Action(Glyph.MoreHoriz, "Song options", bg = Glass, width = 40) { m.options = track }
                    }
                    Spacer(Modifier.height(if (compact) 8.dp else 21.dp))
                    when {
                        m.failed -> Label("Unable to play this track · Retry", 16, Accent, Modifier.clickable { m.toggle() })
                        !m.lyricsEnabled || m.lines?.isEmpty() == true ->
                            Label(if (track.format == "FLAC") "Lossless  ·  FLAC" else track.format,
                                16, White.copy(.85f), Modifier.clickable { m.panel = 1 })
                        m.lyricsError -> TextButton({ m.loadLyrics() }) { Text("Retry lyrics") }
                        else -> LyricPreview(m, track)
                    }
                }
                Scrubber()
                Row(Modifier.fillMaxWidth().padding(top = gap - lift, bottom = gap + lift),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    Action(Glyph.FastRewind, "Previous", 54, width = 64) { m.previous() }
                    PlayButton(true)
                    Action(Glyph.FastForward, "Next", 54, width = 64) { m.next() }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = bottomGap),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Action(Glyph.Lyrics, "Lyrics", 25, bg = if (m.panel == 1) Glass else Color.Transparent) { m.panel = if (m.panel == 1) 0 else 1 }
                    Action(Glyph.Shuffle, "Shuffle", tint = if (m.shuffled) Accent else White) { m.shuffle() }
                    Action(Glyph.Bedtime, "Sleep timer", tint = if (m.lib.timerEnd > 0) Accent else White) { m.timer = true }
                    Action(if (m.repeat == Player.REPEAT_MODE_ONE) Glyph.RepeatOne else Glyph.Repeat, "Repeat",
                        tint = if (m.repeat == 0) White else Accent) {
                        m.player?.repeatMode = when (m.repeat) { 0 -> 2; 2 -> 1; else -> 0 }
                    }
                    Action(Glyph.QueueMusic, "Queue", 27, bg = if (m.panel == 2) Glass else Color.Transparent) { m.panel = if (m.panel == 2) 0 else 2 }
                }
            }
            }
        }
        }
    }
}

@Composable
fun Scrubber() {
    val m = vm
    var drag by remember(m.song?.id) { mutableStateOf<Float?>(null) }
    val length = m.duration.coerceAtLeast(1)
    val progress = drag ?: (m.position.toFloat() / length).coerceIn(0f, 1f)
    val ms = (progress * length).toLong()
    val elapsed = remember(ms / 1000) { ms.clock() }
    val remaining = (length - ms).coerceAtLeast(0)
    val timeLeft = remember(remaining / 1000) { "−" + remaining.clock() }
    Box(Modifier.fillMaxWidth().height(31.dp).semantics {
        contentDescription = "Seek"
        progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
        setProgress { m.player?.seekTo((it * length).toLong()); true }
    }.pointerInput(length) {
        detectTapGestures { m.player?.seekTo((it.x / size.width * length).toLong()) }
    }.pointerInput(length) {
        detectDragGestures(onDragEnd = { drag?.let { m.player?.seekTo((it * length).toLong()) }; drag = null },
            onDragCancel = { drag = null }) { change, _ ->
            change.consume()
            drag = (change.position.x / size.width).coerceIn(0f, 1f)
        }
    }, contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(if (drag == null) 7.dp else 13.dp).background(White.copy(.27f), CircleShape)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(White, CircleShape))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Label(elapsed, 13, White.copy(.73f))
        Label(timeLeft, 13, White.copy(.73f))
    }
}

@Composable
fun Queue() {
    val m = vm
    val state = rememberLazyListState()
    LaunchedEffect(m.index) { state.scrollToItem(m.index.coerceAtLeast(0)) }
    LazyColumn(Modifier.topFade(state), state = state) {
        itemsIndexed(m.queue) { i, song ->
            SongRow(song, end = {
                if (i != m.index) Action(Glyph.RemoveCircleOutline, "Remove from queue", tint = Muted) { m.remove(i) }
            }) { m.jump(i) }
        }
    }
}
