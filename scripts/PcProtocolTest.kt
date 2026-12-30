package io.github.jqssun.airplay.pc
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
fun main() {
    var checks = 0
    fun verify(ok: Boolean) { check(ok); checks++ }
    fun reader(bytes: ByteArray) = DataInputStream(ByteArrayInputStream(bytes))
    fun packet(length: Int, body: ByteArray = byteArrayOf()): ByteArray = ByteArrayOutputStream().also { DataOutputStream(it).use { out -> out.writeInt(length); out.write(body) } }.toByteArray()
    fun rejects(bytes: ByteArray) { verify(runCatching { PcProtocol.frame(reader(bytes)) }.exceptionOrNull() is IOException) }
    val tokens = (1..1000).map { PcProtocol.token() }
    verify(tokens.toSet().size == tokens.size)
    tokens.forEach { verify(it.matches(Regex("[a-f0-9]{32}"))) }
    val token = tokens.first()
    verify(PcProtocol.authenticate(reader(("ABPC1" + token).toByteArray()),token))
    verify(!PcProtocol.authenticate(reader(("ABPC0" + token).toByteArray()),token))
    verify(!PcProtocol.authenticate(reader(("ABPC1" + tokens[1]).toByteArray()),token))
    verify(runCatching { PcProtocol.authenticate(reader(byteArrayOf(1)),token) }.exceptionOrNull() is EOFException)
    val jpeg = byteArrayOf(-1,-40,10,20,-1,-39)
    verify(PcProtocol.frame(reader(packet(jpeg.size,jpeg)))!!.contentEquals(jpeg))
    verify(PcProtocol.frame(reader(byteArrayOf())) == null)
    for (n in listOf(Int.MIN_VALUE,-1,0,1,2,3,PcProtocol.MAX_FRAME+1,Int.MAX_VALUE)) rejects(packet(n))
    rejects(byteArrayOf(0,0)); rejects(packet(10,jpeg)); rejects(packet(4,byteArrayOf(0,1,2,3)))
    verify(PcProtocol.allowedSize(1280,720)); verify(!PcProtocol.allowedSize(1281,720)); verify(!PcProtocol.allowedSize(1280,721)); verify(!PcProtocol.allowedSize(-1,100)); verify(!PcProtocol.allowedSize(100,0))
    val large = ByteArray(PcProtocol.MAX_FRAME).apply { this[0]=-1; this[1]=-40; this[size-2]=-1; this[size-1]=-39 }
    verify(PcProtocol.frame(reader(packet(large.size,large)))!!.size == large.size)
    ServerSocket(0,1,java.net.InetAddress.getLoopbackAddress()).use { server ->
        server.soTimeout = 3000
        var failure: Throwable? = null
        val worker = thread {
            try { server.accept().use { socket ->
                socket.soTimeout = 3000
                val input = DataInputStream(socket.getInputStream())
                check(PcProtocol.authenticate(input,token)); socket.getOutputStream().write(1)
                repeat(2) { check(PcProtocol.frame(input)!!.contentEquals(jpeg)) }
                check(PcProtocol.frame(input)==null)
            } } catch(t: Throwable) { failure=t }
        }
        Socket(java.net.InetAddress.getLoopbackAddress(),server.localPort).use { socket ->
            socket.soTimeout=3000
            val out=socket.getOutputStream()
            ("ABPC1"+token).toByteArray().forEach { out.write(it.toInt()) }
            verify(socket.getInputStream().read()==1)
            repeat(2) { out.write(packet(jpeg.size,jpeg)) }; socket.shutdownOutput()
        }
        worker.join(5000); verify(!worker.isAlive && failure==null)
    }
    println("PASS: $checks protocol checks (including TCP loopback)")
}
