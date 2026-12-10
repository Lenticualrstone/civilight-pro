package app.civilight.pro.core.effects.stage

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3D 무대 한 프레임의 값. 원본 liquid.py `render()`가 uniform으로 넘기던 것을 그대로 담고,
 * 화소마다 같은 값(CC · KK · 카메라 틀 · 광원 자리)은 [apply]에서 미리 계산한다.
 * 길이 단위는 dp(원본의 css px), [scale] = 오프스크린 px / dp.
 */
internal class Lq3Frame {
    val r = FloatArray(MAX * 4)
    val p = FloatArray(MAX * 4)
    val q = FloatArray(MAX * 4)
    /** 셰이더로 넘기는 부품 · 실 상자 자리(무대 가운데 기준으로 옮긴 것) — [apply]에서 채움. */
    private val rc = FloatArray(MAX * 4)
    private val pc = FloatArray(MAX * 4)
    private val sc = FloatArray(16)
    private val sd = FloatArray(16)
    var n = 0
    var t = 0f
    var ir = .7f
    var gold = 0f
    val cam = FloatArray(4)          // yaw · pitch · 바닥(dp, 0이면 없음) · 뒤 빛
    val glass = FloatArray(4)        // 씀 · 돌림 · 반높이 · 가운데 y 이동
    val orbit = FloatArray(4)
    val light = FloatArray(4)
    val la = FloatArray(4)
    val lb = FloatArray(4)
    val hue = floatArrayOf(1f, 1f, 1f, 0f)
    val mt = floatArrayOf(1f, 1f, 1f, 0f)
    val gt = floatArrayOf(1f, 1f, 1f, 0f)
    val lq = floatArrayOf(1f, 1f, 1f, 0f)
    val foc = FloatArray(4)
    val q4 = floatArrayOf(100f, 1f, 1f, 1f)
    var box: FloatArray? = null      // 감싸는 상자 x0 y0 z0 x1 y1 z1 (dp)
    val dust = FloatArray(4)
    /** 녹아 다시 굳음(uMl) · 판(uMs) · 홈 열기(uOp · uOq). */
    val ml = FloatArray(4); val ms = FloatArray(4); val op = FloatArray(4); val oq = floatArrayOf(1e5f, 0f, 0f, 0f)
    var zb = 40f
    var off = 0f
    /**
     * 평소 모래시계 빠른 길(녹지 · 열리지 않을 때만): 1차 걷기 = 유리만(유리 둘레 상자 안),
     * 매달린 실은 [strandBegin] · [strandEnd]로 묶어 실마다 자기 상자 안에서만, 유리 뒤 2차 걷기 = 유리 + 속 액체.
     * 속 액체는 유리 벽 안, 실은 유리 밖이고 유리 속은 막혀 있어서 그림이 같다.
     */
    var fast = false
    /** 걸음 계수(유리 · 띠 조각). 액체는 셰이더에서 늘 .72. 녹는 모양은 거리장이 정확하지 않아 .72. */
    var stepK = .72f
    private var ns = 0
    private var strandAt = -1
    private val sa = FloatArray(16)
    private val sb = FloatArray(16)

    fun clear() { n = 0; ns = 0; strandAt = -1; fast = false; stepK = .72f; box = null; off = 0f; gold = 0f; cam[2] = 0f; dust.fill(0f); ml.fill(0f); ms.fill(0f); op.fill(0f); oq[0] = 1e5f; oq[1] = 0f; oq[2] = 0f; oq[3] = 0f }

    private fun put(r0: Float, r1: Float, r2: Float, r3: Float, p0: Float, p1: Float, p2: Float, p3: Float, q0: Float, q1: Float, q2: Float, q3: Float) {
        if (n >= MAX) return
        val i = n * 4
        r[i] = r0; r[i + 1] = r1; r[i + 2] = r2; r[i + 3] = r3
        p[i] = p0; p[i + 1] = p1; p[i + 2] = p2; p[i + 3] = p3
        q[i] = q0; q[i + 1] = q1; q[i + 2] = q2; q[i + 3] = q3
        n++
    }

