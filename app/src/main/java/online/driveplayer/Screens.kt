package online.driveplayer

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction

@Composable
fun Home() {
    val m = vm
    val n = nav
    val lib = m.lib
    val catalog = lib.catalog
    var filter by rememberSaveable { mutableStateOf("All") }
    val roots = catalog.children[catalog.root].orEmpty()
    val folder = roots.find { it.name == filter }
    val shelf = key(catalog, folder) {
        if (folder == null) catalog.home else produceState<HomeShelf?>(null) {
            value = withContext(Dispatchers.Default) {
                catalog.homeShelf(catalog.under(folder.id).sortedByDescending { it.date })
            }
        }.value
    }
    // Freeze the grid while browsing so starting a track never moves the next target.
    val dial = remember(shelf, lib.user) { shelf?.dial(lib.recent).orEmpty() }
    val history = remember(shelf, lib.recent) { shelf?.history(lib.recent).orEmpty() }
    val scroll = rememberLazyListState()
    val pool = shelf?.pool.orEmpty()
    val mixes = shelf?.mixes.orEmpty()
    val albums = shelf?.albums.orEmpty()
    val artists = shelf?.artists.orEmpty()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(360.dp).background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, Ink))))
        LazyColumn(Modifier.statusBarsPadding().topFade(scroll), state = scroll, contentPadding = bottomSpace()) {
            item {
                Row(Modifier.padding(start = 18.dp, top = 15.dp, end = 13.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.disc), null, Modifier.size(33.dp))
                    Label(stringResource(R.string.app_name), 28, modifier = Modifier.weight(1f).padding(start = 9.dp), bold = true)
                    Action(Glyph.Settings, "Settings") { n.navigate("Settings") }
                }
                Chips(listOf("All") + roots.map { it.name }, filter) { filter = it }
                if (lib.connectionError) Label("Using saved library  ·  Retry", 14, Accent,
                    Modifier.clickable { lib.refresh() }.padding(start = 19.dp, top = 12.dp))
            }
            if (dial.isNotEmpty()) item(key = "dial:$filter") { SpeedDial(dial) }
            if (shelf == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp)) }
            else if (pool.isEmpty()) item { Empty("No songs here yet") }
            if (mixes.isNotEmpty()) item {
                Section("Quick picks")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(end = 16.dp)) {
                    items(mixes.chunked(4)) { group ->
                        Column(Modifier.fillParentMaxWidth(.92f)) {
                            group.forEach { song -> SongRow(song) { m.play(mixes, mixes.indexOf(song)) } }
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) item {
                Section("Albums") { n.open("Albums") }
                Shelf(albums, false)
            }
            if (artists.isNotEmpty()) item {
                Section("Artists") { n.open("Artists") }
                Shelf(artists, true)
            }
            if (pool.isNotEmpty()) {
                item { Section("Recently played") { n.open("Recently played", folder?.id ?: "_") } }
                if (history.isEmpty()) item { Empty("Songs you play will appear here.") }
                else songRows(m, history.take(8))
            }
        }
    }
}

