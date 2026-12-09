package app.civilight.pro.core.effects.liquid

import kotlin.math.max
import kotlin.math.sin

/**
 * 2D 액체 은 조각 목록(최대 48). 좌표 · 크기는 dp. 원본 liquid.py의 BOX · RING · CIR · SEG · ATL · BAND · RAYS와 같은 인자 순서.
 * W = 반사가 보이는 둥근 정도(넓을수록 납작한 면), k = 앞 조각과 녹아 붙는 정도(smooth min 폭).
 */
internal class LiqParts {
    val r = FloatArray(192); val p = FloatArray(192); val q = FloatArray(192)
    var n = 0; private set
    /** 물결 반사(x, y, 시각, 세기). 세기 ≥ 10이면 화면 가득 덮인 너울. */
    val rip = FloatArray(4)
    var gold = 0f
    /** 셰이더 시각(초). NaN이면 시계 시각. */
    var t = Float.NaN
    /** 대체 그림이 그릴 수 있게 남기는 종류(1 상자 · 2 테 · 3 원 · 4 선분 · 6 모양 · 7 띠 · 8 바늘). */
    val kind = IntArray(48)

    fun clear() { n = 0; rip.fill(0f); gold = 0f; t = Float.NaN }

    private fun add(k: Int, r0: Float, r1: Float, r2: Float, r3: Float, p1: Float, p2: Float, p3: Float, w: Float, kk: Float, f: Float = 0f, top: Float = 0f) {
        if (n >= 48) return
        val i = n * 4
        r[i] = r0; r[i + 1] = r1; r[i + 2] = r2; r[i + 3] = r3
        p[i] = k.toFloat(); p[i + 1] = p1; p[i + 2] = p2; p[i + 3] = p3
        q[i] = w; q[i + 1] = kk; q[i + 2] = f; q[i + 3] = top
        kind[n] = k; n++
    }

    fun box(cx: Float, cy: Float, hw: Float, hh: Float, rad: Float, sq: Float, w: Float, f: Float, k: Float = 0f) = add(1, cx, cy, hw, hh, rad, sq, 0f, w, k, f)
    fun ring(cx: Float, cy: Float, hw: Float, hh: Float, rad: Float, th: Float, w: Float, k: Float = 0f) = add(2, cx, cy, hw, hh, rad, th, 0f, w, k)
    fun cir(cx: Float, cy: Float, rr: Float, k: Float = 0f, w: Float = max(rr, .5f)) = add(3, cx, cy, max(rr, -4f), 0f, 0f, 0f, 0f, w, k)
    fun seg(ax: Float, ay: Float, bx: Float, by: Float, ra: Float, rb: Float, w: Float, k: Float = 0f, top: Float = 0f) = add(4, ax, ay, bx, by, ra, rb, 0f, w, k, 0f, top)
    fun atl(cx: Float, cy: Float, sc: Float, a: Float, b: Float, m: Float, w: Float, k: Float = 0f, clip: Float = 0f) = add(6, cx, cy, sc, clip, a, b, m, w, k)
    fun band(y0: Float, y1: Float, amp: Float, fr: Float, ph: Float, w: Float, k: Float = 0f) = add(7, 0f, y0, y1, 0f, amp, fr, ph, w, k)
    fun rays(cx: Float, cy: Float, r0: Float, len: Float, count: Float, th: Float, ph: Float, w: Float) = add(8, cx, cy, r0, len, count, th, ph, w, 0f)

    fun rip(x: Float, y: Float, age: Float, amp: Float) { rip[0] = x; rip[1] = y; rip[2] = age; rip[3] = amp }

    companion object {
        /** 원본 wave() — 띠 · 자르기 경계가 같은 물결을 쓴다. */
        fun wave(x: Float, amp: Float, fr: Float, ph: Float) = amp * (sin(x * fr + ph) + .45f * sin(x * fr * 2.3f - ph * 1.7f))
    }
}
