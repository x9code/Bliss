@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package online.driveplayer

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.*
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.*

class PlaybackService : MediaSessionService() {
    private lateinit var session: MediaSession
    private lateinit var player: ExoPlayer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as DriveApp

    override fun onCreate() {
        super.onCreate()
        val http = OkHttpDataSource.Factory(app.api.streamClient)
        val sources = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { spec ->
            val uri = spec.uri
            val id = uri.lastPathSegment.orEmpty()
            if (uri.toString() == "$API/stream/$id" && id.matches(Regex("[a-zA-Z0-9_-]+")) && app.api.file(id).isFile)
                spec.withUri(Uri.fromFile(app.api.file(id))) else spec
        }
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sources))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        val launch = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, player).setSessionActivity(launch).build()
        var counted = false
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { counted = false }
            override fun onEvents(player: Player, events: Player.Events) {
                if (player.isPlaying && !counted) {
                    counted = true
                    player.currentMediaItem?.let { app.library.played(it.mediaId) }
                }
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_TIMELINE_CHANGED)) persist()
            }
        })
        scope.launch {
            var ticks = 0
            while (isActive) {
                delay(1000)
                val end = app.library.timerEnd
                if (end > 0 && System.currentTimeMillis() >= end) {
                    app.library.timerEnd = 0
                    player.pause()
                }
                if (++ticks % 10 == 0 && player.isPlaying) persist()
            }
        }
    }

    private fun persist() {
        val current = player.currentMediaItem ?: return
        app.prefs.edit().putString("last", current.mediaId)
            .putLong("position", player.currentPosition.coerceAtLeast(0)).apply()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session.takeIf { controllerInfo.packageName == packageName || controllerInfo.isTrusted }

    override fun onDestroy() {
        persist()
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }
}

fun Song.item() = MediaItem.Builder().setMediaId(id).setUri(url)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
        .setArtworkUri(Uri.parse(cover)).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
