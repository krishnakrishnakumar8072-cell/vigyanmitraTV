package com.vigyanmitra.tv

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** What the player should play. Kept in memory, because a long list does not fit into an Intent. */
object Playlist {
    var files: List<MediaFile> = emptyList()
        private set
    var start = 0
        private set

    fun set(list: List<MediaFile>, index: Int) {
        files = list
        start = index
    }
}

/** Plays the files. Songs go on while another app or the home screen is open. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        session = MediaSession.Builder(this, player).setCallback(Callback()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** Media3 does not send file addresses to the service, so the address travels as the item's id. */
    private inner class Callback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            // Only this app may choose what is played.
            if (controller.packageName != packageName) return Futures.immediateFailedFuture(UnsupportedOperationException())
            return Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(it.mediaId).build() }.toMutableList())
        }
    }
}

class PlayerActivity : Activity() {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private lateinit var view: PlayerView
    private lateinit var title: TextView
    private val songs get() = Playlist.files.firstOrNull()?.shelf == Shelf.Songs

    private val listener = object : Player.Listener {
        override fun onMediaMetadataChanged(m: MediaMetadata) {
            title.text = m.title
        }

        override fun onPlayerError(error: PlaybackException) {
            Toast.makeText(this@PlayerActivity, "This file cannot be played on this TV", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Playlist.files.isEmpty()) {
            finish()
            return
        }
        val dp = resources.displayMetrics.density
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view = PlayerView(this)
        view.setBackgroundColor(Color.BLACK)
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        view.controllerShowTimeoutMs = if (songs) 0 else 3500
        title = TextView(this).apply {
            textSize = 26f
            setTextColor(Color.WHITE)
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
            maxLines = 2
        }
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { title.visibility = it })
        val page = FrameLayout(this)
        page.addView(view)
        val at = FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        at.setMargins((48 * dp).toInt(), (32 * dp).toInt(), (48 * dp).toInt(), 0)
        page.addView(title, at)
        setContentView(page)
        view.requestFocus()

        val f = MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync()
        future = f
        f.addListener({
            if (!isDestroyed && !f.isCancelled) try {
                play(f.get())
            } catch (e: Exception) {
                finish()
            }
        }, mainExecutorCompat())
    }

    private fun mainExecutorCompat() = java.util.concurrent.Executor { runOnUiThread(it) }

    private fun play(c: MediaController) {
        controller = c
        view.player = c
        c.addListener(listener)
        c.setMediaItems(
            Playlist.files.map {
                MediaItem.Builder().setMediaId(it.uri.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).build())
                    .build()
            },
            Playlist.start, 0L,
        )
        c.prepare()
        c.play()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean =
        if (e.keyCode == KeyEvent.KEYCODE_BACK) super.dispatchKeyEvent(e) else view.dispatchKeyEvent(e) || super.dispatchKeyEvent(e)

    override fun onStop() {
        super.onStop()
        val c = controller ?: return
        if (songs) return
        c.pause()
        if (isFinishing) {
            c.stop()
            c.clearMediaItems()
        }
    }

    override fun onDestroy() {
        controller?.removeListener(listener)
        if (::view.isInitialized) view.player = null
        future?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }
}
