package io.github.jqssun.airplay.pc

import android.app.Activity
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioAttributes
import java.io.DataOutputStream
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.hasLocalNetwork
import io.github.jqssun.airplay.dlna.DlnaProtocol
import java.net.Inet4Address
import java.net.NetworkInterface
import io.github.jqssun.airplay.ui.networkInfo
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/** Explicit foreground-only receiver. No discovery, recording or remote input. Optional PCM audio. */
class PcMirrorActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var instructions: TextView
    private lateinit var image: ImageView
    private lateinit var start: Button
    private lateinit var stop: Button
    private var session: Session? = null
    private class Session(val token: String, val ip: String, val prefix: Int) {
        val alive = AtomicBoolean(true)
        val pending = AtomicBoolean(false)
        @Volatile var server: ServerSocket? = null
        @Volatile var client: Socket? = null
        fun close() { alive.set(false); runCatching { server?.close() }; runCatching { client?.close() } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(12,16,23)); setPadding(dp(24),dp(14),dp(24),dp(14)) }
        fun label(size: Float) = TextView(this).apply { textSize = size; setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        root.addView(label(24f).apply { text = "AirBridge · PC Mirror" })
        status = label(16f).apply { text = getString(R.string.pc_stopped) }
        root.addView(status)
        instructions = label(14f).apply { text = getString(R.string.pc_warning); setPadding(0,dp(6),0,dp(6)) }
        root.addView(instructions)
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.BLACK) }
        root.addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1f))
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        start = Button(this).apply { text = getString(R.string.btn_start); setOnClickListener { begin() } }
        stop = Button(this).apply { text = getString(R.string.btn_stop); isEnabled = false; setOnClickListener { end() } }
        val back = Button(this).apply { text = getString(R.string.cd_back); setOnClickListener { finish() } }
        buttons.addView(start); buttons.addView(stop); buttons.addView(back)
        root.addView(buttons); setContentView(root); start.requestFocus()
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun begin() {
        if (session != null) return
        val ip = networkInfo(this).second
        val local = DlnaProtocol.ipv4(ip)
        val prefix = local?.let { a -> runCatching { NetworkInterface.getByInetAddress(a)?.interfaceAddresses?.firstOrNull { it.address == a }?.networkPrefixLength?.toInt() }.getOrNull() }
        if (!hasLocalNetwork() || local == null || !local.isSiteLocalAddress || prefix == null || prefix !in 1..30) { status.text = getString(R.string.pc_no_network); return }
        val s = Session(PcProtocol.token(), ip, prefix)
        session = s; start.isEnabled = false; stop.isEnabled = true; stop.requestFocus()
        status.text = getString(R.string.pc_starting)
        instructions.text = getString(R.string.pc_address, s.ip, PcProtocol.PORT, s.token)
        Thread({ serve(s) }, "AirBridge-PC").start()
    }
    private fun update(s: Session, action: () -> Unit) { runOnUiThread { if (session === s && s.alive.get()) action() } }
    private fun serve(s: Session) {
        try {
            ServerSocket().use { server ->
                s.server = server
                if (!s.alive.get()) return
                server.reuseAddress = true
                server.soTimeout = 300_000 // Waiting code expires after five minutes.
                // Bind only to the network address shown on the TV.
                server.bind(InetSocketAddress(InetAddress.getByName(s.ip), PcProtocol.PORT), 1)
                update(s) { status.text = getString(R.string.pc_waiting) }
                while (s.alive.get()) {
                    server.accept().use { client ->
                        s.client = client
                        if (!s.alive.get()) return
                        try { val peer=client.inetAddress as? Inet4Address; if(peer!=null && DlnaProtocol.sameLan(DlnaProtocol.ipv4(s.ip)!!,peer,s.prefix)) receive(s, client) } catch (_: IOException) { } catch (_: IllegalArgumentException) { } catch (_: IllegalStateException) { }
                        finally { s.client = null }
                    }
                    // A code is single-use: stop even after an unsuccessful attempt.
                    break
                }
                finishSession(s, R.string.pc_ended)
            }
        } catch (_: IOException) { finishSession(s, R.string.pc_error) }
        catch (_: java.security.GeneralSecurityException) { finishSession(s, R.string.pc_error) }
        catch (_: RuntimeException) { finishSession(s, R.string.pc_error) }
        finally { s.close() }
    }
    private fun finishSession(s: Session, message: Int) { runOnUiThread { if (session === s) { end(); status.text = getString(message) } } }
    private fun receive(s: Session, client: Socket) {
        client.soTimeout = 5000
        val input = DataInputStream(client.getInputStream().buffered())
        val reader = SecurePc.accept(input, DataOutputStream(client.getOutputStream()), s.token)
        client.soTimeout = 8000
        update(s) { status.text = getString(R.string.pc_connected); instructions.text = getString(R.string.pc_streaming) }
        var last = 0L
        var audio: AudioTrack? = null
        var format: Pair<Int,Int>? = null
        try { while (s.alive.get()) {
            val record = reader.read(input) ?: return
            val data = record.data
            if (record.type == SecurePc.AUDIO) {
                val f = SecurePc.audioFormat(data) ?: throw IOException("Invalid audio")
                if (format != f) {
                    runCatching { audio?.release() }; audio = null; format = null
                    val mask = if(f.second==1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
                    val minimum = AudioTrack.getMinBufferSize(f.first,mask,AudioFormat.ENCODING_PCM_16BIT)
                    if(minimum>0) {
                        val a = runCatching { AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(f.first).setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(maxOf(minimum,f.first*f.second*2/10)).setTransferMode(AudioTrack.MODE_STREAM).build() }.getOrNull()
                        if(a != null) {
                            if(a.state==AudioTrack.STATE_INITIALIZED && runCatching { a.play() }.isSuccess) { audio=a;format=f }
                            else runCatching { a.release() }
                        }
                    }
                }
                val wrote = runCatching { audio?.write(data,5,data.size-5,AudioTrack.WRITE_NON_BLOCKING) }.getOrDefault(-1)
                if (wrote != null && wrote < 0) { runCatching { audio?.release() }; audio = null; format = null }
                continue
            }
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - last < 80 || !s.pending.compareAndSet(false,true)) continue
            last = now
            var dispatched = false
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data,0,data.size,bounds)
                if (bounds.outMimeType != "image/jpeg" || !PcProtocol.allowedSize(bounds.outWidth,bounds.outHeight)) continue
                val bitmap = BitmapFactory.decodeByteArray(data,0,data.size) ?: continue
                runOnUiThread {
                    try { if (session === s && s.alive.get()) image.setImageBitmap(bitmap) else bitmap.recycle() }
                    finally { s.pending.set(false) }
                }
                dispatched = true
            } finally {
                if (!dispatched) s.pending.set(false)
            }
        } } finally { reader.close(); runCatching { audio?.release() } }
    }
    private fun end() {
        val old = session; session = null; old?.close()
        image.setImageDrawable(null); status.text = getString(R.string.pc_stopped); instructions.text = getString(R.string.pc_warning)
        start.isEnabled = true; stop.isEnabled = false; start.requestFocus()
    }
    override fun onStop() { end(); super.onStop() }
}
