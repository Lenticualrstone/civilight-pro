package java.util.zip

import java.io.IOException

open class ZipException(message: String? = null) : IOException(message)
class DataFormatException(message: String? = null) : Exception(message)

interface Checksum {
    val value: Long
    fun update(b: Int)
    fun update(b: ByteArray, off: Int, len: Int)
    fun update(b: ByteArray) = update(b, 0, b.size)
    fun reset()
}

/** CRC-32(다항식 0xEDB88320). */
class CRC32 : Checksum {
    private var c = -1

    override val value: Long get() = c.inv().toLong() and 0xFFFFFFFFL
    override fun update(b: Int) { c = Table[(c xor b) and 0xFF] xor (c ushr 8) }
    override fun update(b: ByteArray, off: Int, len: Int) {
        var x = c
        for (i in off until off + len) x = Table[(x xor b[i].toInt()) and 0xFF] xor (x ushr 8)
        c = x
    }
    override fun reset() { c = -1 }

    private companion object {
        val Table = IntArray(256) { n -> var c = n; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }; c }
    }
}
