package app.civilight.pro.core.effects.light

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 빛의 식(시안의 lux_field.js를 그대로 옮긴 것). 장면마다 한 번의 셈은 여기, 화소마다의 셈은 [LIGHT_SHADER].
 * 짜임(넓게 겹친 일곱 얼룩 · 옅은 안개 위의 마루 한 줄)은 voice-glow(https://github.com/Jakubantalik/Libraries.dev, MIT License,
 * Copyright (c) 2026 Jakub Antalik)에서 옮김. 전문은 assets/licenses/voice-glow.txt.
 * 길이는 모두 dp, 시간은 초.
 */

/** 빛 한 장의 자세. 뜻은 시안 lux.js의 u와 같다. */
internal class LightPose {
    /** 키(1이면 그대로, 0이면 가라앉음). */
    var k = 1f
    /** 솟음 0–1. */
    var lv = 0f
    /** 한 자리의 솟음: 가로 0–1 · 폭 · 세기. */
    var bx = 0.5f
    var bw = 0.2f
    var ba = 0f
    /** 바닥의 빛이 둘레로 옮겨 간 만큼. */
    var mv = 0f
    /** 바닥은 그대로 두고 둘레로 이어지는 만큼 0–1(스크롤 · 연결). */
    var loc = 0f
    /** 둘레를 탄 빛의 머리와 꼬리(아래 가운데 0 → 위 가운데 1). */
    var head = -1f
    var tail = -1f
    /** 가운데에서 양쪽으로 번진 만큼(1이면 폭 전체). */
    var open = 1f
    /** 전체 짙기. */
    var a = 1f
    /** 위아래 뒤집기. */
    var top = false

    fun reset() { k = 1f; lv = 0f; bx = 0.5f; bw = 0.2f; ba = 0f; mv = 0f; loc = 0f; head = -1f; tail = -1f; open = 1f; a = 1f; top = false }
}

/**
 * 글이 놓이는 자리에서 빛을 줄이는 가림(시안의 CSS mask). [z] = 바닥에서 온전한 높이.
 * [link]가 거짓이면 종이(가운데는 늘 [cap]), 참이면 연결의 판(위로 갈수록 0, 버튼 줄은 [foot]).
 * 가장자리(글이 없는 24 안쪽)는 늘 온전하다. 시안은 곧은 경사에 종이의 바닥 변이 빠져 있어, 둘레를 탈 때 양옆의 빛이
 * 세로 띠로 갈라지고 아래 모서리에서 끊긴다. 네 변을 같은 폭의 매끈한 경사로 이어 한 바퀴로 만든다.
 * 연결의 판에서는 둘레를 도는 만큼(ring)만 가장자리를 살린다. 바닥에 고인 빛까지 살리면 양끝이 밝은 토막으로 떨어져 보인다.
 */
internal class LightVeil(var z: Float, val cap: Float, val foot: Float, val link: Boolean) {
    /** 연결의 바닥에서 [base]가 [foot]까지 줄어드는 높이. 막대에서는 글이 바닥 가까이 놓이므로 짧게. */
    var ramp = 14f
    /** 바닥 끝의 짙기. 막대에서는 [foot]에 가깝게 낮춘다. 짧은 경사로 온전하게 두면 바닥에 밝은 줄이 따로 그어진다. */
    var base = 1f

    fun at(x: Float, y: Float, w: Float, h: Float, ring: Float = if (link) 0f else 1f): Float {
        val up = h - y
        val a = if (link) 5f else 6f
        val b = if (link) 20f else 24f
        val low = when {
            !link -> 1 - (1 - fade(up, z, z + 48)) * (1 - cap)
            up < ramp -> base + (foot - base) * smooth(0f, ramp, up)
            up < z -> foot
            up < z + 48 -> foot + (cap - foot) * (up - z) / 48
            else -> cap * fade(up, z + 48, z + 140)
        }
        // 가장 가까운 변에서의 깊이. 모서리에서는 안쪽도 둥글게 돈다
        val c = b * 1.5f
        val ex = max(0f, c - min(x, w - x))
        val ey = max(0f, c - (if (link) y else min(y, up)))
        return 1 - (1 - low) * mix(1f, smooth(a, b, c - sqrt(ex * ex + ey * ey)), ring)
    }

