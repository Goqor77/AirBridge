package io.github.jqssun.airplay.castconnect

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.view.Gravity
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.google.android.gms.cast.MediaError
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.tv.CastReceiverContext
import com.google.android.gms.cast.tv.media.MediaException
import com.google.android.gms.cast.tv.media.MediaLoadCommandCallback
import com.google.android.gms.cast.tv.media.MediaManager
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.hasLocalNetwork
import io.github.jqssun.airplay.service.AirPlayService
import java.util.concurrent.Callable
import java.util.concurrent.Executor

/** Official Cast Connect preview, foreground-only, no independent Chromecast discovery. */
@UnstableApi
class CastActivity : Activity() {
    private var receiver: CastReceiverContext? = null
    private var manager: MediaManager? = null
    private var session: MediaSessionCompat? = null
    private var player: ExoPlayer? = null
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var surface: SurfaceView
    private lateinit var toggle: Button
    private lateinit var back: Button
    private lateinit var forward: Button
    private var active = false
    private var failed = false
    private var mediaTitle = ""
    private var pendingIntent: Intent? = null
    private val ui = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { if (active) { updateState(); ui.postDelayed(this, 1000) } }
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(12,16,23)); setPadding(dp(24),dp(12),dp(24),dp(12)) }
        fun text(size: Float) = TextView(this).apply { textSize = size; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2 }
        root.addView(text(24f).apply { setText(R.string.cast_title) })
        status = text(17f); root.addView(status)
        title = text(15f); root.addView(title)
        surface = SurfaceView(this); root.addView(surface, LinearLayout.LayoutParams(-1,0,1f))
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        fun button(label: Int, action: () -> Unit) = Button(this).apply { setText(label); setOnClickListener { action() }; controls.addView(this) }
        back = button(R.string.cast_rewind) { seekBy(-10000) }
        toggle = button(R.string.cast_play_pause) { player?.let { if (it.isPlaying) it.pause() else it.play() } }
        forward = button(R.string.cast_forward) { seekBy(10000) }
        button(R.string.cast_stop) { player?.stop(); player?.clearMediaItems(); failed = false; mediaTitle = ""; updateState() }
        val close = button(R.string.cast_exit) { finish() }
        root.addView(controls); setContentView(root); close.requestFocus()
        pendingIntent = intent
    }
    override fun onStart() {
        super.onStart()
        if (AirPlayService.castAirPlayRunning) { status.setText(R.string.cast_stop_airplay); return }
        if (!hasLocalNetwork() || !CastRuntime.initialize(this)) { status.setText(R.string.cast_unavailable); return }
        try {
            val rc = CastReceiverContext.getInstance(); receiver = rc
            val mm = rc.mediaManager; manager = mm
            val p = ExoPlayer.Builder(this).build(); player = p
            p.setVideoSurfaceView(surface)
            p.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
            p.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) { updateState() }
                override fun onPlayerError(error: PlaybackException) { failed = true; updateState() }
            })
            val s = MediaSessionCompat(this, "AirBridgeCast"); session = s
            s.setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { player?.play() }
                override fun onPause() { player?.pause() }
                override fun onStop() { player?.stop(); player?.clearMediaItems(); mediaTitle = ""; failed = false; updateState() }
                override fun onSeekTo(pos: Long) { player?.takeIf { it.isCurrentMediaItemSeekable }?.seekTo(pos.coerceAtLeast(0)) }
            }, ui)
            mm.setSessionCompatToken(s.sessionToken); s.isActive = true
            mm.setMediaLoadCommandCallback(object : MediaLoadCommandCallback() {
                override fun onLoad(senderId: String?, requestData: MediaLoadRequestData): Task<MediaLoadRequestData> =
                    Tasks.call(Executor { runOnUiThread(it) }, Callable { load(requestData) })
            })
            active = true; CastRuntime.foreground = true
            rc.start()
            status.setText(R.string.cast_ready)
            pendingIntent?.let { mm.onNewIntent(it) }; pendingIntent = null
            ui.post(ticker)
        } catch (_: Exception) { release(); status.setText(R.string.cast_unavailable) }
          catch (_: LinkageError) { release(); status.setText(R.string.cast_unavailable) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        if (active) runCatching { manager?.onNewIntent(intent) } else pendingIntent = intent
    }
    private fun reject(): Nothing = throw MediaException(MediaError.Builder().setDetailedErrorCode(MediaError.DetailedErrorCode.LOAD_FAILED).setReason(MediaError.ERROR_REASON_INVALID_REQUEST).build())
    private fun load(request: MediaLoadRequestData): MediaLoadRequestData {
        val p = player ?: reject(); val mm = manager ?: reject()
        if (!active || AirPlayService.castAirPlayRunning || request.queueData != null || request.playbackRate != 1.0) reject()
        val info = request.mediaInfo ?: reject()
        val url = CastMediaPolicy.url(info.contentUrl, info.contentId) ?: reject()
        if (!CastMediaPolicy.supportedMime(info.contentType)) reject()
        failed = false
        mediaTitle = info.metadata?.getString(MediaMetadata.KEY_TITLE)?.take(160) ?: ""
        val item = MediaItem.Builder().setUri(url).apply { info.contentType?.takeIf { it.isNotBlank() }?.let { setMimeType(it) } }.build()
        p.setMediaItem(item)
        if (request.currentTime >= 0) p.seekTo(request.currentTime)
        p.playWhenReady = request.autoplay != false
        mm.setDataFromLoad(request)
        p.prepare(); updateState(); mm.broadcastMediaStatus()
        return request
    }
    private fun seekBy(delta: Long) { player?.takeIf { it.isCurrentMediaItemSeekable }?.let { it.seekTo((it.currentPosition + delta).coerceAtLeast(0)) } }
    private fun updateState() {
        val p = player ?: return
        val hasMedia = p.mediaItemCount > 0
        val seekable = hasMedia && p.isCurrentMediaItemSeekable
        back.isEnabled = seekable; forward.isEnabled = seekable; toggle.isEnabled = hasMedia && !failed
        title.text = mediaTitle
        val state = when { failed -> PlaybackStateCompat.STATE_ERROR; !hasMedia -> PlaybackStateCompat.STATE_NONE; p.playbackState == Player.STATE_BUFFERING -> PlaybackStateCompat.STATE_BUFFERING; p.playbackState == Player.STATE_ENDED -> PlaybackStateCompat.STATE_STOPPED; p.isPlaying -> PlaybackStateCompat.STATE_PLAYING; else -> PlaybackStateCompat.STATE_PAUSED }
        val actions = if (!hasMedia) 0L else PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP or (if (seekable) PlaybackStateCompat.ACTION_SEEK_TO else 0L)
        session?.setPlaybackState(PlaybackStateCompat.Builder().setActions(actions).setState(state,p.currentPosition.coerceAtLeast(0),if (p.isPlaying) 1f else 0f,SystemClock.elapsedRealtime()).build())
        session?.setMetadata(MediaMetadataCompat.Builder().putString(MediaMetadataCompat.METADATA_KEY_TITLE,mediaTitle).putLong(MediaMetadataCompat.METADATA_KEY_DURATION,p.duration.coerceAtLeast(0)).build())
        status.setText(when { failed -> R.string.cast_playback_error; !hasMedia -> R.string.cast_ready; p.playbackState == Player.STATE_BUFFERING -> R.string.cast_buffering; p.isPlaying -> R.string.cast_playing; else -> R.string.cast_paused })
    }
    private fun release() {
        active = false; CastRuntime.foreground = false; ui.removeCallbacks(ticker)
        runCatching { manager?.setMediaLoadCommandCallback(object : MediaLoadCommandCallback() {}) }
        runCatching { manager?.setSessionCompatToken(null) }
        runCatching { session?.release() }; session = null
        runCatching { player?.release() }; player = null
        runCatching { receiver?.stop() }; receiver = null; manager = null
    }
    override fun onStop() { release(); super.onStop() }
}
