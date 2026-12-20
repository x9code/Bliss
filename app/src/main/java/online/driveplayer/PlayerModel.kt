package online.driveplayer

import android.app.Application
import online.driveplayer.lyrics.LyricLine
import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.*

class PlayerModel(application: Application) : AndroidViewModel(application), Player.Listener {
    val app = application as DriveApp
    val lib = app.library
    private val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
    var player by mutableStateOf<MediaController?>(null)
    var queue by mutableStateOf(listOf<Song>())
    var index by mutableIntStateOf(-1)
    val song get() = queue.getOrNull(index)
    var playing by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var position by mutableLongStateOf(0)
    var sampledAtNanos by mutableLongStateOf(0)
    var sampledSeeks by mutableIntStateOf(0)
    var advancing by mutableStateOf(false)
    var lyricsOffset by mutableIntStateOf(app.prefs.getInt("lyricsOffset", 0))
    var offsetDialog by mutableStateOf(false)
    var duration by mutableLongStateOf(0)
    var repeat by mutableIntStateOf(0)
    var theme by mutableStateOf(PlayerTheme.entries.find { it.name == app.prefs.getString("theme", null) } ?: PlayerTheme.Rose)
        private set
    var dynamicTheme by mutableStateOf(app.prefs.getBoolean("dynamicTheme", false))
        private set
    var refreshHz by mutableIntStateOf(app.prefs.getInt("refreshHz", 0))
        private set
    var openPlayer by mutableStateOf(app.prefs.getBoolean("openPlayer", false))
        private set
    var expanded by mutableStateOf(false)
    var panel by mutableIntStateOf(0)
    var options by mutableStateOf<Song?>(null)
    var addToList by mutableStateOf<Song?>(null)
    var newList by mutableStateOf(false)
    var profile by mutableStateOf(false)
    var timer by mutableStateOf(false)
    var lines by mutableStateOf<List<LyricLine>?>(null)
    var lyricsError by mutableStateOf(false)
    var lyricsEnabled by mutableStateOf(app.prefs.getBoolean("lyrics", true))
    private var lookup: Job? = null
    private var lookupId = ""
    private var originalOrder by mutableStateOf<List<Song>?>(null)
    val shuffled get() = originalOrder != null

