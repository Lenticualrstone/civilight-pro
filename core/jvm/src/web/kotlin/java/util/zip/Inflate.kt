package java.util.zip

import java.io.EOFException

/** DEFLATE(RFC 1951)의 길이 · 거리 표. */
internal object Tables {
    val LengthBase = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    val LengthBits = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    val DistBase = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
    val DistBits = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
    val Order = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)
}

/**
 * DEFLATE 풀기. 압축 바이트를 [next]에서 하나씩 당겨 쓰고(끝이면 -1), 필요한 것보다 더 당기지 않는다 —
 * 그래서 다 푼 뒤 입력은 바로 다음 바이트에 서 있다. 허프만 풀이는 zlib의 puff.c(Mark Adler, zlib 라이선스)의 방식.
 * 깨졌으면 [DataFormatException], 도중에 끝나면 [EOFException].
 */
internal class Inflate(private val next: () -> Int) {
    private enum class State { Head, Stored, Codes, Done }

    private var state = State.Head
    private var last = false
    private var bitBuf = 0
    private var bitCount = 0
    private var stored = 0
    private var lengths = Fixed.first
    private var dists = Fixed.second

    /** 지난 32KB(되돌아보기). */
    private val window = ByteArray(1 shl 15)
    private var at = 0
    private var total = 0L
    private var copy = 0
    private var dist = 0

    val finished: Boolean get() = state == State.Done && copy == 0

    /** 푼 것을 [b]에 많아야 [len]바이트. 다 풀었으면 -1. */
    fun read(b: ByteArray, off: Int, len: Int): Int {
        var n = 0
        fun out(v: Byte) {
            b[off + n++] = v
            window[at] = v
            at = (at + 1) and MASK
            total++
        }
        while (n < len) {
            if (copy > 0) { copy--; out(window[(at - dist) and MASK]); continue }
            when (state) {
                State.Done -> break
                State.Head -> head()
                State.Stored -> if (stored == 0) endBlock() else { stored--; out(pull().toByte()) }
                State.Codes -> {
                    val s = decode(lengths)
                    when {
                        s < 256 -> out(s.toByte())
                        s == 256 -> endBlock()
                        else -> match(s - 257)
                    }
                }
            }
        }
        return if (n == 0 && len > 0) -1 else n
    }

    private fun endBlock() { state = if (last) State.Done else State.Head }

    private fun match(s: Int) {
        if (s >= 29) bad("invalid literal/length code")
        val length = Tables.LengthBase[s] + bits(Tables.LengthBits[s])
        val d = decode(dists)
        if (d >= 30) bad("invalid distance code")
        dist = Tables.DistBase[d] + bits(Tables.DistBits[d])
        if (dist > total) bad("invalid distance too far back")
        copy = length
    }

    private fun head() {
        last = bits(1) == 1
        when (bits(2)) {
            0 -> {
                bitBuf = 0
                bitCount = 0
                stored = pull() or (pull() shl 8)
                if (stored != (pull() or (pull() shl 8)).inv() and 0xFFFF) bad("invalid stored block lengths")
                state = State.Stored
            }
            1 -> { lengths = Fixed.first; dists = Fixed.second; state = State.Codes }
            2 -> { dynamic(); state = State.Codes }
            else -> bad("invalid block type")
        }
    }

    private fun dynamic() {
        val lens = bits(5) + 257
        val ds = bits(5) + 1
        val codes = bits(4) + 4
        if (lens > 286 || ds > 30) bad("too many length or distance symbols")
        val sizes = IntArray(320)
        for (i in 0 until codes) sizes[Tables.Order[i]] = bits(3)
        val code = Huffman(sizes, 0, 19)
        if (code.left != 0) bad("invalid code lengths set")
        sizes.fill(0)
        var i = 0
        while (i < lens + ds) {
            val s = decode(code)
            if (s < 16) { sizes[i++] = s; continue }
            if (s == 16 && i == 0) bad("invalid bit length repeat")
            val size = if (s == 16) sizes[i - 1] else 0
            val times = when (s) { 16 -> 3 + bits(2); 17 -> 3 + bits(3); else -> 11 + bits(7) }
            if (i + times > lens + ds) bad("invalid bit length repeat")
            repeat(times) { sizes[i++] = size }
        }
        if (sizes[256] == 0) bad("invalid code -- missing end-of-block")
        lengths = Huffman(sizes, 0, lens)
        dists = Huffman(sizes, lens, ds)
        // 덜 찬 부호는 한 자리짜리 하나일 때만 받는다(puff.c와 같음).
        if (lengths.left != 0 && (lengths.left < 0 || lens != lengths.count[0] + lengths.count[1])) bad("invalid literal/lengths set")
        if (dists.left != 0 && (dists.left < 0 || ds != dists.count[0] + dists.count[1])) bad("invalid distances set")
    }

    private fun pull(): Int = next().also { if (it < 0) throw EOFException("Unexpected end of ZLIB input stream") }

    private fun bits(need: Int): Int {
        var v = bitBuf
        while (bitCount < need) { v = v or (pull() shl bitCount); bitCount += 8 }
        bitBuf = v ushr need
        bitCount -= need
        return v and ((1 shl need) - 1)
    }

    private fun decode(h: Huffman): Int {
        var code = 0
        var first = 0
        var index = 0
        for (size in 1..15) {
            code = code or bits(1)
            val count = h.count[size]
            if (code - count < first) return h.symbol[index + (code - first)]
            index += count
            first = (first + count) shl 1
            code = code shl 1
        }
        bad("invalid code")
    }

    private fun bad(why: String): Nothing = throw DataFormatException(why)

    /** 정준 허프만 부호. [left] = 남은 자리(0이면 꽉 참, 음수면 넘침). */
    private class Huffman(sizes: IntArray, off: Int, n: Int) {
        val count = IntArray(16)
        val symbol = IntArray(n)
        val left: Int

        init {
            for (i in 0 until n) count[sizes[off + i]]++
            var room = 1
            for (size in 1..15) room = (room shl 1) - count[size]
            left = if (count[0] == n) 0 else room
            val start = IntArray(16)
            for (size in 1 until 15) start[size + 1] = start[size] + count[size]
            for (s in 0 until n) if (sizes[off + s] != 0) symbol[start[sizes[off + s]]++] = s
        }
    }

    private companion object {
        const val MASK = (1 shl 15) - 1
        val Fixed: Pair<Huffman, Huffman> by lazy {
            Huffman(IntArray(288) { if (it < 144) 8 else if (it < 256) 9 else if (it < 280) 7 else 8 }, 0, 288) to Huffman(IntArray(30) { 5 }, 0, 30)
        }
    }
}