@Composable
private fun SpeedDial(tracks: List<Song>) {
    val m = vm
    val titleShade = remember {
        Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Transparent,
            .69f to Color.Black.copy(.42f), .86f to Color.Black.copy(.72f), 1f to Color.Black.copy(.86f))
    }
    val pages = remember(tracks) { tracks.chunked(DIAL_PAGE_SIZE) }
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(start = 19.dp, top = 12.dp, end = 12.dp, bottom = 6.dp)
        .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Label("Speed dial", 24, modifier = Modifier.weight(1f), bold = true)
        if (pages.size > 1) {
            repeat(pages.size) { page ->
                val active = pager.currentPage == page
                Box(Modifier.size(32.dp, 44.dp).clip(CircleShape).clickable {
                    scope.launch { pager.animateScrollToPage(page) }
                }.semantics {
                    contentDescription = "Speed dial page ${page + 1} of ${pages.size}"
                    selected = active
                }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (active) 20.dp else 7.dp, 7.dp)
                        .background(if (active) Accent else White.copy(.36f), CircleShape))
                }
            }
        }
    }
    HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
        contentPadding = PaddingValues(horizontal = 18.dp), pageSpacing = 24.dp) { page ->
        val songs = pages[page]
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(if (pages.size > 1) 3 else (songs.size + 2) / 3) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    repeat(3) { col ->
                        val index = 3 * row + col
                        val song = songs.getOrNull(index)
                        val tile = Modifier.weight(1f).aspectRatio(1f)
                        if (song == null) {
                            Spacer(tile)
                        } else {
                            Box(tile.clip(RoundedCornerShape(13.dp)).combinedClickable(
                                onClick = { m.play(tracks, page * DIAL_PAGE_SIZE + index) },
                                onLongClickLabel = "Song options", onLongClick = { m.options = song }
                            )) {
                                Art(song, Modifier.matchParentSize(), radius = 0)
                                Spacer(Modifier.matchParentSize().background(titleShade))
                                Text(song.title, Modifier.align(Alignment.BottomStart)
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                    color = White, fontSize = 12.sp, lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold, letterSpacing = (-.1).sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Shelf(songs: List<Song>, artist: Boolean) {
    val n = nav
    LazyRow(contentPadding = PaddingValues(horizontal = 19.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(songs) { s ->
            val name = s.artists.firstOrNull() ?: s.artist
            Column(Modifier.width(if (artist) 112.dp else 148.dp)
                .clickable { if (artist) n.open("Artist", name) else n.open("Album", s.albumKey) },
                horizontalAlignment = if (artist) Alignment.CenterHorizontally else Alignment.Start) {
                Art(s, Modifier.fillMaxWidth().aspectRatio(1f), 12, artist)
                Label(if (artist) name else s.album, 15, modifier = Modifier.padding(top = 7.dp), bold = true)
                if (!artist) Label(s.artist, 13, Muted)
            }
        }
    }
}

@Composable
fun Empty(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Label(text, 16, Muted, lines = 3) }
}

@Composable
fun LibraryPage() {
    val m = vm
    val n = nav
    val lib = m.lib
    val c = lib.catalog
    val scroll = rememberLazyListState()
    LazyColumn(Modifier.statusBarsPadding().topFade(scroll), state = scroll, contentPadding = bottomSpace()) {
        item {
            Header("Library") {
                if (lib.loading) CircularProgressIndicator(Modifier.padding(10.dp).size(23.dp))
                else Action(Glyph.Refresh, "Refresh library") { lib.refresh() }
            }
            listOf(Triple("Favorites", Glyph.Star, lib.favorites.size), Triple("Downloads", Glyph.DownloadForOffline, lib.saved.size),
                Triple("Folders", Glyph.Folder, c.folders.size - 1), Triple("Songs", Glyph.MusicNote, c.tracks.size),
                Triple("Artists", Glyph.Person, c.artists.size), Triple("Albums", Glyph.Album, c.albums.size),
                Triple("Recently played", Glyph.History, lib.recent.size)).forEach { (name, icon, count) ->
                Row(Modifier.fillMaxWidth().clickable { n.open(name) }.padding(horizontal = 20.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(26.dp), Accent)
                    Label(name, 18, modifier = Modifier.weight(1f).padding(start = 16.dp))
                    Label("%,d".format(count.coerceAtLeast(0)), 15, Muted)
                    Icon(Glyph.ChevronRight, null, tint = Muted)
                }
            }
            if (lib.transfers.isNotEmpty()) {
                Section("Downloading")
                lib.transfers.keys.forEach { id -> c.byId[id]?.let { track ->
                    SongRow(track, "${((lib.transfers[id] ?: 0f) * 100).toInt()}%", end = {
                        Action(Glyph.Close, "Cancel download") { lib.offline(track) }
                    }) { m.play(listOf(track), 0) }
                } }
            }
            Section("Playlists")
            Entry("New playlist", if (lib.user.isBlank()) "On this device" else lib.user, null, Glyph.Add) { m.newList = true }
        }
        items(lib.lists) { playlist ->
            Entry(playlist.name, "${playlist.ids.size} songs", c.byId[playlist.ids.firstOrNull()], Glyph.QueueMusic) {
                n.open("Playlist", playlist.id)
            }
        }
    }
}

@Composable
fun Entry(name: String, detail: String, song: Song?, icon: ImageVector, tap: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = tap).padding(horizontal = 19.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Art(song, Modifier.size(56.dp), 9, icon == Glyph.Person, icon)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Label(name, 16, bold = true)
            Label(detail, 14, Muted, Modifier.padding(top = 3.dp))
        }
        Icon(Glyph.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun Browse(type: String, key: String) {
    val m = vm
    val n = nav
    val lib = m.lib
    val c = lib.catalog
    val playlist = lib.lists.find { it.id == key }
    val folderId = if (type == "Folders") c.root else key
    val folder = type == "Folder" || type == "Folders"
    val children = if (folder) c.children[folderId].orEmpty() else emptyList()
    val tracks = remember(c, type, key, lib.favorites, lib.saved, lib.recent, playlist) {
        when (type) {
            "Favorites" -> c.songs(lib.favorites).reversed()
            "Downloads" -> c.songs(lib.saved)
            "Recently played" -> if (key == "_") c.songs(lib.recent) else {
                val inFolder = c.under(key).mapTo(hashSetOf()) { it.id }
                c.songs(lib.recent.filter { it in inFolder })
            }
            "Album" -> c.albums[key].orEmpty()
            "Artist" -> c.artists[key].orEmpty()
            "Playlist" -> c.songs(playlist?.ids.orEmpty())
            "Folder", "Folders" -> c.byParent[folderId].orEmpty()
            "Songs" -> c.tracks
            else -> emptyList()
        }
    }
    val title = when (type) {
        "Album" -> tracks.firstOrNull()?.album
        "Artist" -> key
        "Folder" -> c.folders.find { it.id == key }?.name
        "Playlist" -> playlist?.name
        else -> type
    } ?: type
    val all = remember(c, folderId, tracks) { if (folder) c.under(folderId) else tracks }
    val detail = type == "Album" || type == "Artist" || type == "Playlist"
    if (detail && tracks.isNotEmpty()) {
        Box(Modifier.fillMaxWidth().height(510.dp)) {
            AsyncImage(tracks.first().cover, null, Modifier.matchParentSize().backdropBlur(42.dp), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.55f), Ink))))
        }
    }
    Column(Modifier.statusBarsPadding()) {
        Header(if (detail) type else title, true)
        val scroll = rememberLazyListState()
        LazyColumn(Modifier.topFade(scroll), state = scroll, contentPadding = bottomSpace()) {
            if (type in listOf("Albums", "Artists")) {
                val artists = type == "Artists"
                val groups = if (artists) c.artists else c.albums
                val keys = groups.keys.sorted()
                items(keys) { id ->
                    val songs = groups.getValue(id)
                    val first = songs.first()
                    Entry(if (artists) id else first.album, if (artists) "${songs.size} songs" else first.artist,
                        first, if (artists) Glyph.Person else Glyph.Album) { n.open(if (artists) "Artist" else "Album", id) }
                }
            } else {
                if (detail && tracks.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Art(tracks.first(), Modifier.size(205.dp), 18, type == "Artist")
                        Label(title, 25, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), bold = true)
                        if (type == "Album") Label(tracks.first().artist, 17, Accent, Modifier.padding(horizontal = 18.dp))
                        Label("${tracks.size} songs  ·  ${tracks.sumOf { it.duration } / 60000} min", 14, Muted,
                            Modifier.padding(top = 6.dp))
                    }
                }
                if (detail && tracks.isNotEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                        Action(Glyph.Shuffle, "Shuffle", 25, bg = Glass, width = 52) { m.play(all, 0, shuffle = true) }
                        Action(Glyph.PlayArrow, "Play all", 47, Ink, White, 70) { m.play(all, 0) }
                        Action(Glyph.QueueMusic, "Add all to queue", 26, bg = Glass, width = 52) { m.enqueueAll(all) }
                    }
                }
                if (!detail && all.isNotEmpty()) item {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button({ m.play(all, 0) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(White, Ink)) {
                            Icon(Glyph.PlayArrow, null); Text("Play all")
                        }
                        FilledTonalButton({ m.play(all, 0, shuffle = true) }, Modifier.weight(1f)) {
                            Icon(Glyph.Shuffle, null); Text("  Shuffle")
                        }
                    }
                }
                items(children) { child ->
                    val sub = remember(c, child) { c.under(child.id) }
                    Entry(child.name, "${sub.size} songs", sub.firstOrNull { it.picture.isNotEmpty() }, Glyph.Folder) { n.open("Folder", child.id) }
                }
                if (children.isEmpty() && tracks.isEmpty()) item {
                    Empty(when (type) {
                        "Downloads" -> "Choose Download from a song’s menu to listen offline."
                        "Favorites" -> "Tap the star on a song to save it here."
                        "Recently played" -> "Your listening history will appear here."
                        else -> "No songs yet"
                    })
                }
                songRows(m, tracks)
            }
        }
    }
}