    private fun fade(v: Float, a: Float, b: Float) = 1 - ((v - a) / (b - a)).coerceIn(0f, 1f)

    companion object {
        /** 모든 글자색이 4.5:1을 지키는 가장 큰 짙기(시안 glow.py의 CAP. 실제로 그린 화소로 잰 값). */
        fun cap(palette: LightPalette, dark: Boolean) = when (palette) {
            LightPalette.Book -> if (dark) 0.40f else 0.22f
            LightPalette.Spectrum -> if (dark) 0.32f else 0.18f
        }
        /** 연결의 아래 줄. 시안의 FOOT(.92 · .58)은 검은 바탕에서 잰 것이라, 그보다 밝은 판의 면에서 다시 재어 조금 낮춘다. */
        fun foot(palette: LightPalette, dark: Boolean) = when (palette) {
            LightPalette.Book -> if (dark) 0.88f else 1f
            LightPalette.Spectrum -> if (dark) 0.56f else 1f
        }
    }
}

/** 색 묶음 하나의 밝은 쪽이나 어두운 쪽. */
private class Tone(
    /** 얼룩 일곱. */
    val pal: IntArray,
    /** 얼룩이 겹치는 폭. */
    val wide: Float,
    /** 색결이 마루를 따라 휘는 만큼. */
    val tilt: Float,
    /** 색조가 숨 쉬는 폭 · 밝기 · 채도. */
    val hue: Float, val br: Float, val st: Float,
    /** 안개 · 마루 아래의 몸 · 몸의 위쪽 비율 · 마루 · 마루에 섞는 흰빛. */
    val haze: Float, val body: Float, val low: Float, val edge: Float, val white: Float,
    /** 마루의 폭을 따라 색이 갈리는 가는 띠와 남기는 밑색. */
    val crest: Float = 0f, val keep: Float = 0f, val band: IntArray = IntArray(3),
    /** 잿빛이 된 자리의 색기를 살리는 만큼. */
    val boost: Float = 0f,
)

private fun rgb(r: Int, g: Int, b: Int) = (r shl 16) or (g shl 8) or b
private fun ch(c: Int, i: Int) = ((c shr (16 - 8 * i)) and 255) / 255f

// 밝은 화면은 한 단계 깊은 색. 옅은 색을 칠하면 흰 바탕에서 형광으로 뜬다.
private val BookLight = Tone(
    intArrayOf(rgb(33, 144, 197), rgb(66, 82, 209), rgb(101, 72, 215), rgb(206, 72, 151), rgb(232, 132, 49), rgb(218, 72, 106), rgb(135, 66, 202)),
    wide = 2.62f, tilt = 0.9f, hue = 0.35f, br = 1f, st = 1.05f, haze = 0.3f, body = 0.92f, low = 0.46f, edge = 0.05f, white = 0f,
)
private val BookDark = Tone(
    intArrayOf(rgb(53, 173, 224), rgb(84, 104, 238), rgb(122, 95, 240), rgb(229, 100, 176), rgb(255, 159, 69), rgb(240, 96, 130), rgb(160, 88, 230)),
    wide = 2.62f, tilt = 0.9f, hue = 0.5f, br = 1.12f, st = 1.15f, haze = 0.42f, body = 0.48f, low = 0.5f, edge = 0.27f, white = 0.45f,
)
private val SpectrumLight = Tone(
    intArrayOf(rgb(214, 38, 92), rgb(224, 112, 16), rgb(22, 152, 92), rgb(14, 146, 142), rgb(22, 128, 204), rgb(66, 74, 214), rgb(134, 52, 212)),
    wide = 2.8f, tilt = 0f, hue = 0.6f, br = 1f, st = 0.92f, haze = 0.34f, body = 0.9f, low = 0.46f, edge = 0f, white = 0f,
    crest = 0.08f, keep = 0.85f, band = intArrayOf(rgb(198, 64, 96), rgb(40, 140, 170), rgb(92, 92, 214)), boost = 0.3f,
)
private val SpectrumDark = Tone(
    intArrayOf(rgb(90, 100, 255), rgb(60, 220, 130), rgb(60, 190, 255), rgb(255, 70, 120), rgb(175, 70, 255), rgb(255, 150, 40), rgb(40, 200, 190)),
    wide = 2f, tilt = 0f, hue = 1f, br = 1.1f, st = 0.66f, haze = 0.72f, body = 0.2f, low = 0.7f, edge = 0f, white = 0f,
    crest = 0.5f, keep = 0.35f, band = intArrayOf(rgb(255, 120, 120), rgb(190, 255, 232), rgb(150, 160, 255)), boost = 0f,
)

