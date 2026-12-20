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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import androidx.navigation.NavHostController
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dialogs() {
    val m = vm
    val n = nav
    val lib = m.lib
    m.options?.let { song ->
        ModalBottomSheet(onDismissRequest = { m.options = null }, containerColor = Card,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            val scroll = rememberScrollState()
            Column(Modifier.topFade(scroll).verticalScroll(scroll).padding(bottom = 16.dp)) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(song, Modifier.size(64.dp))
                    Column(Modifier.padding(start = 14.dp)) {
                        Label(song.title, 19, bold = true)
                        Label(song.artist, 15, Muted)
                        Label(listOf(song.format, song.duration.clock(), "${song.size / 1048576} MB").joinToString("  ·  "), 13, Muted)
                    }
                }
                HorizontalDivider(Modifier.padding(14.dp), color = Glass)
                val starred = song.id in lib.favorites
                Option(if (starred) Glyph.Star else Glyph.StarBorder, if (starred) "Remove from favorites" else "Add to favorites") {
                    lib.star(song); m.options = null
                }
                Option(Glyph.PlaylistAdd, "Add to playlist") { m.options = null; m.addToList = song }
                Option(Glyph.PlaylistPlay, "Play next") { m.enqueue(song, true); m.options = null }
                Option(Glyph.QueueMusic, "Add to queue") { m.enqueue(song, false); m.options = null }
                val saved = song.id in lib.saved
                val progress = lib.transfers[song.id]
                Option(if (saved) Glyph.OfflinePin else Glyph.Download, when {
                    saved -> "Remove download"
                    progress != null -> "Cancel download  ·  ${(progress * 100).toInt()}%"
                    else -> "Download"
                }) { lib.offline(song); m.options = null }
                if (song.album.isNotEmpty()) Option(Glyph.Album, "Go to album") {
                    m.options = null; m.expanded = false; m.panel = 0; n.open("Album", song.albumKey)
                }
                song.artists.take(4).forEach { artist ->
                    Option(Glyph.Person, artist) { m.options = null; m.expanded = false; m.panel = 0; n.open("Artist", artist) }
                }
            }
        }
    }
    if (m.addToList != null && !m.newList) {
        val song = m.addToList!!
        ModalBottomSheet(onDismissRequest = { m.addToList = null }, containerColor = Card) {
            Label("Add to playlist", 24, modifier = Modifier.padding(horizontal = 19.dp), bold = true)
            val scroll = rememberLazyListState()
            LazyColumn(Modifier.padding(vertical = 16.dp).topFade(scroll), state = scroll) {
                item { Option(Glyph.Add, "New playlist") { m.newList = true } }
                items(lib.lists) { list ->
                    val exists = song.id in list.ids
                    Option(if (exists) Glyph.Check else Glyph.PlaylistAdd, list.name) {
                        if (!exists) lib.add(list.id, song)
                        m.addToList = null
                    }
                }
            }
        }
    }
    if (m.newList) {
        var title by remember { mutableStateOf("") }
        val close = { m.newList = false; m.addToList = null }
        AlertDialog(onDismissRequest = close, title = { Text("New playlist") }, text = {
            OutlinedTextField(title, { title = it.take(120) }, label = { Text("Name") }, singleLine = true)
        }, confirmButton = {
            TextButton({ lib.create(title.trim(), m.addToList); close() }, enabled = title.isNotBlank()) { Text("Create") }
        }, dismissButton = { TextButton(close) { Text("Cancel") } })
    }
    if (m.timer) {
        ModalBottomSheet(onDismissRequest = { m.timer = false }, containerColor = Card) {
            Label("Sleep timer", 24, modifier = Modifier.padding(horizontal = 19.dp), bold = true)
            val remaining = (lib.timerEnd - System.currentTimeMillis()) / 60000
            if (lib.timerEnd > 0) Option(Glyph.Close, "Cancel timer · ${remaining + 1} min left") { lib.timerEnd = 0; m.timer = false }
            listOf(10, 15, 30, 45, 60).forEach { minutes ->
                Option(Glyph.Bedtime, "$minutes minutes") { lib.timerEnd = System.currentTimeMillis() + minutes * 60000L; m.timer = false }
            }
        }
    }
    if (m.profile) Profile()
}

@Composable
fun Option(icon: ImageVector, label: String, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 21.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), White.copy(.84f))
        Label(label, 17, modifier = Modifier.padding(start = 15.dp))
    }
}

@Composable
fun Profile() {
    val m = vm
    val lib = m.lib
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    Dialog(onDismissRequest = { if (!busy) m.profile = false }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Card)
            .topFade(scroll).verticalScroll(scroll).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(lib.user.ifEmpty { if (register) "Create account" else "Sign in" }, 25, modifier = Modifier.weight(1f), bold = true)
                Action(Glyph.Close, "Close") { if (!busy) m.profile = false }
            }
            if (lib.user.isEmpty()) {
                Label("Sync favorites, playlists and recent plays with your DrivePlayer account. Guest saves stay on this device.",
                    14, Muted, Modifier.padding(vertical = 10.dp), lines = 5)
                OutlinedTextField(name, { name = it }, label = { Text("Username") }, singleLine = true)
                OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (error.isNotBlank()) Label(error, 14, Accent, Modifier.padding(top = 7.dp), lines = 3)
                Button({
                    busy = true
                    error = ""
                    scope.launch {
                        try {
                            lib.signIn(name, pass, register)
                            pass = ""
                            m.profile = false
                        } catch (e: Exception) { error = (e as? ApiError)?.message ?: "Can't reach the music server. Try again." }
                        finally { busy = false }
                    }
                }, Modifier.fillMaxWidth().padding(top = 13.dp), enabled = !busy && name.isNotBlank() && pass.isNotEmpty()) {
                    Text(if (busy) "Connecting…" else if (register) "Create account" else "Sign in")
                }
                TextButton({ register = !register; error = "" }, enabled = !busy) { Text(if (register) "Use existing account" else "Create account") }
            } else {
                Label("${lib.favorites.size} favorites  ·  ${lib.lists.size} playlists", 15, Muted)
                TextButton({ lib.signOut(); m.profile = false }) { Text("Sign out") }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Glass)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Synced lyrics", 16, modifier = Modifier.weight(1f))
                Switch(m.lyricsEnabled, m::changeLyrics)
            }
            Label("Look up title, artist, album and duration on LyricsPlus, with LRCLIB as a fallback.", 13, Muted, lines = 3)
        }
    }
}
