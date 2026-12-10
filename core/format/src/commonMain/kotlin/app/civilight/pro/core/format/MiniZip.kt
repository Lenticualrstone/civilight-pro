package app.civilight.pro.core.format

/**
 * 공통(웹) zip 읽기 · 쓰기. 안드로이드는 `java.util.zip`([CvltArchive])을 그대로 쓰고, 이 코드는 웹에서 쓴다.
 * - 읽기: 가운데 목록(central directory)으로 항목을 찾는다 → `ZipOutputStream`의 데이터 서술자(bit 3) 항목도 읽힌다.
 *   STORED · DEFLATE. ZIP64 · 암호는 모른다(.cvlt 상한 512MB라 필요 없음).
 * - 쓰기: STORED만(압축 없음). `ZipInputStream`이 읽을 수 있게 크기 · CRC를 앞머리에 쓴다.
 * DEFLATE 풀기는 zlib의 puff.c(Mark Adler, zlib 라이선스)의 방식을 옮겼다.
 */
internal object MiniZip {
    class Item(val name: String, val data: ByteArray)

    // ── 쓰기 ────────────────────────────────────────────
    fun write(items: List<Item>): ByteArray {
        val out = ByteSink()
        val central = ByteSink()
        for (item in items) {
            val name = item.name.encodeToByteArray()
            val crc = Crc32.of(item.data)
            val offset = out.size
            out.u32(0x04034b50); out.u16(20); out.u16(FLAG_UTF8); out.u16(0)
            out.u16(0); out.u16(DOS_DATE_1980)
            out.u32(crc); out.u32(item.data.size.toLong()); out.u32(item.data.size.toLong())
            out.u16(name.size); out.u16(0); out.bytes(name); out.bytes(item.data)

            central.u32(0x02014b50); central.u16(20); central.u16(20); central.u16(FLAG_UTF8); central.u16(0)
            central.u16(0); central.u16(DOS_DATE_1980)
            central.u32(crc); central.u32(item.data.size.toLong()); central.u32(item.data.size.toLong())
            central.u16(name.size); central.u16(0); central.u16(0); central.u16(0); central.u16(0)
            central.u32(0); central.u32(offset.toLong()); central.bytes(name)
        }
        val cdOffset = out.size
        val cd = central.toByteArray()
        out.bytes(cd)
        out.u32(0x06054b50); out.u16(0); out.u16(0); out.u16(items.size); out.u16(items.size)
        out.u32(cd.size.toLong()); out.u32(cdOffset.toLong()); out.u16(0)
        return out.toByteArray()
    }

    // ── 읽기 ────────────────────────────────────────────
    class Entry(val name: String, val method: Int, val crc: Long, val compressedSize: Long, val size: Long, val localOffset: Long)

    /** 가운데 목록 순서(= 쓴 순서)대로. */
    fun entries(zip: ByteArray): List<Entry> {
        var eocd = -1
        var i = zip.size - 22
        val stop = maxOf(0, zip.size - 22 - 65_535)
        while (i >= stop) {
            if (zip.u32(i) == 0x06054b50L) { eocd = i; break }
            i--
        }
        if (eocd < 0) throw CvltIOException("zip 파일이 아니에요")
        val count = zip.u16(eocd + 10)
        var p = zip.u32(eocd + 16).toInt()
        val list = ArrayList<Entry>(count)
        repeat(count) {
            if (p < 0 || p + 46 > zip.size || zip.u32(p) != 0x02014b50L) throw CvltIOException("zip 목록이 깨졌어요")
            val flags = zip.u16(p + 8)
            if (flags and 1 != 0) throw CvltIOException("암호가 걸린 zip은 열 수 없어요")
            val method = zip.u16(p + 10)
            val crc = zip.u32(p + 16)
            val csize = zip.u32(p + 20)
            val usize = zip.u32(p + 24)
            val nameLen = zip.u16(p + 28)
            val extraLen = zip.u16(p + 30)
            val commentLen = zip.u16(p + 32)
            val local = zip.u32(p + 42)
            val name = zip.copyOfRange(p + 46, p + 46 + nameLen).decodeToString()
            list += Entry(name, method, crc, csize, usize, local)
            p += 46 + nameLen + extraLen + commentLen
        }
        return list
    }

