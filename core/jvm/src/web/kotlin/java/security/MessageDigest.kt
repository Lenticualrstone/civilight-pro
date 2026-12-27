package java.security

class NoSuchAlgorithmException(message: String) : Exception(message)

/** SHA-256만(FIPS 180-4). 다른 이름은 실제처럼 [NoSuchAlgorithmException]. */
class MessageDigest private constructor(val algorithm: String) {
    private val h = IntArray(8)
    private val w = IntArray(64)
    private val block = ByteArray(64)
    private var filled = 0
    private var total = 0L

    init { reset() }

    fun reset() {
        H.copyInto(h)
        filled = 0
        total = 0
    }

    fun update(input: Byte) {
        block[filled++] = input
        total++
        if (filled == 64) { crunch(block, 0); filled = 0 }
    }

    fun update(input: ByteArray) = update(input, 0, input.size)

    fun update(input: ByteArray, offset: Int, len: Int) {
        if (offset < 0 || len < 0 || offset + len > input.size) throw IllegalArgumentException("Input buffer too short")
        var at = offset
        val end = offset + len
        total += len
        if (filled > 0) {
            val n = minOf(64 - filled, len)
            input.copyInto(block, filled, at, at + n)
            filled += n
            at += n
            if (filled < 64) return
            crunch(block, 0)
            filled = 0
        }
        while (at + 64 <= end) { crunch(input, at); at += 64 }
        input.copyInto(block, 0, at, end)
        filled = end - at
    }

    /** 마저 셈하고 처음으로 돌아간다. */
    fun digest(): ByteArray {
        val bits = total * 8
        update(0x80.toByte())
        while (filled != 56) update(0)
        for (i in 7 downTo 0) update((bits ushr (8 * i)).toByte())
        val out = ByteArray(32) { i -> (h[i shr 2] ushr (24 - 8 * (i and 3))).toByte() }
        reset()
        return out
    }

    fun digest(input: ByteArray): ByteArray { update(input); return digest() }

    private fun crunch(m: ByteArray, off: Int) {
        for (t in 0 until 16) {
            val j = off + t * 4
            w[t] = ((m[j].toInt() and 0xFF) shl 24) or ((m[j + 1].toInt() and 0xFF) shl 16) or ((m[j + 2].toInt() and 0xFF) shl 8) or (m[j + 3].toInt() and 0xFF)
        }
        for (t in 16 until 64) {
            val x = w[t - 15]
            val y = w[t - 2]
            w[t] = w[t - 16] + (x.rotateRight(7) xor x.rotateRight(18) xor (x ushr 3)) + w[t - 7] + (y.rotateRight(17) xor y.rotateRight(19) xor (y ushr 10))
        }
        var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
        var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
        for (t in 0 until 64) {
            val t1 = hh + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) + ((e and f) xor (e.inv() and g)) + K[t] + w[t]
            val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) + ((a and b) xor (a and c) xor (b and c))
            hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
        }
        h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
    }

    companion object {
        fun getInstance(algorithm: String): MessageDigest =
            if (algorithm.uppercase() in setOf("SHA-256", "SHA256")) MessageDigest(algorithm) else throw NoSuchAlgorithmException("$algorithm MessageDigest not available")

        fun isEqual(a: ByteArray?, b: ByteArray?): Boolean = a contentEquals b

        private val H = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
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
    }
}
