package java.util.zip

import app.civilight.pro.core.jvm.localTime
import app.civilight.pro.core.jvm.nowMillis
import java.io.EOFException
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.checkRange

/** 크기 · CRC를 아직 모르면 -1. */
open class ZipEntry(val name: String) {
    init { require(name.length <= 0xFFFF) { "entry name too long" } }

    var method: Int = -1
    var size: Long = -1
    var compressedSize: Long = -1
    var crc: Long = -1
        set(v) { require(v in 0..0xFFFFFFFFL) { "invalid entry crc-32" }; field = v }
    var time: Long = -1
    var comment: String? = null
    var extra: ByteArray? = null
    val isDirectory: Boolean get() = name.endsWith("/")
    override fun toString(): String = name

    companion object {
        const val STORED: Int = 0
        const val DEFLATED: Int = 8
    }
}

private const val LOCAL = 0x04034b50L
private const val CENTRAL = 0x02014b50L
private const val END = 0x06054b50L
private const val DATA = 0x08074b50L

/**
 * zip을 앞에서부터 차례로 읽는다(가운데 목록은 보지 않음 — 실제와 같음). 읽다가 만난 잘못은 모두 [IOException]의 갈래다:
 * 도중에 끝나면 [EOFException], 깨졌으면 [ZipException]. ZIP64는 모른다.
 */
open class ZipInputStream(input: InputStream) : FilterInputStream(input) {
    /** 앞서 당겨 둔 압축 바이트. 다음 항목이 이어 쓴다. */
    private var buf = ByteArray(512)
    private var pos = 0
    private var end = 0

    private var entry: ZipEntry? = null
    private var flags = 0
    private var inflate: Inflate? = null
    private var left = 0L
    private var packed = 0L
    private var size = 0L
    private val crc = CRC32()
    private var over = true
    private var closed = false

    private fun pull(): Int {
        if (pos == end) { if (buf.size != 512) buf = ByteArray(512); end = maxOf(`in`.read(buf, 0, buf.size), 0); pos = 0; if (end == 0) return -1 }
        packed++
        return buf[pos++].toInt() and 0xFF
    }

    /** 다 차지 못하면 null. */
    private fun take(n: Int): ByteArray? {
        val out = ByteArray(n)
        for (i in 0 until n) { val b = pull(); if (b < 0) return null; out[i] = b.toByte() }
        return out
    }

    private fun need(n: Int): ByteArray = take(n) ?: throw EOFException()

    /** 앞 항목의 남은 것을 건너뛰고 다음 항목으로. 더 없으면 null. */
    val nextEntry: ZipEntry?
        get() {
            ready()
            if (entry != null) closeEntry()
            crc.reset()
            inflate = null
            val h = take(30) ?: return null
            if (h.u32(0) != LOCAL) return null
            flags = h.u16(6)
            if (flags and 1 != 0) throw ZipException("encrypted ZIP entry not supported")
            val e = ZipEntry(need(h.u16(26)).decodeToString())
            val more = h.u16(28)
            if (more > 0) e.extra = need(more)
            e.method = h.u16(8)
            if (flags and 8 != 0) {
                if (e.method != ZipEntry.DEFLATED) throw ZipException("only DEFLATED entries can have EXT descriptor")
            } else {
                e.crc = h.u32(14)
                e.compressedSize = h.u32(18)
                e.size = h.u32(22)
            }
            packed = 0
            size = 0
            left = e.size
            if (e.method == ZipEntry.DEFLATED) inflate = Inflate(::pull)
            entry = e
            over = false
            return e
        }