    fun read(zip: ByteArray, e: Entry, maxSize: Long): ByteArray {
        if (e.size > maxSize) throw CvltIOException("파일이 너무 커요")
        val lo = e.localOffset.toInt()
        if (lo < 0 || lo + 30 > zip.size || zip.u32(lo) != 0x04034b50L) throw CvltIOException("zip 항목이 깨졌어요")
        val start = lo + 30 + zip.u16(lo + 26) + zip.u16(lo + 28)
        val end = start + e.compressedSize.toInt()
        if (end > zip.size || end < start) throw CvltIOException("zip 항목이 깨졌어요")
        val data = when (e.method) {
            0 -> zip.copyOfRange(start, end)
            8 -> Inflate.inflate(zip, start, end, e.size.toInt())
            else -> throw CvltIOException("모르는 압축 방식(${e.method})")
        }
        if (data.size.toLong() != e.size) throw CvltIOException("zip 항목 크기가 달라요: ${e.name}")
        if (Crc32.of(data) != e.crc) throw CvltIOException("zip 항목이 손상됐어요: ${e.name}")
        return data
    }

    private const val FLAG_UTF8 = 0x0800
    private const val DOS_DATE_1980 = 0x21

    private fun ByteArray.u16(i: Int): Int = (this[i].toInt() and 0xFF) or ((this[i + 1].toInt() and 0xFF) shl 8)
    private fun ByteArray.u32(i: Int): Long = (u16(i).toLong()) or (u16(i + 2).toLong() shl 16)
}

/** 늘어나는 바이트 버퍼(리틀 엔디언 쓰기). */
internal class ByteSink(initial: Int = 1024) {
    private var buf = ByteArray(initial)
    var size = 0
        private set

    private fun ensure(extra: Int) {
        if (size + extra <= buf.size) return
        var n = buf.size * 2
        while (n < size + extra) n *= 2
        buf = buf.copyOf(n)
    }

    fun byte(b: Int) { ensure(1); buf[size++] = b.toByte() }
    fun u16(v: Int) { byte(v and 0xFF); byte((v ushr 8) and 0xFF) }
    fun u32(v: Long) { u16((v and 0xFFFF).toInt()); u16(((v ushr 16) and 0xFFFF).toInt()) }
    fun bytes(b: ByteArray, off: Int = 0, len: Int = b.size - off) {
        ensure(len); b.copyInto(buf, size, off, off + len); size += len
    }
    /** 이미 쓴 [dist]바이트 앞에서 [len]바이트를 이어 복사(겹쳐도 됨, DEFLATE 되돌아보기). */
    fun copyBack(dist: Int, len: Int) {
        ensure(len)
        var from = size - dist
        repeat(len) { buf[size++] = buf[from++] }
    }
    fun toByteArray(): ByteArray = buf.copyOf(size)
}

/** CRC-32 (zip, 다항식 0xEDB88320). */
internal object Crc32 {
    private val table = IntArray(256).also { t ->
        for (n in 0 until 256) {
            var c = n
            repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
            t[n] = c
        }
    }

    fun of(data: ByteArray): Long {
        var c = -1
        for (b in data) c = table[(c xor b.toInt()) and 0xFF] xor (c ushr 8)
        return (c.inv().toLong()) and 0xFFFFFFFFL
    }
}

/** DEFLATE(RFC 1951) 풀기 — puff.c 방식(정준 허프만, 한 비트씩 풀기). */
internal object Inflate {
    private const val MAXBITS = 15
    private val LBASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    private val LEXT = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    private val DBASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
    private val DEXT = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
    private val ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    private class Huffman(val count: IntArray, val symbol: IntArray)

