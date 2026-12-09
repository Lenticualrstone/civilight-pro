package app.civilight.pro.core.effects.liquid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 시작 화면 모양의 거리장 아틀라스(768×384): 칸 0 물방울 · 칸 1 「C」 · 둘째 줄 「Civilight」.
 * 원본 liquid.py buildAtlas와 같은 그림을 Canvas로 그린 뒤 거리 변환(Felzenszwalb · Huttenlocher, 논문 알고리즘)으로 부호 거리를 낸다.
 * 8비트 회색으로 ±[ENC]px를 담는다(셰이더 uEnc). 한 번만 만들고(약 수십 ms) 계속 쓴다.
 */
internal object LiqAtlas {
    const val W = 768
    const val H = 384
    const val C = 192
    const val ENC = 40f
    const val BLOB = 0f
    const val LETTER_C = 1f
    const val WORD = 15f

    @Volatile private var cached: Bitmap? = null

    fun get(): Bitmap = cached ?: synchronized(this) { cached ?: build().also { cached = it } }

    private fun build(): Bitmap {
        val out = FloatArray(W * H) { ENC }
        cell(out, 0, 0, C, C) { c, p -> c.drawOval(RectF(36f, 45f, 156f, 155f), p) }
        cell(out, C, 0, C, C) { c, p ->
            p.style = Paint.Style.STROKE; p.strokeWidth = 30f; p.strokeCap = Paint.Cap.ROUND
            // M139 60 A56 56 0 1 0 139 132 — 가운데 (96,96) 반지름 56의 큰 호(오른쪽이 열린 C)
            val path = Path(); path.arcTo(RectF(40f, 40f, 152f, 152f), -40f, -280f, true); c.drawPath(path, p)
        }
        cell(out, 0, C, W, C) { c, p ->
            p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); p.textSize = 150f; p.textAlign = Paint.Align.CENTER
            val fm = p.fontMetrics; c.drawText("Civilight", 384f, 104f - (fm.ascent + fm.descent) / 2, p)
        }
        val px = IntArray(W * H) { i ->
            val v = (((out[i] / ENC).coerceIn(-1f, 1f) * .5f + .5f) * 255f).roundToInt()
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888)
    }

    private inline fun cell(out: FloatArray, ox: Int, oy: Int, w: Int, h: Int, draw: (Canvas, Paint) -> Unit) {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        draw(Canvas(b), p)
        val a = FloatArray(w * h); val tmp = IntArray(w * h); b.getPixels(tmp, 0, w, 0, 0, w, h)
        for (i in a.indices) a[i] = (tmp[i] ushr 24) / 255f
        val d = sdf(a, w, h)
        for (y in 0 until h) System.arraycopy(d, y * w, out, (oy + y) * W + ox, w)
    }

    private const val INF = 1e20

    /** 1차원 제곱 거리 변환(하한 포물선) — 원본 edt를 그대로 옮김. */
    private fun edt(f: DoubleArray, n: Int, v: IntArray, z: DoubleArray, d: DoubleArray) {
        var k = 0; v[0] = 0; z[0] = -INF; z[1] = INF
        for (q in 1 until n) {
            var s = ((f[q] + q * q) - (f[v[k]] + v[k].toDouble() * v[k])) / (2.0 * q - 2.0 * v[k])
            while (s <= z[k]) { k--; s = ((f[q] + q * q) - (f[v[k]] + v[k].toDouble() * v[k])) / (2.0 * q - 2.0 * v[k]) }
            k++; v[k] = q; z[k] = s; z[k + 1] = INF
        }
        var j = 0
        for (q in 0 until n) { while (z[j + 1] < q) j++; d[q] = (q - v[j]).toDouble() * (q - v[j]) + f[v[j]] }
    }

    /** 덮임 비율(0‥1) → 부호 거리(px, 안쪽 음수). 원본 sdf()와 같은 가장자리 처리. */
    private fun sdf(a: FloatArray, w: Int, h: Int): FloatArray {
        val n = w * h; val fo = DoubleArray(n); val fi = DoubleArray(n)
        for (i in 0 until n) {
            val c = a[i]
            if (c >= .999f) { fo[i] = 0.0; fi[i] = INF } else if (c <= .001f) { fo[i] = INF; fi[i] = 0.0 }
            else { val e = .5 - c; fo[i] = if (e > 0) e * e else 0.0; fi[i] = if (e < 0) e * e else 0.0 }
        }
        val m = max(w, h); val f = DoubleArray(m); val d = DoubleArray(m); val v = IntArray(m); val z = DoubleArray(m + 1)
        fun pass(g: DoubleArray) {
            for (x in 0 until w) { for (y in 0 until h) f[y] = g[y * w + x]; edt(f, h, v, z, d); for (y in 0 until h) g[y * w + x] = d[y] }
            for (y in 0 until h) { for (x in 0 until w) f[x] = g[y * w + x]; edt(f, w, v, z, d); for (x in 0 until w) g[y * w + x] = d[x] }
        }
        pass(fo); pass(fi)
        return FloatArray(n) { (sqrt(fo[it]) - sqrt(fi[it])).toFloat() }
    }
}
