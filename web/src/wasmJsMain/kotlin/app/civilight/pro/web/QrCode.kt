package app.civilight.pro.web

/*
 * QR 코드 만들기(바이트 방식 · 오류 정정 M · 버전 1–9). 연결 코드(약 45자)만 담으면 되므로 작게 만든다.
 * 알고리즘은 ISO/IEC 18004와 Project Nayuki 「QR Code generator」(MIT) 설명을 따라 다시 썼다 —
 * 출처 · 라이선스: artifact 저장소 research/qr-wireless-edit.md.
 */
class QrCode private constructor(val size: Int, private val dark: Array<BooleanArray>) {
    operator fun get(x: Int, y: Int): Boolean = dark[y][x]

    companion object {
        // 버전 1–9, 오류 정정 M: 블록마다 정정 글자 수 · 블록 수
        private val ECC_PER_BLOCK = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22)
        private val BLOCKS = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5)
        private const val ECL_M_BITS = 0

        fun encode(text: String): QrCode {
            val data = text.encodeToByteArray()
            val ver = (1..9).firstOrNull { v -> 4 + 8 + data.size * 8 <= dataCodewords(v) * 8 }
                ?: error("QR에 담기엔 너무 길어요(${data.size}바이트)")
            val cap = dataCodewords(ver) * 8
            val bits = ArrayList<Boolean>(cap)
            fun put(v: Int, n: Int) { for (i in n - 1 downTo 0) bits += (v ushr i) and 1 == 1 }
            put(0b0100, 4); put(data.size, 8); data.forEach { put(it.toInt() and 0xFF, 8) }
            put(0, minOf(4, cap - bits.size)); put(0, (8 - bits.size % 8) % 8)
            var pad = 0xEC
            while (bits.size < cap) { put(pad, 8); pad = pad xor 0xEC xor 0x11 }
            val codewords = IntArray(bits.size / 8) { i -> (0 until 8).fold(0) { a, j -> (a shl 1) or (if (bits[i * 8 + j]) 1 else 0) } }
            return build(ver, interleave(ver, codewords))
        }

        private fun rawModules(ver: Int): Int {
            var r = (16 * ver + 128) * ver + 64
            if (ver >= 2) { val n = ver / 7 + 2; r -= (25 * n - 10) * n - 55; if (ver >= 7) r -= 36 }
            return r
        }
        private fun dataCodewords(ver: Int) = rawModules(ver) / 8 - ECC_PER_BLOCK[ver] * BLOCKS[ver]

        private fun interleave(ver: Int, data: IntArray): IntArray {
            val nb = BLOCKS[ver]; val ecLen = ECC_PER_BLOCK[ver]; val raw = rawModules(ver) / 8
            val numShort = nb - raw % nb; val shortLen = raw / nb
            val div = rsDivisor(ecLen)
            val blocks = ArrayList<IntArray>()
            var k = 0
            for (i in 0 until nb) {
                val n = shortLen - ecLen + if (i < numShort) 0 else 1
                val dat = data.copyOfRange(k, k + n); k += n
                val ecc = rsRemainder(dat, div)
                // 짧은 블록은 자리 하나를 비워 길이를 맞춘다(나중에 건너뜀)
                val full = if (i < numShort) dat + intArrayOf(-1) + ecc else dat + ecc
                blocks += full
            }
            val out = ArrayList<Int>(raw)
            for (i in blocks[0].indices) for (b in blocks) {
                if (i < b.size && b[i] >= 0) out += b[i]
            }
            return out.toIntArray()
        }

        private fun gmul(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) { z = (z shl 1) xor ((z ushr 7) * 0x11D); z = z xor (((y ushr i) and 1) * x) }
            return z
        }
        private fun rsDivisor(degree: Int): IntArray {
            val r = IntArray(degree); r[degree - 1] = 1
            var root = 1
            repeat(degree) {
                for (j in 0 until degree) { r[j] = gmul(r[j], root); if (j + 1 < degree) r[j] = r[j] xor r[j + 1] }
                root = gmul(root, 2)
            }
            return r
        }
        private fun rsRemainder(data: IntArray, div: IntArray): IntArray {
            val r = IntArray(div.size)
            for (b in data) {
                val f = b xor r[0]
                for (i in 0 until r.size - 1) r[i] = r[i + 1]
                r[r.size - 1] = 0
                for (i in r.indices) r[i] = r[i] xor gmul(div[i], f)
            }
            return r
        }

        private fun build(ver: Int, codewords: IntArray): QrCode {
            val size = ver * 4 + 17
            val m = Array(size) { BooleanArray(size) }
            val fn = Array(size) { BooleanArray(size) }
            fun set(x: Int, y: Int, d: Boolean) { m[y][x] = d; fn[y][x] = true }

            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            fun finder(cx: Int, cy: Int) {
                for (dy in -4..4) for (dx in -4..4) {
                    val x = cx + dx; val y = cy + dy
                    if (x in 0 until size && y in 0 until size) { val d = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)); set(x, y, d != 2 && d != 4) }
                }
            }
            finder(3, 3); finder(size - 4, 3); finder(3, size - 4)
            if (ver >= 2) {
                val n = ver / 7 + 2
                val step = (ver * 4 + n * 2 + 1) / (n * 2 - 2) * 2
                val pos = IntArray(n); pos[0] = 6
                var p = size - 7
                for (i in n - 1 downTo 1) { pos[i] = p; p -= step }
                for (i in 0 until n) for (j in 0 until n) {
                    if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                    for (dy in -2..2) for (dx in -2..2) set(pos[i] + dx, pos[j] + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
                }
            }
            fun format(mask: Int) {
                val d = (ECL_M_BITS shl 3) or mask
                var rem = d
                repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
                val bits = ((d shl 10) or rem) xor 0x5412
                fun b(i: Int) = (bits ushr i) and 1 == 1
                for (i in 0..5) set(8, i, b(i))
                set(8, 7, b(6)); set(8, 8, b(7)); set(7, 8, b(8))
                for (i in 9 until 15) set(14 - i, 8, b(i))
                for (i in 0 until 8) set(size - 1 - i, 8, b(i))
                for (i in 8 until 15) set(8, size - 15 + i, b(i))
                set(8, size - 8, true)
            }
            format(0)
            if (ver >= 7) {
                var rem = ver
                repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
                val bits = (ver shl 12) or rem
                for (i in 0 until 18) {
                    val bit = (bits ushr i) and 1 == 1
                    val a = size - 11 + i % 3; val b = i / 3
                    set(a, b, bit); set(b, a, bit)
                }
            }
            // 글자 놓기(오른쪽 아래에서 두 칸씩 지그재그)
            var bi = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (v in 0 until size) for (j in 0..1) {
                    val x = right - j
                    val up = ((right + 1) and 2) == 0
                    val y = if (up) size - 1 - v else v
                    if (!fn[y][x] && bi < codewords.size * 8) {
                        m[y][x] = (codewords[bi ushr 3] ushr (7 - (bi and 7))) and 1 == 1
                        bi++
                    }
                }
                right -= 2
            }
            fun masked(mask: Int): Array<BooleanArray> {
                val r = Array(size) { y -> m[y].copyOf() }
                for (y in 0 until size) for (x in 0 until size) {
                    if (fn[y][x]) continue
                    val inv = when (mask) {
                        0 -> (x + y) % 2 == 0
                        1 -> y % 2 == 0
                        2 -> x % 3 == 0
                        3 -> (x + y) % 3 == 0
                        4 -> (x / 3 + y / 2) % 2 == 0
                        5 -> x * y % 2 + x * y % 3 == 0
                        6 -> (x * y % 2 + x * y % 3) % 2 == 0
                        else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                    }
                    if (inv) r[y][x] = !r[y][x]
                }
                return r
            }
            // 벌점이 가장 낮은 무늬를 고른다(같은 색 줄 · 2×2 덩어리 · 흑백 비율).
            var best: Array<BooleanArray>? = null; var bestMask = 0; var bestScore = Int.MAX_VALUE
            for (mask in 0..7) {
                format(mask)
                val r = masked(mask)
                for (y in 0 until size) for (x in 0 until size) if (fn[y][x]) r[y][x] = m[y][x]
                val s = penalty(r, size)
                if (s < bestScore) { bestScore = s; best = r; bestMask = mask }
            }
            format(bestMask)
            val out = best!!
            for (y in 0 until size) for (x in 0 until size) if (fn[y][x]) out[y][x] = m[y][x]
            return QrCode(size, out)
        }

        private fun penalty(r: Array<BooleanArray>, size: Int): Int {
            var s = 0
            for (line in 0 until size) for (horiz in listOf(true, false)) {
                var run = 0; var prev = false
                for (i in 0 until size) {
                    val c = if (horiz) r[line][i] else r[i][line]
                    if (i > 0 && c == prev) { run++; if (run == 5) s += 3 else if (run > 5) s++ } else run = 1
                    prev = c
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) {
                val c = r[y][x]
                if (c == r[y][x + 1] && c == r[y + 1][x] && c == r[y + 1][x + 1]) s += 3
            }
            val dark = r.sumOf { row -> row.count { it } }
            val total = size * size
            s += (kotlin.math.abs(dark * 20 - total * 10) + total - 1) / total * 10
            return s
        }
    }
}