    private fun build(lengths: IntArray, off: Int, n: Int): Huffman {
        val count = IntArray(MAXBITS + 1)
        for (i in 0 until n) count[lengths[off + i]]++
        val offs = IntArray(MAXBITS + 1)
        for (len in 1 until MAXBITS) offs[len + 1] = offs[len] + count[len]
        val symbol = IntArray(n)
        for (s in 0 until n) if (lengths[off + s] != 0) symbol[offs[lengths[off + s]]++] = s
        count[0] = 0
        return Huffman(count, symbol)
    }

    private val fixed: Pair<Huffman, Huffman> by lazy {
        val l = IntArray(288) { when { it < 144 -> 8; it < 256 -> 9; it < 280 -> 7; else -> 8 } }
        build(l, 0, 288) to build(IntArray(30) { 5 }, 0, 30)
    }

    private class State(val src: ByteArray, var pos: Int, val end: Int, expected: Int) {
        var bitBuf = 0
        var bitCnt = 0
        val out = ByteSink(maxOf(expected, 64))

        fun bits(need: Int): Int {
            var v = bitBuf
            while (bitCnt < need) {
                if (pos >= end) throw CvltIOException("압축 데이터가 끝났어요")
                v = v or ((src[pos++].toInt() and 0xFF) shl bitCnt)
                bitCnt += 8
            }
            bitBuf = if (need == 32) 0 else v ushr need
            bitCnt -= need
            return if (need == 32) v else v and ((1 shl need) - 1)
        }

        fun decode(h: Huffman): Int {
            var code = 0; var first = 0; var index = 0
            for (len in 1..MAXBITS) {
                code = code or bits(1)
                val count = h.count[len]
                if (code - count < first) return h.symbol[index + (code - first)]
                index += count; first += count; first = first shl 1; code = code shl 1
            }
            throw CvltIOException("압축 데이터가 깨졌어요")
        }
    }

    fun inflate(src: ByteArray, start: Int, end: Int, expected: Int): ByteArray {
        val s = State(src, start, end, expected)
        do {
            val last = s.bits(1)
            when (s.bits(2)) {
                0 -> stored(s)
                1 -> codes(s, fixed.first, fixed.second)
                2 -> dynamic(s)
                else -> throw CvltIOException("압축 데이터가 깨졌어요")
            }
        } while (last == 0)
        return s.out.toByteArray()
    }

    private fun stored(s: State) {
        s.bitBuf = 0; s.bitCnt = 0
        if (s.pos + 4 > s.end) throw CvltIOException("압축 데이터가 끝났어요")
        val len = (s.src[s.pos].toInt() and 0xFF) or ((s.src[s.pos + 1].toInt() and 0xFF) shl 8)
        val nlen = (s.src[s.pos + 2].toInt() and 0xFF) or ((s.src[s.pos + 3].toInt() and 0xFF) shl 8)
        s.pos += 4
        if (len != (nlen.inv() and 0xFFFF)) throw CvltIOException("압축 데이터가 깨졌어요")
        if (s.pos + len > s.end) throw CvltIOException("압축 데이터가 끝났어요")
        s.out.bytes(s.src, s.pos, len)
        s.pos += len
    }

    private fun codes(s: State, lencode: Huffman, distcode: Huffman) {
        while (true) {
            var sym = s.decode(lencode)
            if (sym < 256) { s.out.byte(sym); continue }
            if (sym == 256) return
            sym -= 257
            if (sym >= 29) throw CvltIOException("압축 데이터가 깨졌어요")
            val len = LBASE[sym] + s.bits(LEXT[sym])
            val dsym = s.decode(distcode)
            if (dsym >= 30) throw CvltIOException("압축 데이터가 깨졌어요")
            val dist = DBASE[dsym] + s.bits(DEXT[dsym])
            if (dist > s.out.size) throw CvltIOException("압축 데이터가 깨졌어요")
            s.out.copyBack(dist, len)
        }
    }

