package java.io

import app.civilight.pro.core.jvm.MemoryDisk

abstract class OutputStream : Closeable {
    abstract fun write(b: Int)
    open fun write(b: ByteArray) = write(b, 0, b.size)
    open fun write(b: ByteArray, off: Int, len: Int) {
        checkRange(b.size, off, len)
        for (i in off until off + len) write(b[i].toInt())
    }
    open fun flush() {}
    override fun close() {}
}

open class ByteArrayOutputStream(size: Int = 32) : OutputStream() {
    protected var buf = ByteArray(maxOf(size, 16))
    protected var count = 0

    private fun room(extra: Int) {
        if (count + extra <= buf.size) return
        buf = buf.copyOf(maxOf(count + extra, minOf(buf.size.toLong() * 2, Int.MAX_VALUE - 8L).toInt()))
    }

    override fun write(b: Int) { room(1); buf[count++] = b.toByte() }
    override fun write(b: ByteArray, off: Int, len: Int) {
        checkRange(b.size, off, len)
        room(len)
        b.copyInto(buf, count, off, off + len)
        count += len
    }
    fun writeBytes(b: ByteArray) = write(b, 0, b.size)
    fun writeTo(out: OutputStream) = out.write(buf, 0, count)
    fun reset() { count = 0 }
    fun size(): Int = count
    fun toByteArray(): ByteArray = buf.copyOf(count)
    override fun toString(): String = buf.decodeToString(0, count)
}

/** 닫을 때 먼저 내보내고([flush]) 안쪽도 닫는다. */
open class FilterOutputStream(protected val out: OutputStream) : OutputStream() {
    override fun write(b: Int) = out.write(b)
    override fun flush() = out.flush()
    override fun close() { try { flush() } finally { out.close() } }
}

open class BufferedOutputStream(out: OutputStream, size: Int = 8192) : FilterOutputStream(out) {
    private val buf = ByteArray(size)
    private var count = 0

    private fun drain() { if (count > 0) { out.write(buf, 0, count); count = 0 } }

    override fun write(b: Int) { if (count == buf.size) drain(); buf[count++] = b.toByte() }
    override fun write(b: ByteArray, off: Int, len: Int) {
        checkRange(b.size, off, len)
        if (len >= buf.size) { drain(); out.write(b, off, len); return }
        if (len > buf.size - count) drain()
        b.copyInto(buf, count, off, off + len)
        count += len
    }
    override fun flush() { drain(); out.flush() }
}

/** [sync]는 할 일이 없다 — 메모리 디스크에는 이미 다 쓰여 있다. */
class FileDescriptor internal constructor(private val open: () -> Boolean) {
    fun valid(): Boolean = open()
    fun sync() { if (!open()) throw IOException("sync failed") }
}

/** 열면 바로 비운다([append]면 뒤에 잇는다). 바뀐 것은 닫을 때 한 번 알린다([MemoryDisk]). */
open class FileOutputStream(file: File, private val append: Boolean = false) : OutputStream() {
    constructor(name: String, append: Boolean = false) : this(File(name), append)

    private val path = file.path
    private val node: MemoryDisk.Data
    private var pos = 0
    private var open = true
    private var dirty: Boolean

    init {
        val old = MemoryDisk.find(path)
        if (file.isDirectory) throw FileNotFoundException("$path (Is a directory)")
        node = MemoryDisk.create(path) ?: throw FileNotFoundException("$path (No such file or directory)")
        dirty = old == null || !append
        if (!append) node.truncate()
    }

    val fd: FileDescriptor = FileDescriptor { open }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
    override fun write(b: ByteArray, off: Int, len: Int) {
        if (!open) throw IOException("Stream Closed")
        checkRange(b.size, off, len)
        if (len == 0) return
        node.write(if (append) node.size else pos, b, off, len)
        pos += len
        dirty = true
    }
    override fun close() {
        if (!open) return
        open = false
        if (dirty) MemoryDisk.wrote(path, node)
    }
}
