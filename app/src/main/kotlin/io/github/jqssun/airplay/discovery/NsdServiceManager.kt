package io.github.jqssun.airplay.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log

data class MdnsService(val name: String, val type: String, val port: Int, val txt: Map<String, String>)

/** Main-looper state machine. Network changes refresh advertisements, not the native server. */
class NsdServiceManager(private val ctx: Context, private val onStatus: (String) -> Unit = {}) {
    private val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val handler = Handler(Looper.getMainLooper())
    private var multicastLock: WifiManager.MulticastLock? = null
    private data class Entry(val service: MdnsService, var listener: NsdManager.RegistrationListener? = null,
                             var ready: Boolean = false, var attempts: Int = 0, var retrying: Boolean = false)
    private val entries = mutableListOf<Entry>()
    private var closed = false
    private var epoch = 0L
    private var networks: Set<String>? = null
    private var lastStatus: String? = null
    private val offline get() = networks?.isEmpty() == true
    private val poll = object : Runnable {
        override fun run() {
            if (closed) return
            val current = snapshot()
            if (DiscoveryPolicy.changed(networks, current)) {
                networks = current
                refresh()
            }
            handler.postDelayed(this, 4000L)
        }
    }

    fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        multicastLock = wifi.createMulticastLock("airbridge_mdns").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    @Suppress("DEPRECATION")
    private fun snapshot(): Set<String>? = runCatching {
        cm.allNetworks.mapNotNull { network ->
            val caps = cm.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return@mapNotNull null
            val links = cm.getLinkProperties(network) ?: return@mapNotNull null
            val addresses = links.linkAddresses.filter { !it.address.isLoopbackAddress && !it.address.isAnyLocalAddress }
                .map { it.toString() }.sorted()
            if (addresses.isEmpty()) null else "$network:${links.interfaceName}:${addresses.joinToString()}"
        }.toSet()
    }.getOrNull()

    fun register(services: List<MdnsService>) {
        check(!closed && entries.isEmpty())
        entries.addAll(services.map { Entry(it) })
        networks = snapshot()
        publish()
        if (!offline) entries.forEach(::attempt)
        handler.postDelayed(poll, 4000L)
    }

    fun refresh() {
        if (closed || entries.isEmpty()) return
        snapshot()?.let { networks = it }
        epoch++
        val generation = epoch
        entries.forEach { entry ->
            val old = entry.listener
            entry.listener = null
            entry.ready = false
            entry.attempts = 0
            entry.retrying = false
            old?.let { runCatching { nsd.unregisterService(it) } }
        }
        publish()
        if (!offline) handler.postDelayed({
            if (!closed && epoch == generation && !offline) entries.forEach(::attempt)
        }, 1000L)
    }

    private fun publish() {
        if (closed) return
        val status = DiscoveryPolicy.status(offline, entries.size, entries.count { it.ready }, entries.any { it.retrying })
        if (status != lastStatus) { lastStatus = status; onStatus(status) }
    }

    private fun attempt(entry: Entry) {
        if (closed || offline || entry.listener != null) return
        entry.attempts++
        val s = entry.service
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                handler.post {
                    if (closed || entry.listener !== this) {
                        runCatching { nsd.unregisterService(this) }
                        return@post
                    }
                    entry.ready = true
                    entry.attempts = 0
                    entry.retrying = false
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
        entry.retrying = true
        runCatching { nsd.unregisterService(listener) }
        Log.w(TAG, "${entry.service.type}: $reason; retry scheduled")
        publish()
        val generation = epoch
        handler.postDelayed({ if (epoch == generation) attempt(entry) }, DiscoveryPolicy.retryDelay(entry.attempts))
    }

    fun release() {
        closed = true
        epoch++
        handler.removeCallbacksAndMessages(null)
        entries.forEach { entry -> entry.listener?.let { runCatching { nsd.unregisterService(it) } } }
        entries.clear()
        multicastLock?.let { if (it.isHeld) it.release() }
        multicastLock = null
    }

    companion object { private const val TAG = "AirBridgeDiscovery" }
}