    /** 원(2D, 둥근 두께로 부풀림) — 원본 CIR */
    fun cir(cx: Float, cy: Float, rad: Float, k: Float = 0f, w: Float = Float.NaN) =
        put(cx, cy, maxOf(rad, -4f), 0f, 3f, 0f, 0f, 0f, if (w.isNaN()) maxOf(rad, .5f) else w, k, 0f, 0f)

    /** 선분(두 반지름) — 원본 SEG */
    fun seg(ax: Float, ay: Float, bx: Float, by: Float, ra: Float, rb: Float, w: Float, k: Float = 0f) =
        put(ax, ay, bx, by, 4f, ra, rb, 0f, w, k, 0f, 0f)

    /** 3D 구슬 — 원본 SPH */
    fun sph(x: Float, y: Float, z: Float, rad: Float, k: Float = 0f) = put(x, y, z, rad, 11f, 0f, 0f, 0f, 0f, k, 0f, 0f)

    /** 3D 띠 조각 — 원본 RIB(a, b, 비틀림 각 pa → pb, 반너비, 반두께) */
    fun rib(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, pa: Float, pb: Float, w: Float, th: Float, k: Float = 0f) =
        put(ax, ay, az, pa, 10f, bx, by, bz, w, k, th, pb)

    /** 매달린 실 하나 시작 — 이 뒤로 [strandEnd]까지 더한 부품(띠 조각 · 구슬, k = 0)이 한 실. 실은 부품 목록 맨 뒤에 둔다. */
    fun strandBegin() { strandAt = n }

    /** 실 하나 끝 — 부품들을 감싸는 상자(dp, 여유 [m])를 잡는다. 실은 4개까지. */
    fun strandEnd(m: Float = 2f) {
        val a = strandAt; strandAt = -1
        if (a < 0 || n <= a || ns >= 4) return
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        fun grow(x: Float, y: Float, z: Float, e: Float) {
            x0 = min(x0, x - e); y0 = min(y0, y - e); z0 = min(z0, z - e); x1 = maxOf(x1, x + e); y1 = maxOf(y1, y + e); z1 = maxOf(z1, z + e)
        }
        for (k in a until n) {
            val i = k * 4
            if (p[i] > 10.5f) grow(r[i], r[i + 1], r[i + 2], r[i + 3])   // 구슬
            else { val e = sqrt(q[i] * q[i] + q[i + 2] * q[i + 2]); grow(r[i], r[i + 1], r[i + 2], e); grow(p[i + 1], p[i + 2], p[i + 3], e) }   // 띠 조각: 끝점 ± 단면 반대각
        }
        val j = ns * 4
        sa[j] = x0 - m; sa[j + 1] = y0 - m; sa[j + 2] = z0 - m; sa[j + 3] = a.toFloat()
        sb[j] = x1 + m; sb[j + 1] = y1 + m; sb[j + 2] = z1 + m; sb[j + 3] = n.toFloat()
        ns++
    }

