package app.civilight.pro.core.effects.hourglass

import androidx.compose.ui.graphics.Color
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.Ease
import app.civilight.pro.core.effects.mix
import app.civilight.pro.core.effects.stage.Lq3Frame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 모래시계 무대의 움직임(원본 liquid.py `hgBuild` · `hgHome` · `chOf` · `TILT`)을 Kotlin으로.
 * 매 프레임 [build]가 [Lq3Frame]을 채운다. 길이 단위 dp.
 */
internal class HourglassSim {
    private var t0 = Double.NaN
    private var hold: Double? = null
    private val tilt = TiltSpring()
    var nudgeAt = -1.0

    fun build(
        f: Lq3Frame, nowIn: Double, wDp: Float, hDp: Float,
        colors: HourglassColors, lit: Float, tiltX: Float, tiltY: Float,
        quality: EffectQuality, rm: Boolean, areaFraction: Float, areaCenter: Float, sizeScale: Float,
        flip: Float = 0f, open: FloatArray? = null, cardScale: Float = .64f,
    ) {
        // flip: 녹아 다시 굳음 0(모래시계) → 1(현상 액자 면). open: 홈 「열기」 녹음 [m, sp, dv, cut, amp, ph, rp, 곧게 서기 0‥1]
        // 디버그: 시각 고정(전후 그림 비교) — 모래 위상 = 고정 시각 % 주기
        val fixed = app.civilight.pro.core.effects.EffectsDebug.fixedClockMs.value
        val now = fixed ?: nowIn
        if (fixed != null) { t0 = 0.0; hold = null }
        if (t0.isNaN()) t0 = now - 2400
        f.clear()
        val W = wDp; val H = hDp; val Wa = W * areaFraction; val off = W * (areaCenter - .5f)
        val cx = W / 2 + off; val cy = H * .47f
        val Hh = min(H * .34f, Wa * .3f) * sizeScale; val s = Hh / 100f
        val FLOW = 5200.0; val FLIP = 1000.0; val CYC = FLOW + FLIP
        // 홈: 다 꺼지면 모래가 그 자리에서 멈춤, 다시 켜지면 멈춘 자리에서 흐름
        if (lit <= .02f && hold == null) hold = ((now - t0) % CYC)
        if (lit > .02f && hold != null) { t0 = now - hold!!; hold = null }
        // 누르면 살짝 반응: 340ms 동안 기울었다 돌아오며 속 모래가 출렁(감쇠 진동 1.5번)
        val u = if (nudgeAt >= 0 && !rm) ((now - nudgeAt) / 340.0).toFloat() else 1f
        val nud = if (u > 0f && u < 1f) .2f * sin(PI.toFloat() * 1.5f * u) * (1 - u).pow(1.4f) else 0f
        tilt.step(now, tiltX, tiltY, rm)
        val g = tilt.g; val p = tilt.p

        val ph = if (rm) FLOW * .55 else hold ?: ((now - t0) % CYC)
        val tt = if (rm) 3f else (now / 1000.0 % 10000.0).toFloat()
        var th = 0f; var fl = 1f; var flow = false
        val grav = g + nud; val roll = grav * .5f; val al = grav - roll
        val L = ArrayList<FloatArray>(8)
        fun lean(c: FloatArray, k: Float) = floatArrayOf(c[0] + sin(al) * k * sqrt(max(c[2], 0f) + 1), c[1], c[2])
        if (ph < FLOW) {
            fl = (1 - ph / FLOW).toFloat(); flow = fl > .01f && fl < .99f
            val T = topl(fl).map { lean(it, 2.2f) }; val B = pool(1 - fl).map { lean(it, 5f) }
            for (i in 0 until 4) { L += T[i]; L += B[i] }
        } else {
            val q = Ease.EMD(((ph - FLOW) / FLIP).toFloat()); th = PI.toFloat() * q
            val B = pool(1f); val T = topl(1f)
            for (i in 0 until 4) L += floatArrayOf(B[i][0] * (1 - q) - T[i][0] * q, B[i][1] * (1 - q) - T[i][1] * q, mix(B[i][2], T[i][2], q))
        }
        val thR = th + roll
        fun X(x: Float, y: Float) = floatArrayOf(cx + s * (x * cos(thR) - y * sin(thR)), cy - s * (x * sin(thR) + y * cos(thR)))
        fun sgm(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        val mlM = if (rm) (if (flip > .5f) 1f else 0f) else sgm(flip, 0f, .42f)
        val mlS = if (rm) (if (flip > .5f) 1f else 0f) else sgm(flip, .42f, .68f)
        val mlH = if (rm) (if (flip > .5f) 1f else 0f) else sgm(flip, .68f, 1f)
        val mk = if (open != null) min(1f, open[0] * 2.4f) else if (flip > 0f) mlM else 0f   // 녹는 동안 속 액체도 가운데로 모여 줄어듦
        if (mk < .99f) for (c in L) { val a = X(c[0], c[1]); f.cir(cx + (a[0] - cx) * (1 - .7f * mk), a[1] + (cy + Hh * .25f - a[1]) * .6f * mk, c[2] * s * (1 - mk), 10 * s) }
        if (flow && mk <= 0f) {
            val top = -86 + 32 * sqrt(1 - fl); val a = X(0f, 5f); val len = (5 - top) * s
            val a2 = a[0] + sin(grav) * len; val b2 = a[1] + cos(grav) * len
            f.seg(a[0], a[1], a2, b2, 1.4f * s, 1.4f * s, 1.4f * s, 4 * s)
            for (i in 0 until 2) { val d = ((tt * 1.6f + i * .5f) % 1f); f.cir(mix(a[0], a2, d), mix(a[1], b2, d), 2.6f * s, 4 * s) }
        }
        // 평소(녹지 · 열리지 않음) = 빠른 길: 1차 걷기는 유리 둘레 상자 안 유리만 + 실마다 자기 상자(Lq3Frame.fast)
        val fast = flip <= 0f && open == null
        // 매달린 실 넷 + 끝의 단서 조각(종이 쪽 둘 · 수정 둘) — 부품 목록 맨 뒤
        val gx = sin(grav); val gy = cos(grav)
        for (i in HANG.indices) {
            val (ox, ey, oz, kind) = HANG[i]
            val sw = if (rm) 0f else sin(tt * .6f + i * 1.9f) * 3 * s
            val x = cx + ox * Wa; val lh = H * ey + 6; val z = oz * Hh
            val ex = x + sw + gx * lh; val y1 = -6 + gy * lh
            if (fast) f.strandBegin()
            f.rib(x, -6f, z, ex, y1, z, 0f, 0f, .7f, .7f)
            if (kind == 0f) { val r = (if (rm) .4f else tt * .5f) + i; f.rib(ex, y1, z, ex + gx * 16 * s, y1 + gy * 16 * s, z, r, r + .2f, 7 * s, .8f) }
            else f.sph(ex + gx * 4 * s, y1 + gy * 4 * s, z, 3.6f * s)
            if (fast) f.strandEnd()
        }
        if (fast) {
            // 유리 둘레 상자: 판의 육각 외접 반지름 .635Hh · 반높이 .99Hh → 화면 면에서 돌아도 1.18Hh 안, 깊이 .55Hh. 속 액체 · 줄기도 이 안
            val e = Hh * 1.2f + 3f; val ez = Hh * .58f + 3f
            f.box = floatArrayOf(cx - e, cy - e, -ez, cx + e, cy + e, ez)
            f.fast = true; f.stepK = 1f
        }
        val ta = X(0f, 30f); val tb = X(0f, -76f)
        f.t = tt; f.ir = .7f; f.off = off
        f.cam[0] = .3f * sin(tt * .27f) + .08f; f.cam[1] = .06f * sin(tt * .2f) + .03f + p; f.cam[2] = 0f; f.cam[3] = 1f
        f.zb = Hh * 1.45f + W * .5f * kotlin.math.abs(sin(f.cam[0])) + H * .5f * kotlin.math.abs(sin(f.cam[1]))
        f.glass[0] = 1f; f.glass[1] = thR; f.glass[2] = Hh; f.glass[3] = cy - H / 2
        f.orbit[0] = .25f + .75f * lit; f.orbit[1] = .42f; f.orbit[2] = Hh * 1.32f; f.orbit[3] = tt * 1.4f
        f.light[0] = lit; f.light[1] = lit; f.light[2] = lit; f.light[3] = grav
        f.la[0] = ta[0]; f.la[1] = ta[1]; f.la[2] = if (th > 0) 1f else fl; f.la[3] = 0f
        f.lb[0] = tb[0]; f.lb[1] = tb[1]; f.lb[2] = if (th > 0) 1f else 1 - fl; f.lb[3] = 0f
        // 품질(원본 CVQ ql): 걸음 수 · 유리 안 굴절 · 바닥 되비침 · 먼지
        f.q4[0] = quality.steps; f.q4[1] = quality.glassWalk; f.q4[2] = quality.floorReflect; f.q4[3] = quality.dust
        tint(f, colors, lit)
        // 카드 면 = 빛줄기 · 빛 고리 없음 — 녹기 구간에서 옅어지고, 돌아갈 때 다시 굳는 구간에서 나타남(원본 hgHome)
        f.light[1] = lit * (1 - mlM); f.light[2] = lit * (1 - mlM); f.orbit[0] *= (1 - mlM)
        if (flip > 0f) {   // 녹아 다시 굳음: 녹기 0–.42 · 퍼짐 .42–.68 · 굳음 .68–1 (판 크기 = 카드 크기)
            val nrc = min(W * areaFraction * 1.55f, H) * cardScale
            val wob = if (rm) 0f else (sin(PI.toFloat() * mlS) * .9f + (if (mlS >= .999f) (1 - mlH) * (1 - mlH) * cos(mlH * 14) * .7f else 0f)) * Hh * .06f
            f.ml[0] = mlM; f.ml[1] = mlS; f.ml[2] = mlH; f.ml[3] = 1f
            f.ms[0] = .268f * nrc; f.ms[1] = .392f * nrc; f.ms[2] = wob; f.ms[3] = tt * 9
            if (flip >= .999f || (rm && flip > .5f)) f.glass[0] = 0f   // 다 굳으면 몸은 없음 — 그 자리에 카드 그림판
            f.dust[0] = .6f * mlH * lit; f.dust[1] = 7f; f.dust[2] = Hh * 1.3f   // 현상 액자 = 금 먼지 일곱 점(굳는 구간에서 나타남)
            f.la[2] *= 1 - mlM; f.lb[2] *= 1 - mlM
        }
        if (open != null) {   // 홈 「열기」: 한 덩이로 녹아 처지고 · 흘러내려 고이고 · 퍼져 화면을 덮음(셰이더 sdSlump · sdDrips · sdPool)
            val m = open[0]; val w = if (open.size > 8) open[8] else 1f   // w: 열기 무게(액자 보기 근사에서 녹아 다시 굳음 → 열기로 넘어가는 동안 0 → 1)
            fun mx(a: Float, b: Float) = a + (b - a) * w
            val g1 = f.glass[1]; val n0 = (PI * kotlin.math.round(g1 / PI)).toFloat()
            f.glass[1] = n0 + (g1 - n0) * (1 - open[7])   // 기운 채로 눌러도 녹기 첫머리에 곧게 섬(가까운 쪽으로)
            for (i in 0 until 4) { f.op[i] = if (i == 3) w else open[i]; f.oq[i] = open[3 + i] }
            f.light[0] *= mx(1f, (1 - m) * (1 - m)); f.light[1] *= mx(1f, 1 - m); f.light[2] *= mx(1f, 1 - m)
            f.orbit[0] *= mx(1f, (1 - m) * (1 - m)); f.la[2] *= mx(1f, 1 - m); f.lb[2] *= mx(1f, 1 - m)
            f.cam[0] *= 1 - open[2]; f.cam[1] *= 1 - min(1f, m * 3) * w   // 녹기 첫 1/3 동안 카메라 기울기가 풀림
            f.zb = 1e5f; f.dust.fill(0f)
            f.cam[2] = cy + Hh * .99f + 1.5f   // 받침 면(옅은 바닥 빛 · 그림자 · 되비침) — 셰이더가 녹기와 함께, 열기 무게만큼 나타나게
        }
    }

    companion object {
        /** 고치는 칸 강조: 원본 pu = .5 + .5 sin(t · 1.6π) — 1.25초 주기. 광원 칸이면 빛도 35%까지 세짐. */
        fun focus(f: Lq3Frame, slot: HourglassSlot?, now: Double, rm: Boolean) {
            f.foc.fill(0f)
            if (slot == null) return
            val pu = if (rm) .7f else (.5 + .5 * kotlin.math.sin(now / 1000.0 * Math.PI * 1.6)).toFloat()
            f.foc[slot.ordinal] = pu
            if (slot == HourglassSlot.Light) for (i in 0 until 3) f.light[i] *= 1 + .35f * pu
        }
        private val HANG = arrayOf(floatArrayOf(-.4f, .52f, -.5f, 0f), floatArrayOf(-.27f, .3f, .35f, 1f), floatArrayOf(.29f, .42f, -.3f, 1f), floatArrayOf(.41f, .24f, .45f, 0f))
        private fun topl(f: Float): List<FloatArray> { val r = sqrt(f); return listOf(floatArrayOf(0f, 8 + 26 * r, 22 * r), floatArrayOf(0f, 6 + 6 * r, 7 * r), floatArrayOf(-14 * r, 22 + 30 * r, 15 * r), floatArrayOf(14 * r, 22 + 30 * r, 15 * r)) }
        private fun pool(g: Float): List<FloatArray> { val r = sqrt(g); return listOf(floatArrayOf(0f, -86 + 16 * r, 16 * r), floatArrayOf(0f, -86 + 24 * r, 9 * r), floatArrayOf(-22 * r, -86 + 12 * r, 12 * r), floatArrayOf(22 * r, -86 + 12 * r, 12 * r)) }

        private fun lum(c: Color) = .299f * c.red + .587f * c.green + .114f * c.blue
        /** 빛 · 액체: 밝기 1, 채도 1.9배(HDR 빛이라) — 원본 hueOfHex */
        private fun hueOf(c: Color, out: FloatArray, w: Float) {
            val l = max(lum(c), .05f)
            out[0] = 1 + (c.red / l - 1) * 1.9f; out[1] = 1 + (c.green / l - 1) * 1.9f; out[2] = 1 + (c.blue / l - 1) * 1.9f; out[3] = w
        }
        /** 금속 · 유리: 곱하는 색, 어두운 색일수록 어둡게 — 원본 tintOfHex 뒤 blend(k) */
        private fun tintOf(c: Color, keep: Float, k: Float, out: FloatArray) {
            val l = max(lum(c), .05f); val dk = .55f + .45f * min(1f, l * 1.6f)
            val ch = floatArrayOf(c.red, c.green, c.blue)
            for (i in 0 until 3) { val t = (1 + (ch[i] / l - 1) * keep) * dk; out[i] = 1 + (t - 1) * k }
            out[3] = 1f
        }

        /** 원본 chOf의 「칸마다 직접 고른 색」 길 — 네 칸이 모두 정해진 경우. lit가 0이면 무채 은. */
        fun tint(f: Lq3Frame, c: HourglassColors, lit: Float) {
            val l = lit.coerceIn(0f, 1f)
            tintOf(c.clock, .9f, l, f.mt)
            tintOf(c.glass, .8f, .9f * l, f.gt)
            hueOf(c.liquid, f.lq, l)
            hueOf(c.light, f.hue, l)
        }
    }
}

/** 기울기 스프링(강성 60 · 감쇠비 0.7) — 원본 TILT. 입력은 -1‥1, [g] · [p]는 라디안(중력 ±35° · 앞뒤 ±8.6°). */
internal class TiltSpring {
    var g = 0f; private set
    var p = 0f; private set
    private var vg = 0f; private var vp = 0f; private var last = 0.0

    fun step(now: Double, tx: Float, ty: Float, rm: Boolean) {
        val dt = if (last > 0) min(.05, (now - last) / 1000).toFloat() else 0f
        last = now
        if (dt <= 0f) return
        val k = 60f; val c = 2 * .7f * sqrt(k)
        val gT = if (rm) 0f else tx * GMAX; val pT = if (rm) 0f else ty * PMAX
        vg += (k * (gT - g) - c * vg) * dt; g += vg * dt
        vp += (k * (pT - p) - c * vp) * dt; p += vp * dt
        if (rm) { g = 0f; p = 0f; vg = 0f; vp = 0f }
    }

    companion object {
        const val GMAX = .61f
        const val PMAX = .15f
    }
}