private const val TAU = 2 * PI
/** 얼룩의 자리 · 폭. */
private val Spots = floatArrayOf(-108f, 42f, -72f, 48f, -36f, 54f, 0f, 74f, 36f, 54f, 72f, 48f, 108f, 42f)
/** 흘러 다니는 봉우리: 물결 사이의 거리(폭의 배) · 뾰족함 · 높이 · 가로지르는 초(음수면 왼쪽으로) · 첫 자리. */
private val Peaks = doubleArrayOf(1.25, 2.9, .92, 13.0, .30, 1.7, 3.4, .84, 23.0, .92, 2.3, 5.0, .66, -31.0, 1.35)
/** 둘레를 탈 때 그리는 폭. 빛은 60에서 끝나지만 둥근 모서리의 안쪽에서는 조금 더 들어온다. */
private const val RIM = 72f
/** 마루의 띠: 굵기 · 사이의 거리. */
private const val BAND = 13f

internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** 한 장면의 값. 배열을 다시 쓰므로 장면마다 새로 만드는 것이 없다. */
internal class LightField {
    private var w = 1f
    private var h = 1f
    private lateinit var tone: Tone
    private var dark = false
    private val frame = FloatArray(4)
    private val move = FloatArray(4)
    private val run = FloatArray(4)
    private val path = FloatArray(4)
    private val turn = FloatArray(4)
    private val rise = FloatArray(4)
    private val tap = FloatArray(4)
    private val peak = FloatArray(12)
    private val lobe = FloatArray(28)
    private val wide = FloatArray(7)
    private val look = FloatArray(4)
    private val look2 = FloatArray(4)
    private val crest = FloatArray(4)
    private val band = FloatArray(12)
    private val veil = FloatArray(4)
    private val bend = FloatArray(4)

    /** 빛이 닿는 가장 높은 곳 · 둘레를 탈 때 옆과 위의 폭. 이 바깥은 그리지 않는다. */
    var reach = 0f
        private set
    var side = 0f
        private set

