package java.io

import java.nio.channels.FileChannel
import app.civilight.pro.core.jvm.MemoryDisk

abstract class InputStream : Closeable {
    abstract fun read(): Int
    open fun read(b: ByteArray): Int = read(b, 0, b.size)
    open fun read(b: ByteArray, off: Int, len: Int): Int {
        checkRange(b.size, off, len)
        if (len == 0) return 0
        val first = read()
        if (first == -1) return -1
        b[off] = first.toByte()
        var n = 1
        while (n < len) { val c = read(); if (c == -1) break; b[off + n++] = c.toByte() }
        return n
    }

    open fun available(): Int = 0

    open fun skip(n: Long): Long {
        val buf = ByteArray(minOf(8192L, maxOf(n, 1L)).toInt())
        var left = n
        while (left > 0) { val r = read(buf, 0, minOf(left, buf.size.toLong()).toInt()); if (r < 0) break; left -= r }
        return maxOf(n - left, 0L).let { if (n <= 0) 0L else it }
    }

    open fun readAllBytes(): ByteArray = readNBytes(Int.MAX_VALUE)

    /** 많아야 [len]바이트. 끝나면 거기까지만. */
    open fun readNBytes(len: Int): ByteArray {
        require(len >= 0) { "len < 0" }
        val out = ByteArrayOutputStream()
        val buf = ByteArray(minOf(len, 8192))
        var left = len
        while (left > 0) { val n = read(buf, 0, minOf(left, buf.size)); if (n < 0) break; out.write(buf, 0, n); left -= n }
        return out.toByteArray()
    }

    open fun readNBytes(b: ByteArray, off: Int, len: Int): Int {
        checkRange(b.size, off, len)
        var n = 0
        while (n < len) { val r = read(b, off + n, len - n); if (r < 0) break; n += r }
        return n
    }

    open fun transferTo(out: OutputStream): Long {
        val buf = ByteArray(8192)
        var total = 0L
        while (true) { val n = read(buf, 0, buf.size); if (n < 0) return total; out.write(buf, 0, n); total += n }
    }

    override fun close() {}
}

internal fun checkRange(size: Int, off: Int, len: Int) {
    if (off < 0 || len < 0 || off > size - len) throw IndexOutOfBoundsException("Range [$off, $off + $len) out of bounds for length $size")
}

open class ByteArrayInputStream(private val buf: ByteArray, offset: Int, length: Int) : InputStream() {
    constructor(buf: ByteArray) : this(buf, 0, buf.size)

    private var pos = offset
    private val end = minOf(offset + length, buf.size)

    override fun read(): Int = if (pos < end) buf[pos++].toInt() and 0xFF else -1
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        checkRange(b.size, off, len)
        if (pos >= end) return -1
        val n = minOf(len, end - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }
    override fun available(): Int = end - pos
    override fun skip(n: Long): Long { val k = n.coerceIn(0L, (end - pos).toLong()); pos += k.toInt(); return k }
}

/** 다른 입력을 거쳐 읽는다. 물려받아 [read]를 바꾸면 지나가는 바이트를 볼 수 있다. */
open class FilterInputStream(protected val `in`: InputStream) : InputStream() {
    override fun read(): Int = `in`.read()
    override fun read(b: ByteArray): Int = read(b, 0, b.size)
    override fun read(b: ByteArray, off: Int, len: Int): Int = `in`.read(b, off, len)
    override fun skip(n: Long): Long = `in`.skip(n)
    override fun available(): Int = `in`.available()
    override fun close() = `in`.close()
}

open class BufferedInputStream(input: InputStream, size: Int = 8192) : FilterInputStream(input) {
    private val buf = ByteArray(size)
    private var pos = 0
    private var end = 0

    private fun fill(): Boolean {
        val n = `in`.read(buf, 0, buf.size)
        pos = 0
        end = maxOf(n, 0)
        return n > 0
    }

    override fun read(): Int = if (pos < end || fill()) buf[pos++].toInt() and 0xFF else -1
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        checkRange(b.size, off, len)
        if (len == 0) return 0
        if (pos >= end && !fill()) return -1
        val n = minOf(len, end - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }
    override fun skip(n: Long): Long = if (pos < end) minOf(n, (end - pos).toLong()).coerceAtLeast(0).also { pos += it.toInt() } else `in`.skip(n)
    override fun available(): Int = end - pos + `in`.available()
}

/** 연 뒤에 그 파일이 지워지거나 다른 파일로 바뀌어도 열 때의 파일을 끝까지 읽는다(실제와 같음). */
open class FileInputStream(file: File) : InputStream() {
    constructor(name: String) : this(File(name))

    private val node = when (val n = MemoryDisk.find(file.path)) {
        is MemoryDisk.Data -> if (n.readable) n else throw FileNotFoundException("${file.path} (Permission denied)")
        null -> throw FileNotFoundException("${file.path} (No such file or directory)")
        else -> throw FileNotFoundException("${file.path} (Is a directory)")
    }
    private var pos = 0
    private var open = true

    private fun ready() { if (!open) throw IOException("Stream Closed") }

    /** 파일의 크기를 묻는 데만 쓴다. */
    val channel: FileChannel get() = FileChannel { ready(); node.size.toLong() }

    override fun read(): Int { ready(); return if (pos < node.size) node.data[pos++].toInt() and 0xFF else -1 }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        ready()
        checkRange(b.size, off, len)
        if (len == 0) return 0
        if (pos >= node.size) return -1
        val n = minOf(len, node.size - pos)
        node.data.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }
    override fun available(): Int { ready(); return maxOf(node.size - pos, 0) }
    override fun skip(n: Long): Long { ready(); val k = n.coerceIn(0L, maxOf(node.size - pos, 0).toLong()); pos += k.toInt(); return k }
    override fun close() { open = false }
}
