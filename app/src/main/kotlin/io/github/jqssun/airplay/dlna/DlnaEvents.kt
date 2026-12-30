package io.github.jqssun.airplay.dlna

import java.net.*
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Bounded UPnP GENA preview. Callback must be the exact subscribing LAN peer. */
internal class DlnaEvents(private val own:Inet4Address,private val prefix:Int,private val snapshot:(String)->Map<String,String>):AutoCloseable {
    data class Response(val status:Int,val headers:Map<String,String> = emptyMap())
    private data class Subscription(val sid:String,val peer:Inet4Address,val service:String,val callback:URI,var expiry:Long,var sequence:Long=0,var previous:String?=null)
    private val active=AtomicBoolean(true)
    private val entries=linkedMapOf<String,Subscription>()
    private val worker=Thread({loop()},"AirBridge-GENA").apply{isDaemon=true}
    fun start(){if(active.get())worker.start()}
    @Synchronized fun request(peer:Inet4Address,service:String,method:String,h:Map<String,String>):Response {
        val now=System.nanoTime();entries.values.removeAll{it.expiry<=now}
        if(!active.get())return Response(503)
        val sid=h["sid"]
        if(method=="UNSUBSCRIBE"){
            if(h.containsKey("nt")||h.containsKey("callback"))return Response(400)
            val item=entries[sid]?:return Response(412);if(item.peer!=peer||item.service!=service)return Response(412)
            entries.remove(sid);return Response(200)
        }
        val duration=timeout(h["timeout"])?:return Response(400)
        if(sid!=null){
            if(h.containsKey("nt")||h.containsKey("callback"))return Response(400)
            val item=entries[sid]?:return Response(412);if(item.peer!=peer||item.service!=service)return Response(412)
            item.expiry=now+duration*1_000_000_000L;return Response(200,mapOf("SID" to sid,"TIMEOUT" to "Second-$duration"))
        }
        if(h["nt"]?.lowercase(java.util.Locale.ROOT)!="upnp:event")return Response(412)
        val uri=callback(h["callback"],own,peer,prefix)?:return Response(412)
        if(entries.size>=8)return Response(503)
        val id="uuid:${UUID.randomUUID()}";entries[id]=Subscription(id,peer,service,uri,now+duration*1_000_000_000L)
        return Response(200,mapOf("SID" to id,"TIMEOUT" to "Second-$duration"))
    }
    @Synchronized private fun pending():List<Subscription>{val now=System.nanoTime();entries.values.removeAll{it.expiry<=now};return entries.values.map{it.copy()}}
    @Synchronized private fun completed(item:Subscription,body:String,ok:Boolean){val current=entries[item.sid]?:return;if(!ok){entries.remove(item.sid);return};current.previous=body;current.sequence=if(item.sequence==0xffffffffL)1 else item.sequence+1}
    private fun loop(){while(active.get()){
        for(item in pending()){
            if(!active.get())break
            val body=runCatching{propertySet(snapshot(item.service))}.getOrNull()?:continue
            if(body==item.previous)continue
            val ok=runCatching{notify(item,body)}.getOrDefault(false);completed(item,body,ok)
        }
        try{Thread.sleep(1000)}catch(_:InterruptedException){break}
    }}
    private fun notify(s:Subscription,body:String):Boolean{
        if(!active.get())return false
        // Use numeric IP and raw socket: no proxy, DNS, HTTP redirects or arbitrary host callbacks.
        val port=if(s.callback.port<0)80 else s.callback.port
        val path=s.callback.rawPath.ifEmpty{"/"}+(s.callback.rawQuery?.let{"?$it"}?:"")
        val data=body.toByteArray(Charsets.UTF_8)
        Socket().use{socket->socket.connect(InetSocketAddress(s.peer,port),800);socket.soTimeout=1000
            val header="NOTIFY $path HTTP/1.1\r\nHOST: ${s.peer.hostAddress}:$port\r\nCONTENT-TYPE: text/xml; charset=\"utf-8\"\r\nCONTENT-LENGTH: ${data.size}\r\nNT: upnp:event\r\nNTS: upnp:propchange\r\nSID: ${s.sid}\r\nSEQ: ${s.sequence}\r\nCONNECTION: close\r\n\r\n"
            socket.getOutputStream().apply{write(header.toByteArray(Charsets.US_ASCII));write(data);flush()}
            val input=socket.getInputStream();val line=StringBuilder();val deadline=System.nanoTime()+2_000_000_000L;while(line.length<256){if(!active.get()||System.nanoTime()>deadline)return false;val b=input.read();if(b<0)return false;if(b==10)break;line.append(b.toChar())};return line.toString().startsWith("HTTP/1.1 200 ")||line.toString().startsWith("HTTP/1.0 200 ")
        }
    }
    override fun close(){active.set(false);worker.interrupt();synchronized(this){entries.clear()}}
    companion object {
        fun timeout(raw:String?):Int?{if(raw==null||raw.equals("Second-infinite",true))return 300;if(!raw.startsWith("Second-",true))return null;return raw.substring(7).toLongOrNull()?.takeIf{it>0}?.coerceAtMost(300)?.toInt()}
        fun callback(raw:String?,own:Inet4Address,peer:Inet4Address,prefix:Int):URI?{
            if(raw==null||!raw.startsWith('<')||!raw.endsWith('>')||raw.length>2050)return null
            val uri=DlnaProtocol.mediaUri(raw.substring(1,raw.length-1),own,prefix)?:return null
            if(DlnaProtocol.ipv4(uri.host)!=peer||uri.toASCIIString().any{it.code !in 33..126})return null
            return uri
        }
        fun propertySet(fields:Map<String,String>)="""<?xml version="1.0"?><e:propertyset xmlns:e="urn:schemas-upnp-org:event-1-0">${fields.entries.joinToString(""){"<e:property><${it.key}>${DlnaProtocol.xml(it.value)}</${it.key}></e:property>"}}</e:propertyset>"""
    }
}