    /** [w] × [h] 종이에 [u] 자세의 빛을 [tm]초의 모습으로. */
    fun frame(w: Float, h: Float, tm: Double, dark: Boolean, palette: LightPalette, u: LightPose) {
        this.w = w; this.h = h; this.dark = dark
        val c = when (palette) {
            LightPalette.Book -> if (dark) BookDark else BookLight
            LightPalette.Spectrum -> if (dark) SpectrumDark else SpectrumLight
        }
        tone = c
        fun wave(p: Double, f: Double = 0.0) = sin(TAU * tm / p + f).toFloat()
        val z = w / 475f
        val m = u.mv
        val m1 = 1 - (1 - m).toDouble().pow(2.4).toFloat()
        val breath = .5f + .24f * wave(6.1) + .16f * wave(9.7, 1.9) + .10f * wave(15.3, 4.0)
        // 둘레: 아래 가운데에서 위 가운데까지의 반 바퀴
        val rv = min(56f, w / 4)
        val la = w / 2 - rv
        val lc = PI.toFloat() * rv / 2
        val half = 2 * la + 2 * lc + h - 2 * rv
        // 얇은 막대에서는 끝을 통째로 둥글게(빛의 폭 60보다 작은 모서리는 옆과 위아래가 만나는 자리에 금이 간다)
        val rho = min(130f, min(w * .28f, max(h * .28f, min(h / 2, 60f))))
        // 색: 색조는 거의 제자리에서 숨만 쉰다
        val span = 651 * z
        val flow = 24.0 * z * tm + 16 * z * wave(11.3, 1.0) + 22 * z * wave(18.1, 3.0)
        hue(c, 14 * wave(12.0) + 9 * wave(19.7, 2.0))
        for (i in 0 until 7) {
            val at = Spots[i * 2] / 36 * 93 * z + flow
            lobe[i * 4 + 3] = (at - span * floor(at / span + .5)).toFloat()
            wide[i] = 1 / ((Spots[i * 2 + 1] * .55f + 30) * c.wide * z)
        }
        val a = mix(mix(28f, 54f, .62f + .3f * breath), mix(80f, 94f, breath), u.lv) * u.k
        val ry = mix(mix(132f, 222f, u.lv) * (.35f + .65f * u.k), 60f, m)
        for (i in 0 until 3) {
            val d = Peaks[i * 5]; val s = Peaks[i * 5 + 1]; val tall = Peaks[i * 5 + 2]; val v = Peaks[i * 5 + 3]; val p = Peaks[i * 5 + 4]
            val height = tall * (.9 + .1 * wave(17.0 + 5 * i, i * 2.0))
            peak[i * 4] = (TAU / d / w).toFloat()
            peak[i * 4 + 1] = s.toFloat()
            peak[i * 4 + 2] = (height * height).toFloat()
            peak[i * 4 + 3] = ((TAU * (p + tm / v + .02 * wave(13.0 + 4 * i, i.toDouble())) / d) % TAU).toFloat()
        }
        val glow = mix(.46f + .2f * breath, .9f + .1f * breath, u.lv) * (1 - m) + .5f * m
        fill(frame, w, h, 1f, if (u.top) 1f else 0f)
        fill(move, m, m1, u.loc, u.a)
        // 한 바퀴를 다 도는 빛은 두 머리가 위에서 만나므로 색도 거기서 한 고리로 이어지게 한다
        bend[0] = if (u.tail > -1) (span / 2 - la) / (half - la) else .34f
        bend[1] = u.open
        // 위에서 만나는 두 끝의 값이 같도록 물결은 한 바퀴에 정수 번
        fill(run, u.head, u.tail, ((tm * .9) % TAU).toFloat(), (TAU * max(1.0, floor(.022 * half / TAU + .5)) / (2 * half)).toFloat())
        fill(path, la, lc, half, rv)
        fill(turn, rho, (lc + 2 * rho - 2 * rv) * 2 / PI.toFloat(), ry, mix(1f, span / (2 * half), m1))
        fill(rise, a, 14 + .25f * a, mix(mix(20f, 28f, u.lv), 9f, m), .45f + .55f * glow)
        fill(tap, (u.bx - .5f) * w, 1 / (u.bw * w), 46 * u.ba * u.k, span)
        fill(look, c.haze, c.body, c.low, c.edge)
        fill(look2, c.white, c.tilt, if (dark) 1f else 0f, c.boost)
        fill(crest, c.crest, BAND, BAND, c.keep)
        for (i in 0 until 3) for (j in 0 until 3) band[i * 4 + j] = ch(c.band[i], j)
        side = if (m > 0 || u.loc > 0) RIM else 0f
        reach = min(h, max(side, if (m > .999f) 0f else ry))
    }

