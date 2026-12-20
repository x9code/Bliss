package online.driveplayer

import android.hardware.display.DisplayManager
import android.view.Window
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

enum class PlayerTheme(val accent: Color, val header: Color) {
    Rose(Color(0xFFFF6387), Color(0xFF422430)),
    Ocean(Color(0xFF84BCFF), Color(0xFF182F52)),
    Mint(Color(0xFF76E2BD), Color(0xFF123B36))
}

internal data class DisplayRates(val current: Int = 0, val options: Map<Int, Float> = emptyMap())

// Keep the exact hardware frequency (e.g. 119.88) behind each rounded label.
internal fun rateOptions(rates: List<Float>) =
    rates.filter { it.isFinite() && it >= 59f }.associateBy { it.roundToInt() }.toSortedMap()

@Composable
internal fun rememberDisplayRates(window: Window, requested: Int): State<DisplayRates> {
    val view = LocalView.current
    val result = remember { mutableStateOf(DisplayRates()) }
    DisposableEffect(view, window, requested) {
        val manager = view.context.getSystemService(DisplayManager::class.java)
        fun update() {
            val screen = view.display ?: return
            val mode = screen.mode
            val rates = rateOptions(screen.supportedModes.filter {
                it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight
            }.map { it.refreshRate })
            result.value = DisplayRates(screen.refreshRate.roundToInt(), rates)
            val preference = rates[requested] ?: 0f
            val attrs = window.attributes
            if (attrs.preferredRefreshRate != preference) {
                attrs.preferredRefreshRate = preference
                window.attributes = attrs
            }
        }
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = Unit
            override fun onDisplayChanged(id: Int) {
                if (view.display?.displayId == id) update()
            }
        }
        manager.registerDisplayListener(listener, null)
        update()
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    return result
}

@Composable
internal fun SettingsPage(display: DisplayRates) {
    val m = vm
    var choosing by rememberSaveable { mutableStateOf(false) }
    var stats by rememberSaveable { mutableStateOf(false) }
    val rate = m.refreshHz.takeIf { it in display.options } ?: 0
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, Ink), endY =
        with(androidx.compose.ui.platform.LocalDensity.current) { 300.dp.toPx() })).statusBarsPadding()) {
        Header("Settings", back = true)
        val scroll = rememberScrollState()
        Column(Modifier.topFade(scroll).verticalScroll(scroll).padding(bottomSpace()).padding(horizontal = 18.dp)) {
            Setting(Glyph.AccountCircle, "Profile", m.lib.user.ifBlank { "Sign in or create an account" },
                Modifier.clip(RoundedCornerShape(21.dp)).background(Card).clickable { m.profile = true }) {
                Icon(Glyph.ChevronRight, null, tint = Muted)
            }
            Group("Display") {
                Label("Theme", 16, modifier = Modifier.padding(start = 16.dp, top = 16.dp), bold = true)
                Row(Modifier.fillMaxWidth().selectableGroup().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerTheme.entries.forEach { theme ->
                        val selected = !m.dynamicTheme && m.theme == theme
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(theme.header)
                            .then(if (selected) Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(15.dp)) else Modifier)
                            .selectable(selected, role = Role.RadioButton) { m.chooseTheme(theme) }
                            .padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(25.dp).background(theme.accent, CircleShape), contentAlignment = Alignment.Center) {
                                if (selected) Icon(Glyph.Check, null, Modifier.size(19.dp), Ink)
                            }
                            Label(theme.name, 14, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                Toggle(Glyph.Palette, "Dynamic theme", "Match colors to the current album cover",
                    m.dynamicTheme, m::changeDynamicTheme)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Glass)
                Setting(Glyph.Speed, "Refresh rate", rateLabel(rate), Modifier.clickable { choosing = true }) {
                    Icon(Glyph.ChevronRight, null, tint = Muted)
                }
            }
            Group("Playback") {
                Toggle(Glyph.OpenInFull, "Open full player", "When you start a song from a list", m.openPlayer, m::changeOpenPlayer)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Glass)
                Toggle(Glyph.Lyrics, "Synced lyrics", "Look up song details on LyricsPlus and LRCLIB", m.lyricsEnabled, m::changeLyrics)
            }
            Group("About") {
                Setting(Glyph.Equalizer, "Stats for nerds", "Audio and display details", Modifier.clickable { stats = !stats }) {
                    Icon(if (stats) Glyph.ExpandLess else Glyph.ExpandMore, if (stats) "Collapse" else "Expand", tint = Muted)
                }
                if (stats) Stats(m, display.current)
            }
        }
    }
    if (choosing) AlertDialog(onDismissRequest = { choosing = false }, title = { Text("Refresh rate") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Label("Higher rates can make swipes smoother and use more battery. Android may limit the actual rate.", 14, Muted, lines = 6)
                Spacer(Modifier.height(12.dp))
                (listOf(0) + display.options.keys).forEach { hz ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(hz == rate, role = Role.RadioButton) {
                        m.chooseRate(hz)
                        choosing = false
                    }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(hz == rate, null)
                        Label(rateLabel(hz), 16, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }, confirmButton = { TextButton({ choosing = false }) { Text("Cancel") } })
}

private fun rateLabel(rate: Int) = if (rate == 0) "Auto" else "$rate Hz · up to $rate FPS"

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Label(title, 15, Accent, Modifier.padding(top = 16.dp, bottom = 9.dp, start = 4.dp), bold = true)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(Card), content = content)
}

@Composable
private fun Setting(icon: ImageVector, title: String, detail: String, modifier: Modifier, end: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(23.dp), Accent)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Label(title, 16, bold = true, lines = 2)
            Label(detail, 13, Muted, Modifier.padding(top = 3.dp), lines = 4)
        }
        end()
    }
}

@Composable
private fun Toggle(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Setting(icon, title, detail, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        Switch(checked, null)
    }
}

@Composable
private fun Stats(m: PlayerModel, hz: Int) {
    val song = m.song
    val buffer by produceState(0L, song?.id, m.player) {
        while (true) {
            value = (m.player?.totalBufferedDuration ?: 0L).coerceAtLeast(0L) / 1000
            delay(1000)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        HorizontalDivider(color = Glass)
        Stat("Display", if (hz > 0) "$hz Hz" else "Unknown")
        Stat("Library", "${m.lib.catalog.tracks.size} songs")
        Stat("Downloads", m.lib.saved.size.toString())
        if (song != null) {
            Stat("Track", song.title)
            Stat("File format", song.format)
            if (song.size > 0) Stat("File size", "%.1f MB".format(song.size / 1e6))
            Stat("Buffered", "$buffer s")
        }
    }
}

@Composable
private fun Stat(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(name, 14, Muted, Modifier.fillMaxWidth(.42f))
        Label(value, 14, lines = 2)
    }
}