    override fun read(): Int { val one = ByteArray(1); return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        ready()
        checkRange(b.size, off, len)
        if (len == 0) return 0
        val e = entry
        if (e == null || over) return -1
        val n = when (e.method) {
            ZipEntry.DEFLATED -> try {
                inflate!!.read(b, off, len)
            } catch (x: DataFormatException) {
                throw ZipException(x.message ?: "Invalid ZLIB data format")
            }
            ZipEntry.STORED -> if (left <= 0) -1 else {
                val want = minOf(len.toLong(), left).toInt()
                var k = 0
                while (k < want) { val c = pull(); if (c < 0) { if (k == 0) throw ZipException("unexpected EOF"); break }; b[off + k++] = c.toByte() }
                left -= k
                k
            }
            else -> throw ZipException("invalid compression method")
        }
        if (n < 0) { over = true; if (e.method == ZipEntry.DEFLATED) check(e); return -1 }
        crc.update(b, off, n)
        size += n
        if (e.method == ZipEntry.STORED && left == 0L) check(e)
        return n
    }

    /** 다 읽은 항목이 적힌 크기 · CRC와 맞는지. */
    private fun check(e: ZipEntry) {
        if (e.method == ZipEntry.DEFLATED && flags and 8 != 0) {
            val used = packed
            var d = need(16)
            // 앞 표시(PK\7\8)는 없을 수도 있다. 없으면 네 바이트를 더 당긴 것이니 돌려놓는다.
            if (d.u32(0) != DATA) {
                buf = d.copyOfRange(12, 16) + buf.copyOfRange(pos, end)
                pos = 0
                end = buf.size
                d = ByteArray(4) + d
            }
            e.crc = d.u32(4)
            e.compressedSize = d.u32(8)
            e.size = d.u32(12)
            packed = used
        }
        if (e.method == ZipEntry.DEFLATED) {
            if (e.size != size) throw ZipException("invalid entry size (expected ${e.size} but got $size bytes)")
            if (e.compressedSize != packed) throw ZipException("invalid entry compressed size (expected ${e.compressedSize} but got $packed bytes)")
        }
        if (e.crc != crc.value) throw ZipException("invalid entry CRC (expected 0x${e.crc.toString(16)} but got 0x${crc.value.toString(16)})")
    }

    fun closeEntry() {
        ready()
        val skip = ByteArray(512)
        while (read(skip, 0, skip.size) >= 0) { /* 끝까지 */ }
        over = true
    }

    override fun available(): Int = if (over) 0 else 1
    override fun close() { if (!closed) { closed = true; `in`.close() } }
    private fun ready() { if (closed) throw IOException("Stream closed") }
}

/**
 * 실제와 다른 점: 항목을 닫을 때까지 모아 두었다가 크기 · CRC를 앞머리에 적는다(실제는 DEFLATED 항목 뒤에 따로 적음). 푸는 쪽은 둘 다 읽는다.
 */
open class ZipOutputStream(out: OutputStream) : FilterOutputStream(out) {
    private class Written(val entry: ZipEntry, val name: ByteArray, val time: Long, val at: Long)

    private val done = ArrayList<Written>()
    private val names = HashSet<String>()
    private var entry: ZipEntry? = null
    private var body = java.io.ByteArrayOutputStream()
    private var at = 0L
    private var finished = false
    private var closed = false
    private var method = ZipEntry.DEFLATED

    fun setMethod(method: Int) {
        require(method == ZipEntry.DEFLATED || method == ZipEntry.STORED) { "invalid compression method" }
        this.method = method
    }

    /** 세기는 하나뿐이다. */
    fun setLevel(level: Int) { require(level in -1..9) { "invalid compression level" } }

    fun putNextEntry(e: ZipEntry) {
        ready()
        if (entry != null) closeEntry()
        if (e.method == -1) e.method = method
        when (e.method) {
            ZipEntry.STORED -> {
                if (e.size == -1L) e.size = e.compressedSize else if (e.compressedSize == -1L) e.compressedSize = e.size
                else if (e.size != e.compressedSize) throw ZipException("STORED entry where compressed != uncompressed size")
                if (e.size == -1L || e.crc == -1L) throw ZipException("STORED entry missing size, compressed size, or crc-32")
            }
            ZipEntry.DEFLATED -> {}
            else -> throw ZipException("unsupported compression method")
        }
        if (!names.add(e.name)) throw ZipException("duplicate entry: ${e.name}")
        entry = e
        body = java.io.ByteArrayOutputStream()
    }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
    override fun write(b: ByteArray, off: Int, len: Int) {
        ready()
        checkRange(b.size, off, len)
        val e = entry ?: throw ZipException("no current ZIP entry")
        if (e.method == ZipEntry.STORED && body.size() + len > e.size) throw ZipException("attempt to write past end of STORED entry")
        body.write(b, off, len)
    }

