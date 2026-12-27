package java.util.zip

import java.io.ByteArrayOutputStream

/**
 * DEFLATE로 줄이기. 되풀이 찾기(지난 32KB, 세 글자 해시) + 글에 맞춘 허프만 부호.
 * 실제 JVM(zlib)과 바이트는 다르지만 어느 zip 도구나 푼다. 크기는 zlib 보통 세기와 비슷하거나 조금 크다.
 */
internal object Deflate {
    private const val WINDOW = 1 shl 15
    private const val LONGEST = 258
    private const val TRIES = 64
    /** 한 덩이에 담는 낱말 수. 덩이마다 부호를 새로 짠다. */
    private const val BLOCK = 1 shl 15

    fun pack(src: ByteArray): ByteArray {
        if (src.isEmpty()) return byteArrayOf(3, 0)
        val out = Bits()
        val head = IntArray(1 shl 15) { -1 }
        val prev = IntArray(minOf(src.size, WINDOW).coerceAtLeast(1))
        // 낱말: 글자면 그 값, 되풀이면 (길이 shl 16) 또는 거리에 표시 하나.
        val words = IntArray(BLOCK)
        var n = 0
        var at = 0

        fun hash(i: Int) = ((src[i].toInt() and 0xFF shl 10) xor (src[i + 1].toInt() and 0xFF shl 5) xor (src[i + 2].toInt() and 0xFF)) and 0x7FFF
        fun keep(i: Int) { if (i + 2 < src.size) { val h = hash(i); prev[i % prev.size] = head[h]; head[h] = i } }

        while (at < src.size) {
            var best = 0
            var far = 0
            if (at + 2 < src.size) {
                var c = head[hash(at)]
                var left = TRIES
                val most = minOf(LONGEST, src.size - at)
                while (c >= 0 && at - c <= WINDOW && left-- > 0) {
                    if (best == 0 || src[c + best] == src[at + best]) {
                        var k = 0
                        while (k < most && src[c + k] == src[at + k]) k++
                        if (k > best) { best = k; far = at - c; if (k == most) break }
                    }
                    val p = prev[c % prev.size]
                    if (p >= c) break
                    c = p
                }
            }
            if (best >= 3) {
                words[n++] = MATCH or ((best - 3) shl 16) or (far - 1)
                repeat(best) { keep(at++) }
            } else {
                words[n++] = src[at].toInt() and 0xFF
                keep(at++)
            }
            if (n == BLOCK) { block(out, words, n, last = at == src.size); n = 0 }
        }
        if (n > 0) block(out, words, n, last = true)
        return out.done()
    }

    private const val MATCH = 1 shl 30

    private fun block(out: Bits, words: IntArray, n: Int, last: Boolean) {
        val lf = IntArray(286)
        val df = IntArray(30)
        for (i in 0 until n) {
            val w = words[i]
            if (w and MATCH == 0) lf[w]++ else { lf[257 + slot(Tables.LengthBase, (w shr 16 and 0xFF) + 3)]++; df[slot(Tables.DistBase, (w and 0xFFFF) + 1)]++ }
        }
        lf[256] = 1
        if (df.all { it == 0 }) df[0] = 1
        val ls = sizes(lf, 15)
        val ds = sizes(df, 15)
        val lens = maxOf(257, ls.indexOfLast { it > 0 } + 1)
        val dists = maxOf(1, ds.indexOfLast { it > 0 } + 1)
        out.put(if (last) 1 else 0, 1)
        out.put(2, 2)
        header(out, ls.copyOf(lens) + ds.copyOf(dists), lens, dists)
        val lc = codes(ls)
        val dc = codes(ds)
        for (i in 0 until n) {
            val w = words[i]
            if (w and MATCH == 0) { out.put(lc[w], ls[w]); continue }
            val length = (w shr 16 and 0xFF) + 3
            val dist = (w and 0xFFFF) + 1
            val a = slot(Tables.LengthBase, length)
            out.put(lc[257 + a], ls[257 + a])
            out.put(length - Tables.LengthBase[a], Tables.LengthBits[a])
            val b = slot(Tables.DistBase, dist)
            out.put(dc[b], ds[b])
            out.put(dist - Tables.DistBase[b], Tables.DistBits[b])
        }
        out.put(lc[256], ls[256])
    }

