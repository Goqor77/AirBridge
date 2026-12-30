package io.github.jqssun.airplay.dlna

import java.net.*
import java.io.*
import java.util.concurrent.atomic.AtomicBoolean

/** Foreground LAN-only discovery and HTTP/SOAP control. Bounded same-peer GENA callbacks. */
internal class DlnaServer(private val address:Inet4Address, private val prefix:Int, private val uuid:String, private val name:String, private val control:(String,DlnaProtocol.Action)->Reply, private val onReady:()->Unit, private val onFailure:()->Unit, private val snapshot:(String)->Map<String,String>) {
    data class Reply(val status:Int,val body:String,val headers:Map<String,String> = emptyMap())
    private val events=DlnaEvents(address,prefix,snapshot)
    private val alive=AtomicBoolean(true)
    @Volatile private var http:ServerSocket?=null
    @Volatile private var ssdp:MulticastSocket?=null
    @Volatile private var client:Socket?=null
    private val location="http://${address.hostAddress}:${DlnaProtocol.PORT}/device.xml"
    private val group=InetSocketAddress(DlnaProtocol.GROUP,DlnaProtocol.SSDP)
    private val targets=DlnaProtocol.targets(uuid)
    fun start() { Thread({run()},"AirBridge-DLNA").start() }
    fun close() { alive.set(false); events.close(); runCatching { http?.close() }; runCatching { client?.close() }; /* SSDP loop sends byebye before closing */ }
    private fun run() {
        try {
            ServerSocket().use { server ->
                http=server; if(!alive.get()) return
                server.reuseAddress=true; server.bind(InetSocketAddress(address,DlnaProtocol.PORT),8)
                val iface=NetworkInterface.getByInetAddress(address) ?: error("No interface")
                val multicast=MulticastSocket(null); ssdp=multicast
                multicast.reuseAddress=true; multicast.bind(InetSocketAddress(DlnaProtocol.SSDP)); multicast.networkInterface=iface; multicast.timeToLive=1; multicast.soTimeout=500
                multicast.joinGroup(group,iface)
                if(!alive.get()) { multicast.close(); return }
                Thread({discovery(multicast,iface)},"AirBridge-SSDP").start()
                events.start();onReady()
                while(alive.get()) {
                    server.accept().use { socket ->
                        client=socket
                        try { if(alive.get() && (socket.inetAddress as? Inet4Address)?.let{DlnaProtocol.sameLan(address,it,prefix)}==true) handle(socket) } catch(_:Exception) {} finally {client=null}
                    }
                }
            }
        } catch(_:Exception) { if(alive.getAndSet(false)) onFailure(); runCatching{ssdp?.close()} }
        finally { close() }
    }
    private fun discovery(s:MulticastSocket,iface:NetworkInterface) {
        fun send(raw:String,to:SocketAddress) { val bytes=raw.toByteArray(Charsets.US_ASCII); s.send(DatagramPacket(bytes,bytes.size,to)) }
        fun advertise(active:Boolean) { targets.forEach { send(DlnaProtocol.notify(uuid,it,location,active),group) } }
        try {
            advertise(true); var last=System.nanoTime(); var lastResponse=0L
            while(alive.get()) {
                if(System.nanoTime()-last>60_000_000_000L) { advertise(true); last=System.nanoTime() }
                val p=DatagramPacket(ByteArray(8192),8192)
                try{s.receive(p)}catch(_:SocketTimeoutException){continue}
                val src=p.address as? Inet4Address ?: continue
                if(!DlnaProtocol.sameLan(address,src,prefix))continue
                val target=DlnaProtocol.searchTarget(String(p.data,p.offset,p.length,Charsets.US_ASCII))?:continue
                // Bound multicast response amplification and discovery load.
                val now=System.nanoTime(); if(now-lastResponse<100_000_000L)continue; lastResponse=now
                (if(target=="ssdp:all")targets else targets.filter{it==target}).forEach{send(DlnaProtocol.response(uuid,it,location),p.socketAddress)}
            }
        } catch(_:Exception) { if(alive.getAndSet(false)){onFailure();runCatching{http?.close()}} }
        finally { runCatching{advertise(false)};runCatching{s.leaveGroup(group,iface)};s.close() }
    }
    private fun handle(socket:Socket) {
        socket.soTimeout=2000
        val input=socket.getInputStream().buffered(); val deadline=System.nanoTime()+4_000_000_000L
        val bounded=object:FilterInputStream(input){override fun read():Int{if(System.nanoTime()>deadline)throw IOException("Deadline");return super.read()};override fun read(b:ByteArray,off:Int,len:Int):Int{if(System.nanoTime()>deadline)throw IOException("Deadline");return super.read(b,off,len)}}
        val r=DlnaProtocol.readRequest(bounded)
        val scpd=DlnaServices.service(r.path,"scpd.xml");val service=DlnaServices.service(r.path,"control")
        val reply=when {
            r.method=="GET" && r.path=="/device.xml" -> Reply(200,DlnaServices.description(uuid,name))
            r.method=="GET" && scpd!=null -> Reply(200,DlnaServices.scpd(scpd))
            r.method=="POST" && service!=null -> {
                val action=DlnaProtocol.soap(r.body,service,r.headers["soapaction"])
                when {action==null -> Reply(500,DlnaProtocol.fault(402,"Invalid Args")); !DlnaServices.known(service,action)->Reply(500,DlnaProtocol.fault(401,"Invalid Action")); !DlnaServices.valid(service,action)->Reply(500,DlnaProtocol.fault(402,"Invalid Args"));else->control(service,action)}
            }
            r.method=="SUBSCRIBE" || r.method=="UNSUBSCRIBE" -> {
                val ev=DlnaServices.service(r.path,"event")
                if(ev==null)Reply(404,"") else {val response=events.request(socket.inetAddress as Inet4Address,ev,r.method,r.headers);Reply(response.status,"",response.headers)}
            }
            else -> Reply(404,"")
        }
        val body=reply.body.toByteArray(Charsets.UTF_8);val reason=when(reply.status){200->"OK";400->"Bad Request";412->"Precondition Failed";503->"Service Unavailable";500->"Internal Server Error";501->"Not Implemented";else->"Not Found"}
        val out=socket.getOutputStream();out.write("HTTP/1.1 ${reply.status} $reason\r\nCONTENT-TYPE: text/xml; charset=\"utf-8\"\r\nCONTENT-LENGTH: ${body.size}\r\nCONNECTION: close\r\n${reply.headers.entries.joinToString(""){"${it.key}: ${it.value}\r\n"}}EXT:\r\n\r\n".toByteArray(Charsets.US_ASCII));out.write(body);out.flush()
    }
}