    init {
        future.addListener({
            runCatching { future.get() }.onSuccess {
                player = it
                it.addListener(this)
                restore()
            }.onFailure { lib.messages.tryEmit("Couldn't connect to the audio player.") }
        }, ContextCompat.getMainExecutor(app))
        viewModelScope.launch {
            snapshotFlow { lib.catalog }.collect { restore() }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(if (playing && expanded) 120 else if (playing) 350 else 1000)
                if (advancing) player?.let { sample(it) }
            }
        }
    }

    private fun sample(p: Player) {
        position = p.currentPosition.coerceAtLeast(0)
        sampledAtNanos = System.nanoTime()
        advancing = p.isPlaying
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        sampledSeeks++
        player?.let { sample(it) }
    }

    private fun restore() {
        val p = player ?: return
        if (lib.catalog.tracks.isEmpty()) return
        if (p.mediaItemCount == 0) {
            val last = app.prefs.getString("last", null) ?: return
            val ids = app.prefs.getString("queue", last).orEmpty().split(',')
            val tracks = lib.catalog.songs(ids)
            val at = tracks.indexOfFirst { it.id == last }
            if (at != -1) p.setMediaItems(tracks.map { it.item() }, at, app.prefs.getLong("position", 0))
        }
        update(p, true)
    }

    override fun onEvents(player: Player, events: Player.Events) =
        update(player, events.contains(Player.EVENT_TIMELINE_CHANGED))

    private fun update(p: Player, timeline: Boolean) {
        if (timeline && p.mediaItemCount > 0) {
            val tracks = (0 until p.mediaItemCount).mapNotNull { lib.catalog.byId[p.getMediaItemAt(it).mediaId] }
            if (tracks.size == p.mediaItemCount && tracks != queue) {
                queue = tracks
                app.prefs.edit { putString("queue", tracks.joinToString(",") { it.id }) }
            }
        }
        index = p.currentMediaItemIndex
        playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playerError == null
        failed = p.playerError != null
        buffering = p.playbackState == Player.STATE_BUFFERING
        repeat = p.repeatMode
        sample(p)
        duration = p.duration.takeIf { it > 0 } ?: song?.duration ?: 0L
        if (song?.id != lookupId) {
            lookupId = song?.id.orEmpty()
            loadLyrics()
        }
    }

    fun chooseTheme(value: PlayerTheme) {
        theme = value
        dynamicTheme = false
        app.prefs.edit {
            putString("theme", value.name)
            putBoolean("dynamicTheme", false)
        }
    }

    fun changeDynamicTheme(enabled: Boolean) {
        dynamicTheme = enabled
        app.prefs.edit { putBoolean("dynamicTheme", enabled) }
    }

    fun chooseRate(hz: Int) {
        refreshHz = hz
        app.prefs.edit { putInt("refreshHz", hz) }
    }

    fun changeOpenPlayer(value: Boolean) {
        openPlayer = value
        app.prefs.edit { putBoolean("openPlayer", value) }
    }

    fun changeLyrics(value: Boolean) {
        lyricsEnabled = value
        app.prefs.edit { putBoolean("lyrics", value) }
        loadLyrics()
    }

    fun loadLyrics() {
        lookup?.cancel()
        lines = null
        lyricsError = false
        val track = song ?: return
        if (!lyricsEnabled) return
        lookup = viewModelScope.launch {
            try { lines = app.api.lyrics(track) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { lyricsError = true }
        }
    }

    fun play(tracks: List<Song>, at: Int, shuffle: Boolean = false) {
        if (at !in tracks.indices) return
        val p = player ?: return
        originalOrder = if (shuffle) tracks else null
        val order = if (shuffle) tracks.shuffled() else tracks
        p.setMediaItems(order.map { it.item() }, if (shuffle) 0 else at, 0L)
        p.prepare()
        p.play()
        panel = 0
        if (openPlayer) expanded = true
    }

    fun toggle() {
        val p = player ?: return
        if (playing) p.pause() else {
            if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition(0)
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun jump(at: Int) {
        if (at !in queue.indices) return
        player?.apply { seekToDefaultPosition(at); prepare(); play() }
    }

    fun next() { if (queue.isNotEmpty()) jump((index + 1) % queue.size) }
    fun previous() { if (position > 3000 || index <= 0) player?.seekTo(0) else jump(index - 1) }

    fun shuffle() {
        val current = song ?: return
        val before = originalOrder
        val order = before ?: (listOf(current) + queue.filterIndexed { i, _ -> i != index }.shuffled())
        originalOrder = if (before == null) queue else null
        val at = order.indexOf(current).coerceAtLeast(0)
        // Keep the playing item in the timeline so toggling shuffle doesn't interrupt the stream.
        player?.apply {
            removeMediaItems(index + 1, mediaItemCount)
            removeMediaItems(0, currentMediaItemIndex)
            addMediaItems(0, order.take(at).map { it.item() })
            addMediaItems(order.drop(at + 1).map { it.item() })
        }
    }

    fun enqueue(track: Song, next: Boolean) {
        originalOrder = null
        if (queue.isEmpty()) play(listOf(track), 0)
        else player?.addMediaItem(if (next) index + 1 else queue.size, track.item())
        lib.messages.tryEmit(if (next) "Playing next" else "Added to queue")
    }

    fun enqueueAll(tracks: List<Song>) {
        originalOrder = null
        if (queue.isEmpty()) play(tracks, 0)
        else player?.addMediaItems(tracks.map { it.item() })
        lib.messages.tryEmit("Added ${tracks.size} songs to queue")
    }

    fun remove(at: Int) {
        if (at == index) return
        originalOrder = null
        player?.removeMediaItem(at)
    }

    override fun onCleared() {
        player?.removeListener(this)
        MediaController.releaseFuture(future)
    }
}