    /** 부호 길이들을 다시 줄여 적는다(되풀이는 16 · 17 · 18). */
    private fun header(out: Bits, all: IntArray, lens: Int, dists: Int) {
        val runs = ArrayList<IntArray>()   // 기호 · 덧붙는 값 · 덧붙는 자리
        var i = 0
        while (i < all.size) {
            var k = 1
            while (i + k < all.size && all[i + k] == all[i]) k++
            i += k
            val v = all[i - 1]
            if (v == 0) {
                while (k >= 11) { val t = minOf(k, 138); runs += intArrayOf(18, t - 11, 7); k -= t }
                if (k >= 3) { runs += intArrayOf(17, k - 3, 3); k = 0 }
            } else {
                runs += intArrayOf(v, 0, 0); k--
                while (k >= 3) { val t = minOf(k, 6); runs += intArrayOf(16, t - 3, 2); k -= t }
            }
            repeat(k) { runs += intArrayOf(v, 0, 0) }
        }
        val f = IntArray(19)
        runs.forEach { f[it[0]]++ }
        // 부호는 꽉 차야 한다 — 하나뿐이면 하나를 더한다.
        if (f.count { it > 0 } == 1) f[if (f[0] > 0) 1 else 0] = 1
        val s = sizes(f, 7)
        val c = codes(s)
        val shown = maxOf(4, Tables.Order.indexOfLast { s[it] > 0 } + 1)
        out.put(lens - 257, 5)
        out.put(dists - 1, 5)
        out.put(shown - 4, 4)
        for (j in 0 until shown) out.put(s[Tables.Order[j]], 3)
        for (r in runs) { out.put(c[r[0]], s[r[0]]); out.put(r[1], r[2]) }
    }

    /** [v]가 드는 칸: 시작 값이 [v]를 넘지 않는 마지막. 길이 258은 따로 있는 끝 칸이 맞다. */
    private fun slot(base: IntArray, v: Int): Int {
        var lo = 0
        var hi = base.lastIndex
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (base[m] <= v) lo = m else hi = m - 1 }
        return lo
    }

    /** 잦기 → 부호 길이. 가장 긴 것이 [max]를 넘으면 잦기를 반으로 눌러 다시 짠다. */
    private fun sizes(freq: IntArray, max: Int): IntArray {
        val f = freq.copyOf()
        while (true) {
            val out = IntArray(f.size)
            val live = f.indices.filter { f[it] > 0 }.sortedBy { f[it] }
            if (live.size == 1) { out[live[0]] = 1; return out }
            // 두 줄 합치기: 잎(잦은 차례)과 새로 만든 마디(만든 차례가 곧 잦은 차례).
            val weight = LongArray(live.size * 2 - 1)
            val up = IntArray(weight.size)
            live.forEachIndexed { i, s -> weight[i] = f[s].toLong() }
            var leaf = 0
            var node = live.size
            for (made in live.size until weight.size) {
                repeat(2) {
                    val pick = if (leaf < live.size && (node >= made || weight[leaf] <= weight[node])) leaf++ else node++
                    weight[made] += weight[pick]
                    up[pick] = made
                }
            }
            val depth = IntArray(weight.size)
            for (i in weight.size - 2 downTo 0) depth[i] = depth[up[i]] + 1
            if ((0 until live.size).all { depth[it] <= max }) { live.forEachIndexed { i, s -> out[s] = depth[i] }; return out }
            for (i in f.indices) if (f[i] > 0) f[i] = (f[i] + 1) / 2
        }
    }

    /** 길이 → 정준 부호(적는 차례로 뒤집어 둔다). */
    private fun codes(sizes: IntArray): IntArray {
        val count = IntArray(17)
        sizes.forEach { if (it > 0) count[it]++ }
        val next = IntArray(17)
        for (s in 1..16) next[s] = (next[s - 1] + count[s - 1]) shl 1
        return IntArray(sizes.size) { i ->
            val s = sizes[i]
            if (s == 0) 0 else { var v = next[s]++; var r = 0; repeat(s) { r = (r shl 1) or (v and 1); v = v shr 1 }; r }
        }
    }

    private class Bits {
        private val out = ByteArrayOutputStream(1024)
        private var buf = 0L
        private var n = 0
        fun put(v: Int, size: Int) {
            buf = buf or (v.toLong() shl n)
            n += size
            while (n >= 8) { out.write(buf.toInt() and 0xFF); buf = buf ushr 8; n -= 8 }
        }
        fun done(): ByteArray { if (n > 0) out.write(buf.toInt() and 0xFF); return out.toByteArray() }
    }
}