    @RequiresApi(33)
    fun apply(s: RuntimeShader, pxW: Int, pxH: Int, scale: Float) {
        val rw = pxW.toFloat(); val rh = pxH.toFloat()
        val ccx = rw / scale * .5f + off; val ccy = rh / scale * .5f
        // 부품 · 상자 자리를 무대 가운데(uCC) 기준으로 옮겨 넘김 — 셰이더의 거리 계산 좌표가 작아진다(정밀도)
        r.copyInto(rc, 0, 0, n * 4); p.copyInto(pc, 0, 0, n * 4)
        for (k in 0 until n) {
            val i = k * 4
            rc[i] -= ccx; rc[i + 1] -= ccy
            val ty = p[i]
            if (ty in 9.5f..10.5f) { pc[i + 1] -= ccx; pc[i + 2] -= ccy }   // 띠 조각 끝점 b
            else if (ty in 3.5f..4.5f) { rc[i + 2] -= ccx; rc[i + 3] -= ccy }   // 선분 끝점 b
        }
        s.setFloatUniform("uRes", rw, rh)
        s.setFloatUniform("uScale", scale)
        s.setFloatUniform("uT", t)
        s.setFloatUniform("uIr", ir)
        s.setFloatUniform("uGold", gold)
        s.setFloatUniform("uK1", K1[0], K1[1], K1[2])
        s.setFloatUniform("uK2", K2[0], K2[1], K2[2])
        s.setFloatUniform("uBg", BG[0], BG[1], BG[2])
        s.setFloatUniform("uN", n.toFloat())
        s.setFloatUniform("uR", rc); s.setFloatUniform("uP", pc); s.setFloatUniform("uQ", q)
        s.setFloatUniform("uCam", cam)
        s.setFloatUniform("uGl", glass)
        s.setFloatUniform("uOrb", orbit)
        s.setFloatUniform("uZb", zb)
        val qo = app.civilight.pro.core.effects.EffectsDebug.q4Override.value
        s.setFloatUniform("uQ4", if (qo == null) q4 else FloatArray(4) { if (qo[it] >= 0f) qo[it] else q4[it] })
        s.setFloatUniform("uDust", dust)
        s.setFloatUniform("uDbg", app.civilight.pro.core.effects.EffectsDebug.shaderDebug.value)
        // 빠른 길: 실 앞 부품 수 · 실 상자(가운데 기준) · 걸음 계수 · 2차 · 실 걸음 상한(1차 상한에서)
        val fs = fast && glass[0] > .5f
        val nsU = if (fs) ns else 0
        s.setFloatUniform("uNm", if (nsU > 0) sa[3] else n.toFloat())
        s.setFloatUniform("uNS", nsU.toFloat())
        for (k in 0 until 4) { val j = k * 4; sc[j] = sa[j] - ccx; sc[j + 1] = sa[j + 1] - ccy; sc[j + 2] = sa[j + 2]; sc[j + 3] = sa[j + 3]
            sd[j] = sb[j] - ccx; sd[j + 1] = sb[j + 1] - ccy; sd[j + 2] = sb[j + 2]; sd[j + 3] = sb[j + 3] }
        s.setFloatUniform("uSA", sc); s.setFloatUniform("uSB", sd)
        val q4s = if (qo == null) q4[0] else if (qo[0] >= 0f) qo[0] else q4[0]
        s.setFloatUniform("uStp", if (fs) stepK else .72f, min(q4s, STEPS2), min(q4s, STEPS_STRAND), if (fs) 1f else 0f)
        s.setFloatUniform("uMl", ml); s.setFloatUniform("uMs", ms); s.setFloatUniform("uOp", op); s.setFloatUniform("uOq", oq)
        s.setFloatUniform("uLt", light); s.setFloatUniform("uLA", la); s.setFloatUniform("uLB", lb)
        s.setFloatUniform("uHue", hue); s.setFloatUniform("uMt", mt); s.setFloatUniform("uGt", gt); s.setFloatUniform("uLq", lq); s.setFloatUniform("uFoc", foc)
        val b = box
        if (b != null) { s.setFloatUniform("uB0", b[0] - ccx, b[1] - ccy, b[2], 1f); s.setFloatUniform("uB1", b[3] - ccx, b[4] - ccy, b[5], 1f) }
        else { s.setFloatUniform("uB0", 0f, 0f, 0f, 0f); s.setFloatUniform("uB1", 0f, 0f, 0f, 0f) }
        // 화소마다 같은 값(원본 main 첫머리)
        val nr = min(rw * .62f, rh)
        val kk = ccy / (6.2f * .5f * rh / nr / 2.05f)
        s.setFloatUniform("uCC", ccx, ccy); s.setFloatUniform("uKK", kk); s.setFloatUniform("uNr", nr); s.setFloatUniform("uOffPx", off * scale)
        s.setFloatUniform("uNM", if (mt[3] > 0f) 1f else 0f)
        val cx = cos(cam[0]); val sx = sin(cam[0]); val cy = cos(cam[1]); val sy = sin(cam[1])
        s.setFloatUniform("uCs", cx, sx, cy, sy)
        s.setFloatUniform("uGr", cos(glass[1]), sin(glass[1]))
        // px(dp) → 월드(OBJ 역): p.yz *= rot(-pitch), p.xz *= rot(-yaw)
        fun w2(px: Float, py: Float, out: FloatArray) {
            val x = (px - ccx) / kk; var y = (ccy - py) / kk; var z = 0f
            val y2 = cy * y + sy * z; val z2 = -sy * y + cy * z; y = y2; z = z2
            out[0] = cx * x + sx * z; out[1] = y; out[2] = -sx * x + cx * z
        }
        // 카메라. 홈 「열기」로 퍼지는 동안(uOp.z)은 웅덩이를 내려다봐 막이 화면을 덮음(한 장면 안에서)
        var RO = RO0; var UU = UU0; var VV = VV0; var WW = WW0
        if (op[3] > 0f && op[2] > 0f) {
            val pc = FloatArray(3); w2(ccx, ccy + glass[3] + glass[2] * .99f, pc); val dv = op[2]
            val ro = FloatArray(3) { RO0[it] + (pc[it] + floatArrayOf(0f, 2.2f, .5f)[it] - RO0[it]) * dv }
            val ta0 = floatArrayOf(0f, -.12f, 0f)
            val ta = FloatArray(3) { ta0[it] + (pc[it] + floatArrayOf(0f, 0f, -.25f)[it] - ta0[it]) * dv }
            val w = norm(floatArrayOf(ta[0] - ro[0], ta[1] - ro[1], ta[2] - ro[2])); val u = norm(cross(w, floatArrayOf(0f, 1f, 0f)))
            RO = ro; WW = w; UU = u; VV = cross(u, w)
        }
        s.setFloatUniform("uRO", RO[0], RO[1], RO[2]); s.setFloatUniform("uUU", UU[0], UU[1], UU[2])
        s.setFloatUniform("uVV", VV[0], VV[1], VV[2]); s.setFloatUniform("uWW", WW[0], WW[1], WW[2])
        val lc = FloatArray(3); w2(ccx, ccy + glass[3], lc)
        val law = FloatArray(3); w2(la[0], la[1], law)
        val lbw = FloatArray(3); w2(lb[0], lb[1], lbw)
        s.setFloatUniform("uLC", lc[0], lc[1], lc[2])
        s.setFloatUniform("uLAw", law[0], law[1], law[2])
        s.setFloatUniform("uLBw", lbw[0], lbw[1], lbw[2])
        val d0 = lc[0] - RO[0]; val d1 = lc[1] - RO[1]; val d2 = lc[2] - RO[2]
        val dw = maxOf(d0 * WW[0] + d1 * WW[1] + d2 * WW[2], 1e-3f)
        s.setFloatUniform("uLCs", 2.05f * (d0 * UU[0] + d1 * UU[1] + d2 * UU[2]) / dw, 2.05f * (d0 * VV[0] + d1 * VV[1] + d2 * VV[2]) / dw)
    }

