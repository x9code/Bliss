package online.driveplayer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import online.driveplayer.lyrics.*
import kotlinx.coroutines.delay

// BitChord Android's default (non-legacy) weight map and tracking.
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val display = FontFamily(
    listOf(FontWeight.W600, FontWeight.W700, FontWeight.W800).map { weight ->
        Font(R.font.inter, weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)
private val lyricTypography = Typography(
    headlineLarge = TextStyle(fontFamily = display, fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-.4).sp),
    headlineMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-.25).sp),
    titleMedium = TextStyle(fontFamily = display, fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = .05.sp)
)

@Composable
fun LyricPreview(m: PlayerModel, track: Song) {
    MaterialTheme(typography = lyricTypography) {
        CurrentLyricStrip(
            lines = m.lines.orEmpty(), trackKey = track.id,
            playhead = rememberLyricPlayhead(m), isPlaying = m.advancing,
            durationMs = m.duration, lyricsUnavailable = m.lines?.isEmpty() == true,
            loadingText = "Looking for lyrics…", onClick = { m.panel = 1 }
        )
    }
}

@Composable
fun Lyrics(m: PlayerModel, track: Song, controls: Boolean, setControls: (Boolean) -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        val wasOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = wasOn }
    }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(track.id, controls, interaction, m.advancing, m.offsetDialog) {
        if (controls && m.advancing && !m.offsetDialog) {
            delay(5000)
            setControls(false)
        }
    }
    when {
        !m.lyricsEnabled -> Empty("Enable synced lyrics in Settings to look up this song.")
        m.lyricsError -> TextButton({ m.loadLyrics() }) { Text("Couldn't load lyrics · Retry") }
        else -> MaterialTheme(typography = lyricTypography) {
            key(track.id) {
                LyricsPanel(
                    lines = m.lines.orEmpty(), trackKey = track.id, playhead = rememberLyricPlayhead(m),
                    looking = m.lines == null, isPlaying = m.advancing, active = m.expanded,
                    onSeekToLine = { time ->
                        interaction++
                        m.player?.seekTo(adjustedLyricsSeekTarget(time, m.lyricsOffset))
                    },
                    controlsOpen = controls,
                    onRevealControls = { interaction++; setControls(true) },
                    onHideControls = { setControls(false) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun LyricOffsetDialog(m: PlayerModel) {
    fun change(ms: Int) {
        m.lyricsOffset = ms.coerceIn(-10000, 10000)
        m.app.prefs.edit().putInt("lyricsOffset", m.lyricsOffset).apply()
    }
    AlertDialog(onDismissRequest = { m.offsetDialog = false }, title = { Text("Lyrics timing") },
        text = {
            Column {
                Text(when {
                    m.lyricsOffset < 0 -> "${-m.lyricsOffset} ms earlier"
                    m.lyricsOffset > 0 -> "${m.lyricsOffset} ms later"
                    else -> "Original timing"
                })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ change(m.lyricsOffset - 100) }) { Text("−100 ms") }
                    TextButton({ change(m.lyricsOffset + 100) }) { Text("+100 ms") }
                }
                Text("Applies to all songs.", color = Muted)
            }
        },
        dismissButton = { TextButton({ change(0) }) { Text("Reset") } },
        confirmButton = { TextButton({ m.offsetDialog = false }) { Text("Done") } })
}
