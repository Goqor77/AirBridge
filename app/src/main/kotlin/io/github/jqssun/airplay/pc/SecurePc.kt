package io.github.jqssun.airplay.pc

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** ABPC2: high-entropy one-use PSK, mutual challenge authentication, AES-256-GCM records.
 * No ABPC1 fallback. Not an independently audited protocol. */
internal object SecurePc {
    private val random = SecureRandom()
    private val magic = "ABPC2".toByteArray(Charsets.US_ASCII)
    const val VIDEO = 1
    const val AUDIO = 2
    const val MAX_AUDIO = 32768
    data class Record(val type: Int, val data: ByteArray)
    private fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key,"HmacSHA256")); parts.forEach { update(it) }; doFinal()
    }
    private fun label(s: String) = s.toByteArray(Charsets.US_ASCII)
    private fun psk(token: String): ByteArray {
        require(token.matches(Regex("[0-9a-f]{32}")))
        return ByteArray(16) { token.substring(it*2,it*2+2).toInt(16).toByte() }
    }
    private fun read(input: DataInputStream,n: Int) = ByteArray(n).also(input::readFully)
    private fun nonce() = ByteArray(32).also(random::nextBytes)
    fun accept(input: DataInputStream, output: DataOutputStream, token: String): Reader {
        val key=psk(token)
        try {
            if(!MessageDigest.isEqual(read(input,5),magic)) throw IOException("Protocol version")
            val client=read(input,32); val server=nonce()
            output.write(server);output.write(hmac(key,label("server"),magic,client,server));output.flush()
            if(!MessageDigest.isEqual(read(input,32),hmac(key,label("client"),magic,client,server))) throw IOException("Authentication failed")
            output.write(hmac(key,label("ready"),magic,client,server));output.flush()
            return Reader(hmac(key,label("stream"),magic,client,server))
        } finally { key.fill(0) }
    }
    internal fun connect(input: DataInputStream,output: DataOutputStream,token:String): Writer {
        val key=psk(token)
        try {
            val client=nonce();output.write(magic);output.write(client);output.flush()
            val server=read(input,32)
            if(!MessageDigest.isEqual(read(input,32),hmac(key,label("server"),magic,client,server))) throw IOException("Wrong TV or code")
            output.write(hmac(key,label("client"),magic,client,server));output.flush()
            if(!MessageDigest.isEqual(read(input,32),hmac(key,label("ready"),magic,client,server))) throw IOException("Receiver not ready")
            return Writer(hmac(key,label("stream"),magic,client,server))
        } finally {key.fill(0)}
    }
    private fun crypt(mode:Int,key:ByteArray,seq:Long,header:ByteArray,data:ByteArray):ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,ByteBuffer.allocate(12).putInt(0).putLong(seq).array()));updateAAD(header);doFinal(data)
    }
    private fun valid(type:Int,size:Int) = when(type){VIDEO->size in 4..PcProtocol.MAX_FRAME; AUDIO->size in 7..MAX_AUDIO; else->false}
    class Reader(private val key:ByteArray):AutoCloseable {
        private var sequence=0L
        fun read(input:DataInputStream):Record? {
            val type=input.read();if(type<0)return null
            val size=input.readInt();if(!valid(type,size)||sequence==Long.MAX_VALUE)throw IOException("Record length or type")
            val header=ByteBuffer.allocate(5).put(type.toByte()).putInt(size).array()
            val data=try{crypt(Cipher.DECRYPT_MODE,key,sequence,header,SecurePc.read(input,size+16))}catch(e:java.security.GeneralSecurityException){throw IOException("Record authentication failed",e)}
            sequence++;return Record(type,data)
        }
        override fun close(){key.fill(0)}
    }
    class Writer(private val key:ByteArray):AutoCloseable {
        private var sequence=0L
        fun write(output:DataOutputStream,type:Int,data:ByteArray){
            require(valid(type,data.size)&&sequence<Long.MAX_VALUE)
            val header=ByteBuffer.allocate(5).put(type.toByte()).putInt(data.size).array()
            output.write(header);output.write(crypt(Cipher.ENCRYPT_MODE,key,sequence,header,data));output.flush();sequence++
        }
        override fun close(){key.fill(0)}
    }
    fun audioFormat(data:ByteArray):Pair<Int,Int>? {
        if(data.size<7)return null
        val rate=ByteBuffer.wrap(data).int;val channels=data[4].toInt()
        return if(rate in listOf(44100,48000)&&channels in 1..2&&(data.size-5)%(channels*2)==0) rate to channels else null
    }
}
