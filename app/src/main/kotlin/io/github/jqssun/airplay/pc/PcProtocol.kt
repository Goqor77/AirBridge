package io.github.jqssun.airplay.pc

import java.io.DataInputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

/** ABPC1: fixed ASCII magic + 32 ASCII hex chars; ack 1; then big-endian JPEG lengths. */
internal object PcProtocol {
    const val PORT = 47831
    const val MAX_FRAME = 512 * 1024
    const val MAX_WIDTH = 1280
    const val MAX_HEIGHT = 720
    private val random = SecureRandom()
    fun token(): String = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun authenticate(input: DataInputStream, token: String): Boolean {
        val header = ByteArray(37)
        input.readFully(header)
        return MessageDigest.isEqual(header, ("ABPC1" + token).toByteArray(Charsets.US_ASCII))
    }
    fun frame(input: DataInputStream): ByteArray? {
        val first = input.read()
        if (first == -1) return null
        val length = (first shl 24) or (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 8) or input.readUnsignedByte()
        if (length !in 4..MAX_FRAME) throw IOException("Invalid frame length")
        val data = ByteArray(length)
        input.readFully(data)
        if (data[0] != 0xff.toByte() || data[1] != 0xd8.toByte() || data[length-2] != 0xff.toByte() || data[length-1] != 0xd9.toByte()) throw IOException("Invalid JPEG framing")
        return data
    }
    fun allowedSize(width: Int, height: Int) = width in 1..MAX_WIDTH && height in 1..MAX_HEIGHT
}
