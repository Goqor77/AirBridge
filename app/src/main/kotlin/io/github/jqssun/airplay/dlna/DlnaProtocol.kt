package io.github.jqssun.airplay.dlna

import java.io.InputStream
import java.io.IOException
import java.net.URI
import java.net.Inet4Address
import java.net.InetAddress
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource
import java.io.StringReader

/** Small UPnP AV renderer subset. No external URLs, redirects or XML external entities in control requests. */
internal object DlnaProtocol {
    const val PORT = 18765
    const val AV = "urn:schemas-upnp-org:service:AVTransport:1"
    const val RC = "urn:schemas-upnp-org:service:RenderingControl:1"
    const val CM = "urn:schemas-upnp-org:service:ConnectionManager:1"
    const val DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1"
    const val GROUP = "239.255.255.250"
    const val SSDP = 1900
    fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
    fun ipv4(s: String): Inet4Address? {
        val parts = s.split('.')
        if (parts.size != 4 || parts.any { it.isEmpty() || it.length > 3 || it.any { c -> c !in '0'..'9' } || (it.length > 1 && it.startsWith('0')) }) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        if (nums.any { it !in 0..255 }) return null
        return InetAddress.getByAddress(nums.map { it.toByte() }.toByteArray()) as Inet4Address
    }
    fun sameLan(a: Inet4Address, b: Inet4Address, prefix: Int): Boolean {
        if (prefix !in 1..30 || a.isLoopbackAddress || b.isLoopbackAddress || b.isAnyLocalAddress || b.isMulticastAddress || b.isLinkLocalAddress || a == b || !b.isSiteLocalAddress) return false
        val aa = a.address; val bb = b.address
        // Reject the subnet's network and directed broadcast addresses.
        val hostBits = (prefix until 32).map { i -> (bb[i/8].toInt() and (128 shr (i%8))) != 0 }
        if (hostBits.all { it } || hostBits.none { it }) return false
        return (0 until prefix).all { i -> ((aa[i/8].toInt() xor bb[i/8].toInt()) and (128 shr (i%8))) == 0 }
    }
    fun mediaUri(raw: String, own: Inet4Address, prefix: Int): URI? = runCatching {
        val uri = URI(raw)
        require(raw.length in 1..4096 && uri.scheme == "http" && uri.rawUserInfo == null && uri.rawFragment == null && uri.port in -1..65535 && uri.port != 0)
        val host = ipv4(uri.host ?: "") ?: error("Numeric IPv4 required")
        require(sameLan(own, host, prefix))
        uri
    }.getOrNull()
    data class Request(val method: String, val path: String, val headers: Map<String,String>, val body: String)
    fun readRequest(input: InputStream): Request {
        var remaining = 16_384
        fun line(): String {
            val bytes = java.io.ByteArrayOutputStream()
            while (true) {
                if (--remaining < 0) throw IOException("Header too large")
                val b = input.read(); if (b == -1) throw IOException("EOF")
                if (b == 13) { if (input.read() != 10) throw IOException("Bad CRLF"); return bytes.toString("US-ASCII") }
                if (b < 32 && b != 9 || b > 126) throw IOException("Bad header")
                bytes.write(b)
            }
        }
        val first = line().split(' ')
        if (first.size != 3 || first[2] !in listOf("HTTP/1.0", "HTTP/1.1") || !first[1].startsWith('/')) throw IOException("Bad request")
        val headers = linkedMapOf<String,String>()
        while (true) {
            val l = line(); if (l.isEmpty()) break
            val i = l.indexOf(':'); if (i <= 0) throw IOException("Bad header")
            val key = l.substring(0,i).lowercase(java.util.Locale.ROOT)
            if (headers.put(key,l.substring(i+1).trim()) != null) throw IOException("Duplicate header")
        }
        if (headers.containsKey("transfer-encoding")) throw IOException("Unsupported transfer encoding")
        val len = headers["content-length"]?.let { it.toIntOrNull() ?: throw IOException("Bad length") } ?: 0
        if (len !in 0..65_536) throw IOException("Body too large")
        val body = ByteArray(len); var pos = 0
        while (pos < len) { val n = input.read(body,pos,len-pos); if(n < 0) throw IOException("EOF"); pos += n }
        return Request(first[0],first[1],headers,String(body,Charsets.UTF_8))
    }
    data class Action(val name: String, val args: Map<String,String>)
    fun soap(body: String, service: String, header: String?): Action? = runCatching {
        require(!body.contains("<!") && body.length <= 65_536 && body.count { it == '<' } <= 512)
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        val root = builder.parse(InputSource(StringReader(body))).documentElement
        val ns = "http://schemas.xmlsoap.org/soap/envelope/"
        require(root.localName == "Envelope" && root.namespaceURI == ns)
        val soapBody = root.getElementsByTagNameNS(ns,"Body").item(0) ?: error("No body")
        val children = (0 until soapBody.childNodes.length).map { soapBody.childNodes.item(it) }.filter { it.nodeType == org.w3c.dom.Node.ELEMENT_NODE }
        val a = children.single(); require(a.namespaceURI == service)
        val name = a.localName; require(header?.trim('"') == "$service#$name")
        val args = linkedMapOf<String,String>()
        for(i in 0 until a.childNodes.length) { val n = a.childNodes.item(i); if(n.nodeType == org.w3c.dom.Node.ELEMENT_NODE) { require(args.put(n.localName,n.textContent) == null) } }
        Action(name,args)
    }.getOrNull()
    fun envelope(service: String, action: String, fields: Map<String,String> = emptyMap()) = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:${action}Response xmlns:u="$service">${fields.entries.joinToString("") { "<${it.key}>${xml(it.value)}</${it.key}>" }}</u:${action}Response></s:Body></s:Envelope>"""
    fun fault(code: Int, detail: String) = """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail><UPnPError xmlns="urn:schemas-upnp-org:control-1-0"><errorCode>$code</errorCode><errorDescription>${xml(detail)}</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>"""
    fun targets(uuid: String) = listOf("upnp:rootdevice",uuid,DEVICE,AV,RC,CM)
    fun usn(uuid: String, target: String) = if(target == uuid) uuid else "$uuid::$target"
    fun searchTarget(raw: String): String? {
        if(raw.length > 8192) return null
        val lines = raw.split("\r\n"); if(lines.firstOrNull() != "M-SEARCH * HTTP/1.1") return null
        val h = lines.drop(1).mapNotNull { val i = it.indexOf(':'); if(i<1) null else it.substring(0,i).lowercase(java.util.Locale.ROOT) to it.substring(i+1).trim() }.toMap()
        if(h["man"] != "\"ssdp:discover\"" || h["host"] != "$GROUP:$SSDP") return null
        return h["st"]
    }
    fun response(uuid: String, target: String, location: String) = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=120\r\nEXT:\r\nLOCATION: $location\r\nSERVER: Android/1 UPnP/1.0 AirBridge/3.0\r\nST: $target\r\nUSN: ${usn(uuid,target)}\r\n\r\n"
    fun notify(uuid: String, target: String, location: String, alive: Boolean) = "NOTIFY * HTTP/1.1\r\nHOST: $GROUP:$SSDP\r\n${if(alive) "CACHE-CONTROL: max-age=120\r\nLOCATION: $location\r\nSERVER: Android/1 UPnP/1.0 AirBridge/3.0\r\n" else ""}NT: $target\r\nNTS: ssdp:${if(alive) "alive" else "byebye"}\r\nUSN: ${usn(uuid,target)}\r\n\r\n"
}