    private fun dynamic(s: State) {
        val nlen = s.bits(5) + 257
        val ndist = s.bits(5) + 1
        val ncode = s.bits(4) + 4
        if (nlen > 286 || ndist > 30) throw CvltIOException("압축 데이터가 깨졌어요")
        val lengths = IntArray(320)
        for (i in 0 until ncode) lengths[ORDER[i]] = s.bits(3)
        val lencode0 = build(lengths, 0, 19)
        lengths.fill(0)
        var index = 0
        while (index < nlen + ndist) {
            val sym = s.decode(lencode0)
            if (sym < 16) { lengths[index++] = sym; continue }
            var len = 0
            val rep = when (sym) {
                16 -> { if (index == 0) throw CvltIOException("압축 데이터가 깨졌어요"); len = lengths[index - 1]; 3 + s.bits(2) }
                17 -> 3 + s.bits(3)
                else -> 11 + s.bits(7)
            }
            if (index + rep > nlen + ndist) throw CvltIOException("압축 데이터가 깨졌어요")
            repeat(rep) { lengths[index++] = len }
        }
        if (lengths[256] == 0) throw CvltIOException("압축 데이터가 깨졌어요")
        val lencode = build(lengths, 0, nlen)
        val distcode = build(lengths, nlen, ndist)
        codes(s, lencode, distcode)
    }
}

/** SHA-256 (매니페스트 체크섬). 소문자 16진수. */
internal object Sha256 {
    private val K = intArrayOf(
        0x428a2f98, 0x71374491, -0x4a3f0431, -0x164a245b, 0x3956c25b, 0x59f111f1, -0x6dc07d5c, -0x54e3a12b,
        -0x27f85568, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, -0x7f214e02, -0x6423f959, -0x3e640e8c,
        -0x1b64963f, -0x1041b87a, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        -0x67c1aeae, -0x57ce3993, -0x4ffcd838, -0x40a68039, -0x391ff40d, -0x2a586eb9, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, -0x7e3d36d2, -0x6d8dd37b,
        -0x5d40175f, -0x57e599b5, -0x3db47490, -0x3893ae5d, -0x2e6d17e7, -0x2966f9dc, -0xbf1ca7b, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, -0x7b3787ec, -0x7338fdf8, -0x6f410006, -0x5baf9315, -0x41065c09, -0x398e870e,
    )

    fun hex(data: ByteArray): String {
        val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
        val bitLen = data.size.toLong() * 8
        val padded = ((data.size + 9 + 63) / 64) * 64
        val msg = data.copyOf(padded)
        msg[data.size] = 0x80.toByte()
        for (i in 0 until 8) msg[padded - 1 - i] = (bitLen ushr (8 * i)).toByte()
        val w = IntArray(64)
        for (chunk in 0 until padded step 64) {
            for (t in 0 until 16) {
                val j = chunk + t * 4
                w[t] = ((msg[j].toInt() and 0xFF) shl 24) or ((msg[j + 1].toInt() and 0xFF) shl 16) or
                    ((msg[j + 2].toInt() and 0xFF) shl 8) or (msg[j + 3].toInt() and 0xFF)
            }
            for (t in 16 until 64) {
                val s0 = w[t - 15].rotateRight(7) xor w[t - 15].rotateRight(18) xor (w[t - 15] ushr 3)
                val s1 = w[t - 2].rotateRight(17) xor w[t - 2].rotateRight(19) xor (w[t - 2] ushr 10)
                w[t] = w[t - 16] + s0 + w[t - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (t in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + K[t] + w[t]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
        }
        val sb = StringBuilder(64)
        for (v in h) sb.append((v.toLong() and 0xFFFFFFFFL).toString(16).padStart(8, '0'))
        return sb.toString()
    }
}