    fun closeEntry() {
        ready()
        val e = entry ?: return
        val plain = body.toByteArray()
        val sum = CRC32().apply { update(plain) }.value
        if (e.method == ZipEntry.STORED) {
            if (e.size != plain.size.toLong()) throw ZipException("invalid entry size (expected ${e.size} but got ${plain.size} bytes)")
            if (e.crc != sum) throw ZipException("invalid entry crc-32 (expected 0x${e.crc.toString(16)} but got 0x${sum.toString(16)})")
        }
        val data = if (e.method == ZipEntry.STORED) plain else Deflate.pack(plain)
        e.size = plain.size.toLong()
        e.compressedSize = data.size.toLong()
        e.crc = sum
        val name = e.name.encodeToByteArray()
        val w = Written(e, name, stamp(if (e.time == -1L) nowMillis().also { e.time = it } else e.time), at)
        put(LOCAL, 4)
        common(w)
        put(0, 2)
        emit(name)
        emit(data)
        done += w
        entry = null
        body = java.io.ByteArrayOutputStream()
    }

    /** 앞머리와 가운데 목록이 함께 쓰는 칸들. 이름은 늘 UTF-8. */
    private fun common(w: Written) {
        put(20, 2)
        put(0x0800, 2)
        put(w.entry.method.toLong(), 2)
        put(w.time, 4)
        put(w.entry.crc, 4)
        put(w.entry.compressedSize, 4)
        put(w.entry.size, 4)
        put(w.name.size.toLong(), 2)
    }

    /** 가운데 목록과 맺음 표시를 쓴다. 바깥 흐름은 닫지 않는다. */
    fun finish() {
        ready()
        if (finished) return
        if (entry != null) closeEntry()
        if (done.size > 0xFFFF) throw ZipException("too many entries in ZIP file")
        val start = at
        for (w in done) {
            put(CENTRAL, 4)
            put(20, 2)
            common(w)
            put(0, 2); put(0, 2); put(0, 2); put(0, 2); put(0, 4)   // 덧붙임 · 말 · 디스크 · 속성 둘
            put(w.at, 4)
            emit(w.name)
        }
        val size = at - start
        if (at > 0xFFFFFFFFL) throw ZipException("ZIP file too large")
        put(END, 4)
        put(0, 2); put(0, 2)
        put(done.size.toLong(), 2); put(done.size.toLong(), 2)
        put(size, 4); put(start, 4)
        put(0, 2)
        finished = true
    }

    override fun flush() = out.flush()
    override fun close() {
        if (closed) return
        try { finish() } finally { closed = true; out.close() }
    }

    private fun put(v: Long, n: Int) = emit(ByteArray(n) { (v ushr (8 * it)).toByte() })
    private fun emit(b: ByteArray) { out.write(b, 0, b.size); at += b.size }
    private fun ready() { if (closed) throw IOException("Stream closed") }

    /** 기기 시간대의 DOS 시각(두 초 단위, 1980년부터). */
    private fun stamp(ms: Long): Long {
        val (y, mo, d, h, mi) = localTime(ms)
        val s = localTime(ms)[5]
        if (y < 1980) return (1L shl 21) or (1L shl 16)
        return ((y - 1980L) shl 25) or (mo.toLong() shl 21) or (d.toLong() shl 16) or (h.toLong() shl 11) or (mi.toLong() shl 5) or (s shr 1).toLong()
    }
}

private fun ByteArray.u16(i: Int): Int = (this[i].toInt() and 0xFF) or ((this[i + 1].toInt() and 0xFF) shl 8)
private fun ByteArray.u32(i: Int): Long = u16(i).toLong() or (u16(i + 2).toLong() shl 16)
