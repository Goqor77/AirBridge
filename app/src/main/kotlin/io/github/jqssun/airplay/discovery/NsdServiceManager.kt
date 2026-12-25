package io.github.jqssun.airplay.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log

data class MdnsService(val name: String, val type: String, val port: Int, val txt: Map<String, String>)

/** All registration state is confined to the main looper. Retry failed advertisements independently. */
class NsdServiceManager(private val ctx: Context, private val onStatus: (String) -> Unit = {}) {
    private val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val handler = Handler(Looper.getMainLooper())
    private var multicastLock: WifiManager.MulticastLock? = null
    private data class Entry(val service: MdnsService, var listener: NsdManager.RegistrationListener? = null,
                             var ready: Boolean = false, var attempts: Int = 0)
    private val entries = mutableListOf<Entry>()
    private var closed = false

    fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        multicastLock = wifi.createMulticastLock("airbridge_mdns").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    fun register(services: List<MdnsService>) {
        check(!closed && entries.isEmpty())
        entries.addAll(services.map { Entry(it) })
        publish()
        entries.forEach(::attempt)
    }

    private fun publish() {
        if (closed) return
        onStatus(when {
            entries.isNotEmpty() && entries.all { it.ready } -> "ready"
            entries.any { it.attempts > 1 && !it.ready } -> "retrying"
            else -> "registering"
        })
    }

    private fun attempt(entry: Entry) {
        if (closed || entry.listener != null) return
        entry.attempts++
        val s = entry.service
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                handler.post {
                    if (closed || entry.listener !== this) return@post
                    entry.ready = true
                    Log.i(TAG, "${s.type} registered: ${info.serviceName}")
                    publish()
                }
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {
                handler.post { failed(entry, this, "registration error $code") }
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) {
                handler.post { failed(entry, this, "unexpected unregistration") }
            }
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) {
                Log.w(TAG, "${s.type} unregister failed: $code")
            }
        }
        entry.listener = listener
        publish()
        try {
            val info = NsdServiceInfo().apply {
                serviceName = s.name
                serviceType = s.type
                port = s.port
                s.txt.forEach { (k, v) -> setAttribute(k, v) }
            }
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
            handler.postDelayed({
                if (!entry.ready) failed(entry, listener, "registration timeout")
            }, 15000L)
        } catch (e: Exception) {
            failed(entry, listener, e.message ?: "registration exception")
        }
    }

    private fun failed(entry: Entry, listener: NsdManager.RegistrationListener, reason: String) {
        if (closed || entry.listener !== listener) return
        entry.listener = null
        entry.ready = false
        runCatching { nsd.unregisterService(listener) }
        Log.w(TAG, "${entry.service.type}: $reason; retry scheduled")
        onStatus("retrying")
        val delay = (2000L * (1L shl (entry.attempts - 1).coerceIn(0, 4))).coerceAtMost(30000L)
        handler.postDelayed({ attempt(entry) }, delay)
    }

    fun release() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        entries.forEach { entry -> entry.listener?.let { runCatching { nsd.unregisterService(it) } } }
        entries.clear()
        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
    }

    companion object { private const val TAG = "AirBridgeDiscovery" }
}
