package io.github.jqssun.airplay.pc
import java.io.*
import java.net.*
import kotlin.concurrent.thread
fun main(){
    var count=0
    fun verify(b:Boolean){check(b);count++}
    val token=PcProtocol.token()
    val jpeg=byteArrayOf(-1,-40,1,2,-1,-39)
    val pcm=java.nio.ByteBuffer.allocate(9).putInt(48000).put(2).putInt(0).array()
    ServerSocket(0,1,InetAddress.getLoopbackAddress()).use { s->
        var failure:Throwable?=null
        val worker=thread {try{s.accept().use{c->c.soTimeout=3000;val i=DataInputStream(c.getInputStream());val o=DataOutputStream(c.getOutputStream());SecurePc.accept(i,o,token).use{r->repeat(100){check(r.read(i)!!.data.contentEquals(jpeg));val a=r.read(i)!!;check(a.type==2&&a.data.contentEquals(pcm))};check(r.read(i)==null)}}}catch(t:Throwable){failure=t}}
        Socket(InetAddress.getLoopbackAddress(),s.localPort).use{c->c.soTimeout=3000;val i=DataInputStream(c.getInputStream());val o=DataOutputStream(c.getOutputStream());SecurePc.connect(i,o,token).use{w->repeat(100){w.write(o,1,jpeg);w.write(o,2,pcm)}}};worker.join(5000);verify(!worker.isAlive&&failure==null)
    }
    val key=ByteArray(32){it.toByte()};val out=ByteArrayOutputStream();SecurePc.Writer(key.copyOf()).use{it.write(DataOutputStream(out),1,jpeg)};val encrypted=out.toByteArray()
    verify(!encrypted.copyOfRange(5,5+jpeg.size).contentEquals(jpeg))
    for(i in encrypted.indices){val changed=encrypted.copyOf();changed[i]=(changed[i].toInt() xor 1).toByte();SecurePc.Reader(key.copyOf()).use{r->verify(runCatching{r.read(DataInputStream(ByteArrayInputStream(changed)))}.isFailure)}}
    SecurePc.Reader(key.copyOf()).use{r->val stream=DataInputStream(ByteArrayInputStream(encrypted+encrypted));verify(r.read(stream)!!.data.contentEquals(jpeg));verify(runCatching{r.read(stream)}.isFailure)}
    verify(SecurePc.audioFormat(pcm)==(48000 to 2));verify(SecurePc.audioFormat(byteArrayOf(1,2,3))==null)
    // Incorrect key must fail mutual authentication on both endpoints.
    ServerSocket(0,1,InetAddress.getLoopbackAddress()).use{s->var rejected=false;val worker=thread{s.accept().use{c->c.soTimeout=3000;rejected=runCatching{SecurePc.accept(DataInputStream(c.getInputStream()),DataOutputStream(c.getOutputStream()),token)}.isFailure}};Socket(InetAddress.getLoopbackAddress(),s.localPort).use{c->c.soTimeout=3000;verify(runCatching{SecurePc.connect(DataInputStream(c.getInputStream()),DataOutputStream(c.getOutputStream()),"00000000000000000000000000000000")}.isFailure)};worker.join(5000);verify(rejected&&!worker.isAlive)}
    println("PASS: $count secure PC assertions, including 200 authenticated records")
}