    companion object {
        const val MAX = 48
        /** 빠른 길의 유리 뒤 2차 걷기 걸음 상한(유리 속 — 에뮬레이터 디버그 색 5로 본 최대보다 넉넉히). */
        const val STEPS2 = 80f
        /** 빠른 길의 실 하나 걷기 걸음 상한. */
        const val STEPS_STRAND = 32f
        /** 토큰 색(탐정 테마) — 선형으로: glow #6C46C4 · markLine #A08F7C · 밤 먹 #111111 */
        val K1 = lin(0x6C, 0x46, 0xC4)
        val K2 = lin(0xA0, 0x8F, 0x7C)
        val BG = lin(0x11, 0x11, 0x11)
        private fun lin(r: Int, g: Int, b: Int) = floatArrayOf((r / 255f).pow(2.2f), (g / 255f).pow(2.2f), (b / 255f).pow(2.2f))
        // 카메라: ro (0,.25,6.2) → ta (0,-.12,0)
        val RO0 = floatArrayOf(0f, .25f, 6.2f)
        val WW0: FloatArray; val UU0: FloatArray; val VV0: FloatArray
        init {
            val w = norm(floatArrayOf(0f - RO0[0], -.12f - RO0[1], 0f - RO0[2]))
            val u = norm(cross(w, floatArrayOf(0f, 1f, 0f)))
            WW0 = w; UU0 = u; VV0 = cross(u, w)
        }
        private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        private fun norm(a: FloatArray): FloatArray { val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }
        val supported get() = Build.VERSION.SDK_INT >= 33
    }
}