    /** 색조 돌림 · 밝기 · 채도(CSS hue-rotate · brightness · saturate와 같은 식). 섞기는 빛의 세기에서 하므로 제곱해 둔다. */
    private fun hue(t: Tone, deg: Float) {
        val a = deg * t.hue * TAU / 360
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        for (i in 0 until 7) {
            val r = ch(t.pal[i], 0); val g = ch(t.pal[i], 1); val b = ch(t.pal[i], 2)
            val x = ((LR + c * .787f - s * .213f) * r + (LG - c * .715f - s * .715f) * g + (LB - c * .072f + s * .928f) * b) * t.br
            val y = ((LR - c * .213f + s * .143f) * r + (LG + c * .285f + s * .14f) * g + (LB - c * .072f - s * .283f) * b) * t.br
            val z = ((LR - c * .213f - s * .787f) * r + (LG - c * .715f + s * .715f) * g + (LB + c * .928f + s * .072f) * b) * t.br
            val grey = LR * x + LG * y + LB * z
            lobe[i * 4] = sq(grey + (x - grey) * t.st)
            lobe[i * 4 + 1] = sq(grey + (y - grey) * t.st)
            lobe[i * 4 + 2] = sq(grey + (z - grey) * t.st)
        }
    }

    private fun sq(v: Float): Float { val c = v.coerceIn(0f, 1f); return c * c }
    private fun fill(o: FloatArray, a: Float, b: Float, c: Float, d: Float) { o[0] = a; o[1] = b; o[2] = c; o[3] = d }

    /** 셰이더에 이번 장면을 넣는다. [density] = 화소 / dp. */
    fun push(s: LightShader, density: Float, v: LightVeil) {
        frame[2] = 1 / density
        fill(veil, v.z, v.cap, v.foot, if (v.link) 1f else 0f)
        bend[2] = v.ramp
        bend[3] = v.base
        s.set("uFrame", frame); s.set("uMove", move); s.set("uRun", run); s.set("uPath", path); s.set("uTurn", turn)
        s.set("uRise", rise); s.set("uTap", tap); s.set("uPeak", peak); s.set("uLobe", lobe); s.set("uWide", wide)
        s.set("uLook", look); s.set("uLook2", look2); s.set("uCrest", crest); s.set("uBand", band); s.set("uVeil", veil); s.set("uBend", bend)
    }

    /**
     * 쉬는 빛의 한 화소를 [out]에(빨 · 초 · 파 · 짙기, 곱하지 않은 값). 셰이더를 못 쓰는 기기의 멈춘 그림용이라 둘레를 타지 않는 식만 있다.
     */
    fun still(x: Float, y: Float, out: FloatArray) {
        out[3] = 0f
        val v = h - y
        val q = x - w / 2
        val ry = turn[2]
        if (v > ry) return
        var s = .05f
        var d = 0f
        for (i in 0 until 3) {
            val a = q * peak[i * 4] - peak[i * 4 + 3]
            val e = exp(peak[i * 4 + 1] * (cos(a) - 1))
            val g = peak[i * 4 + 2] * e * e
            s += g
            d -= g * peak[i * 4 + 1] * sin(a) * peak[i * 4]
        }
        val crown = sqrt(s)
        val top = (rise[0] + rise[1] * .6f) * 1.1f
        var r = top * crown - rise[1] * .6f
        var slope = top * d / crown
        if (tap[2] > .1f) { val t = (q - tap[0]) * tap[1]; val b = tap[2] * exp(-t * t); r += b; slope -= 2 * t * tap[1] * b }
        val nn = 1 / sqrt(1 + slope * slope)
        val dist = (v - r) * nn
        val vy = v / (ry * (.52f + .48f * min(1f, crown)))
        if (vy >= 1) return
        val cd = q + tone.tilt * dist.coerceIn(-40f, 40f) / nn
        var sum = 0f
        for (j in 0 until 3) out[j] = 0f
        for (i in 0 until 7) {
            var a = cd - lobe[i * 4 + 3]
            a = (a - tap[3] * floor(a / tap[3] + .5f)) * wide[i]
            val o = 1 - a * a
            if (o > 0) { val p = o * o; sum += p; for (j in 0 until 3) out[j] += lobe[i * 4 + j] * p }
        }
        val en = rise[3]
        val so = rise[2]
        val ms = 1 - vy * vy
        val cr = tone.edge * exp(-dist * dist / 162) * en
        val body = tone.body * (1 - smooth(-so, so * 1.15f, dist)) * (tone.low + (1 - tone.low) * exp(-v / (if (dark) 16f else 24f))) * en
        var alpha = 1 - (1 - tone.haze * ms * ms * en) * (1 - body) * (1 - cr)
        if (alpha < .002f) return
        val k = tone.white * cr / alpha
        for (j in 0 until 3) out[j] = mix(sqrt(out[j] / sum), 1f, k)
        if (tone.crest > 0) {
            val g = (out[0] + out[1] + out[2]) / 3
            val chroma = max(out[0], max(out[1], out[2])) - min(out[0], min(out[1], out[2]))
            val lift = 1 + tone.boost * (1 - smooth(.06f, .5f, chroma))
            for (j in 0 until 3) out[j] = (g + (out[j] - g) * lift).coerceIn(0f, 1f)
            val cs = tone.crest * en * smooth(.25f, .8f, min(1f, crown))
            for (i in 0 until 3) {
                val e = (dist - (1 - i) * BAND) / (if (i == 1) BAND else BAND * 1.25f)
                val p = cs * (if (i == 1) 1f else .7f) * exp(-e * e)
                val o = p + alpha * (1 - p)
                for (j in 0 until 3) out[j] = ((band[i * 4 + j] * (1 - tone.keep) + out[j] * tone.keep) * p + out[j] * alpha * (1 - p)) / o
                alpha = o
            }
        }
        out[3] = alpha
    }