@Composable
fun Search() {
    val m = vm
    val c = m.lib.catalog
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val history = m.lib.recent
    val results by produceState(initialValue = emptyList<Song>(), query, c, history) {
        value = if (query.isBlank()) c.songs(history).ifEmpty { c.latest.take(16) }
            else withContext(Dispatchers.Default) { c.search(query) }
    }
    val state = rememberLazyListState()
    LaunchedEffect(Unit) { if (query.isBlank()) focus.requestFocus() }
    LaunchedEffect(query) { state.scrollToItem(0) }
    Column(Modifier.statusBarsPadding().imePadding()) {
        Header("Search")
        TextField(value = query, onValueChange = { query = it }, singleLine = true, shape = CircleShape,
            modifier = Modifier.padding(horizontal = 17.dp).fillMaxWidth().focusRequester(focus),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = Card, unfocusedContainerColor = Card),
            placeholder = { Text("Songs, artists, albums") }, leadingIcon = { Icon(Glyph.Search, null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
            trailingIcon = { if (query.isNotEmpty()) Action(Glyph.Cancel, "Clear") { query = "" } })
        LazyColumn(Modifier.topFade(state), state = state, contentPadding = bottomSpace()) {
            if (query.isNotBlank() && results.isNotEmpty()) {
                val albums = results.filter { it.album.contains(query, true) }.distinctBy { it.albumKey }.take(10)
                val artists = results.filter { it.artists.firstOrNull()?.contains(query, true) == true }.distinctBy { it.artists.first() }.take(10)
                if (artists.isNotEmpty()) item { Section("Artists"); Shelf(artists, true) }
                if (albums.isNotEmpty()) item { Section("Albums"); Shelf(albums, false) }
            }
            item { Section(if (query.isBlank()) if (m.lib.recent.isEmpty()) "Recently added" else "Recently played" else "Songs · ${results.size}") }
            if (results.isEmpty()) item { Empty("No matches. Try another title or artist.") }
            songRows(m, results)
        }
    }
}