    private companion object { const val LR = .213f; const val LG = .715f; const val LB = .072f }
}

/**
 * 화소마다의 셈. AGSL(안드로이드)과 SkSL(웹)에서 같은 글자 그대로 돈다: 한쪽에만 있는 문법을 쓰지 않는다.
 * 나가는 색은 짙기를 곱한 값이고, 옅은 자리에 층이 보이지 않게 한 칸보다 작은 흩뿌림을 더한다.
 * voice-glow(MIT, Copyright (c) 2026 Jakub Antalik)의 짜임에서 옮김.
 */
internal const val LIGHT_SHADER = """
uniform float4 uFrame;   // 폭, 높이(dp), dp/화소, 위아래 뒤집기
uniform float4 uMove;    // 둘레로 옮겨 간 만큼, 그 곡선, 바닥을 둔 채 둘레로 잇는 만큼, 전체 짙기
uniform float4 uRun;     // 머리, 꼬리, 물결의 때, 물결의 촘촘함
uniform float4 uPath;    // 둘레: 바닥의 반, 모서리, 반 바퀴, 모서리의 반지름
uniform float4 uTurn;    // 둥근 네모의 반지름, 그 자리의 배율, 빛의 키, 색의 배율
uniform float4 uRise;    // 마루의 높이, 바닥, 부드러움, 세기
uniform float4 uTap;     // 누른 자리, 1/폭, 높이, 색이 되풀이되는 거리
uniform float4 uPeak[3]; // 봉우리: 물결, 뾰족함, 높이의 제곱, 때
uniform float4 uLobe[7]; // 얼룩: 색(제곱), 자리
uniform float uWide[7];  // 얼룩: 1/폭
uniform float4 uLook;    // 안개, 몸, 몸의 위쪽, 마루
uniform float4 uLook2;   // 흰빛, 휨, 어두운 화면, 색기
uniform float4 uCrest;   // 띠의 짙기, 굵기, 거리, 밑색
uniform float4 uBand[3]; // 띠의 색
uniform float4 uVeil;    // 온전한 높이, 한도, 버튼 줄의 한도, 연결의 판
uniform float4 uBend;    // 모서리 너머에서 색이 흐르는 배율, 가운데에서 번진 만큼, 연결의 바닥이 줄어드는 높이 · 바닥 끝의 짙기

float away(float v, float a, float b) { return 1.0 - clamp((v - a) / (b - a), 0.0, 1.0); }

float veil(float x, float y) {
  float Y = uFrame.y - y, z = uVeil.x, a = 6.0 - uVeil.w, b = 24.0 - 4.0 * uVeil.w, low;
  if (uVeil.w < 0.5) low = 1.0 - (1.0 - away(Y, z, z + 48.0)) * (1.0 - uVeil.y);
  else if (Y < uBend.z) low = mix(uBend.w, uVeil.z, smoothstep(0.0, uBend.z, Y));
  else if (Y < z) low = uVeil.z;
  else if (Y < z + 48.0) low = mix(uVeil.z, uVeil.y, (Y - z) / 48.0);
  else low = uVeil.y * away(Y, z + 48.0, z + 140.0);
  // 가장 가까운 변에서의 깊이. 모서리에서는 안쪽도 둥글게 돈다
  float c = b * 1.5, ex = max(0.0, c - min(x, uFrame.x - x)), ey = max(0.0, c - (uVeil.w < 0.5 ? min(y, Y) : y));
  return 1.0 - (1.0 - low) * mix(1.0, smoothstep(a, b, c - sqrt(ex * ex + ey * ey)), max(1.0 - uVeil.w, uMove.z));
}

half4 main(float2 at) {
  float W = uFrame.x, H = uFrame.y, m = uMove.x, loc = uMove.z;
  float x = at.x * uFrame.z, y0 = at.y * uFrame.z, y = mix(y0, H - y0, uFrame.w), Y = H - y;
  // 자리: v = 변에서 안쪽으로, q = 둘레를 따라(아래 가운데 0)
  float v = Y, q = x - W * 0.5, cq = q, win = 1.0, up = m;
  if (m > 0.0 || loc > 0.0) {
    float La = uPath.x, Lc = uPath.y, P = uPath.z, rho = uTurn.x;
    float sd = x < W * 0.5 ? -1.0 : 1.0, X = abs(x - W * 0.5), V = y < H * 0.5 ? y : Y;
    float dx = X - W * 0.5 + rho, dy = rho - V, n, s;
    // 모서리는 둥근 네모(넷째 제곱)로 돈다. 깊이도 둘레 자리도 끊기지 않는다
    if (dx > 0.0 && dy > 0.0) { float a = dx * dx, b = dy * dy; n = rho - sqrt(sqrt(a * a + b * b)); s = W * 0.5 - rho + atan(dx, dy) * uTurn.y; }
    else if (dx > 0.0) { n = W * 0.5 - X; s = La + Lc + V - uPath.w; }
    else { n = V; s = X; }
    if (y < H * 0.5) s = P - s;
    float g = mix(uMove.y, 1.0, loc);
    v += (n - Y) * g;
    q += (sd * s - q) * g;
    cq = s > La ? mix(q, sd * (La + (s - La) * uBend.x), loc) : q;
    // 모서리 가까이에서는 낮고 가늘게. 두 변의 빛이 만나 꺾이는 금이 생기지 않는다
    up = 1.0 - (1.0 - m) * (1.0 - smoothstep(La * 0.3, La + Lc * 0.25, s) * mix(smoothstep(0.0, 0.3, m), 1.0, loc));
    if (v > 16.0) v += (v - 16.0) * (v - 16.0) / (v + 30.0) * 1.7 * up * (1.0 - m);
    float gs = s / P;
    win = smoothstep(uRun.y, uRun.y + 0.3, gs) * (1.0 - smoothstep(uRun.x - 0.26, uRun.x, gs));
    // 쉬던 빛이 둘레로 넘어가는 첫 순간에 양끝이 툭 꺼지지 않게
    win = mix(1.0, win, max(loc, smoothstep(0.0, 0.12, m)));
    // 얇은 막대에서는 위아래 변의 빛이 가운데에서 맞닿기 전에 옅어진다
    win *= 1.0 - g * clamp((120.0 - H) / 56.0, 0.0, 1.0) * smoothstep(0.25, 1.0, n / (H * 0.5));
  }
  if (uBend.y < 1.0) win *= 1.0 - smoothstep(uBend.y * 1.5 - 0.5, uBend.y * 1.5, abs(q) / (W * 0.5));
  if (v > uTurn.z || win < 0.004) return half4(0.0);
  // 마루의 높이 r와 기울기 sl
  float S = 0.05, D = 0.0;
  for (int i = 0; i < 3; i++) {
    float a = q * uPeak[i].x - uPeak[i].w, e = exp(uPeak[i].y * (cos(a) - 1.0)), g = uPeak[i].z * e * e;
    S += g;
    D -= g * uPeak[i].y * sin(a) * uPeak[i].x;
  }
  float P1 = sqrt(S), tall = (uRise.x + uRise.y * 0.6) * 1.1, r = tall * P1 - uRise.y * 0.6, sl = tall * D / P1;
  P1 = min(1.0, P1);
  if (uTap.z > 0.1) { float t = (q - uTap.x) * uTap.y, b = uTap.z * exp(-t * t); r += b; sl -= 2.0 * t * uTap.y * b; }
  r = mix(r, 10.0 + 2.5 * sin(q * uRun.w - uRun.z), up);
  sl *= 1.0 - up;
  float nn = 1.0 / sqrt(1.0 + sl * sl), d = (v - r) * nn, vy = v / mix(uTurn.z * (0.52 + 0.48 * P1), 60.0, up);
  if (vy >= 1.0) return half4(0.0);
  // 색: 일곱 얼룩을 빛의 세기에서 섞은 한 줄. 깊이만큼 비껴 읽어 색결이 마루를 따라 휜다
  float cd = (cq + uLook2.y * (1.0 - up) * clamp(d, -40.0, 40.0) / nn) * uTurn.w, sum = 0.0;
  float3 c = float3(0.0);
  for (int i = 0; i < 7; i++) {
    float a = cd - uLobe[i].w;
    a = (a - uTap.w * floor(a / uTap.w + 0.5)) * uWide[i];
    float o = max(0.0, 1.0 - a * a);
    o *= o;
    c += uLobe[i].rgb * o;
    sum += o;
  }
  // 짙기: 높고 옅은 안개 + 마루 아래를 채운 몸(바닥으로 갈수록 짙음) + 부드러운 마루
  float so = mix(uRise.z, 9.0, up), ms = 1.0 - vy * vy, en = uRise.w, cr = uLook.w * exp(-d * d / 162.0) * en;
  float body = uLook.y * (1.0 - 0.3 * up * (1.0 - uLook2.z)) * (1.0 - smoothstep(-so, so * 1.15, d)) * (uLook.z + (1.0 - uLook.z) * exp(-v / mix(24.0, 16.0, uLook2.z))) * en;
  float A = 1.0 - (1.0 - uLook.x * ms * ms * en) * (1.0 - body) * (1.0 - cr);
  if (A < 0.002) return half4(0.0);
  c = mix(sqrt(c / max(sum, 0.0001)), float3(1.0), uLook2.x * cr / A);
  A *= win;
  // 일곱 색: 잿빛이 된 자리의 색기를 살리고, 마루의 폭을 따라 갈리는 가는 띠를 얹는다
  if (uCrest.x > 0.0) {
    float grey = (c.r + c.g + c.b) / 3.0, chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    c = clamp(grey + (c - grey) * (1.0 + uLook2.w * (1.0 - smoothstep(0.06, 0.5, chroma))), 0.0, 1.0);
    // 둘레에서는 봉우리의 높낮이를 따르지 않는다. 위에서 만나는 두 끝의 띠가 달라 금이 가지 않게
    float cw = uCrest.y * (1.0 - 0.25 * up), cs = uCrest.x * en * smoothstep(0.25, 0.8, mix(P1, 0.55, up)) * (1.0 - 0.55 * up) * win;
    for (int i = 0; i < 3; i++) {
      float side = i == 1 ? 1.0 : 1.25, e = (d - (1.0 - float(i)) * uCrest.z) / (cw * side), p = cs * (i == 1 ? 1.0 : 0.7) * exp(-e * e), o = p + A * (1.0 - p);
      if (o > 0.0001) c = (mix(uBand[i].rgb, c, uCrest.w) * p + c * A * (1.0 - p)) / o;
      A = o;
    }
  }
  A = min(A, 1.0) * uMove.w * veil(x, y0);
  float grain = fract(52.9829189 * fract(dot(floor(at), float2(0.06711056, 0.00583715)))) - 0.5;
  return half4(half3(c * A + grain / 255.0), half(A));
}
"""
