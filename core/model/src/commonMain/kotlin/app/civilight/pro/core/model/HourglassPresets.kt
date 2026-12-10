package app.civilight.pro.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** 모래시계 네 칸의 실제 색(화면 색, ARGB). */
data class HourglassSet(val metal: Long, val glass: Long, val liquid: Long, val light: Long) {
    val all: List<Long> get() = listOf(metal, glass, liquid, light)
}

/**
 * 모래시계 색 프리셋 넷(탐정 시안 8판 · `design/detective-motion/gen/home.py` `preset_swatch`를 그대로 옮김).
 * 모두 표지 사진에서 만든다. 사진이 없으면 표지 색 하나로 ① · ③ · ④를 만들고 ②는 없다(null).
 *
 * - ① 한 빛(처음 값): 원천 색 하나, 깊이만 다르게 — 시계 = 채도 80% · 물들임 50% · 어둡게, 유리 = 채도 55% · 35%만, 액체 · 광원 = 원천 색 그대로.
 * - ② 여러 빛: 짙은 선명 → 시계, 은은함 → 유리, 선명 → 액체, 밝은 선명 → 광원. 원천 색과 색상 차이가 90°를 넘으면 넘은 만큼의 40%를 원천 색 쪽으로 당김.
 * - ③ 짙은 유리: 유리 물들임 85% · 색조 28° 비킴 · 채도 90%.
 * - ④ 짙은 시계: 시계 물들임 73% · 더 어둡게, 액체 채도 45%.
 *
 * 결과는 견본 · 칩에 보이는 **화면 색**이다(home.py의 견본 근사와 같은 값). 셰이더 쪽 물들임 값(liquid.py `chOf`)으로 바꾸는 일은 효과 모듈이 한다.
 * 색 계산은 0–1 실수 RGB, 반올림은 home.py(파이썬 round = 짝수 쪽)와 같게 [kotlin.math.round](짝수 쪽 반올림).
 */
object HourglassPresets {
    const val COUNT = 4
    const val ONE_LIGHT = 0
    const val MANY_LIGHTS = 1
    const val DEEP_GLASS = 2
    const val DEEP_METAL = 3

    /** 모래시계 색은 늘 먹 무대 위라 색 고르기의 밝기 아래 한도(35%). */
    const val MIN_VALUE = 0.35f

    private const val PULL_DEG = 90.0
    private const val PULL_K = 0.4

    /** 원천 색: 사진의 원천 색 → 선명 → 은은함 → [coverColor](사진이 없을 때 표지 색). */
    fun seed(photo: PhotoColors?, coverColor: Long): Long =
        photo?.source ?: photo?.vibrant ?: photo?.muted ?: ColorValues.opaque(coverColor)

    /** ② 여러 빛을 만들 수 있는지(사진에서 뽑은 갈래가 하나라도 있음). */
    fun hasManyLights(photo: PhotoColors?): Boolean =
        photo != null && (photo.darkVibrant != null || photo.muted != null || photo.vibrant != null || photo.lightVibrant != null)

    /** 프리셋 넷. ②는 [hasManyLights]가 아니면 null(견본을 흐리게 「사진이 있어야 해요」). */
    fun presets(photo: PhotoColors?, coverColor: Long): List<HourglassSet?> = (0 until COUNT).map { preset(it, photo, coverColor) }

    /** 프리셋 하나. 번호가 범위 밖이면 null. */
    fun preset(index: Int, photo: PhotoColors?, coverColor: Long): HourglassSet? {
        if (index !in 0 until COUNT) return null
        if (index == MANY_LIGHTS && !hasManyLights(photo)) return null
        val c = rgbOf(seed(photo, coverColor))
        val many = index == MANY_LIGHTS
        val deepGlass = index == DEEP_GLASS
        val deepMetal = index == DEEP_METAL
        // ②의 갈래: 없는 갈래는 원천 색. 원천 색과 너무 멀면 당긴다.
        fun part(v: Long?): D3 = if (v == null) c else pull(rgbOf(v), c)
        val dv = part(photo?.darkVibrant)
        val mu = part(photo?.muted)
        val vi = part(photo?.vibrant)
        val lv = part(photo?.lightVibrant)

        val km = if (deepMetal) 0.73 else 0.5
        val kg = if (deepGlass) 0.85 else 0.35
        val srcM = norm(desat(if (many) dv else c, 0.8))
        val dark = 1 - (if (deepMetal) 0.34 else 0.24) * km
        val mt = srcM.map { (1 + (it - 1) * km) * dark }
        val srcG = norm(desat(if (many) mu else if (deepGlass) rot(c, 28.0) else c, if (deepGlass) 0.9 else 0.55))
        val gt = srcG.map { 1 + (it - 1) * kg }
        val lq = if (deepMetal) norm(desat(c, 0.45)) else norm(if (many) vi else c)
        val lt = norm(if (many) lv else c)
        return HourglassSet(
            metal = show(mt, 0.5),
            glass = show(gt, 0.82),
            liquid = show(lq.map { 1 + (it - 1) * 1.3 }, 0.62),
            light = show(lt.map { 1 + (it - 1) * 1.5 }, 0.7),
        )
    }

    /**
     * 실제 네 색: 고른 프리셋(못 쓰는 번호 · 만들 수 없는 ②면 ①) 위에 직접 고른 칸을 덮는다.
     * [colors]가 null이면 처음 값(① · 모두 자동).
     */
    fun resolve(colors: HourglassColors?, coverColor: Long): HourglassSet {
        val photo = colors?.photo
        val base = preset(colors?.preset ?: ONE_LIGHT, photo, coverColor) ?: preset(ONE_LIGHT, photo, coverColor)!!
        return HourglassSet(
            metal = colors?.metal ?: base.metal,
            glass = colors?.glass ?: base.glass,
            liquid = colors?.liquid ?: base.liquid,
            light = colors?.light ?: base.light,
        )
    }

    // ───────── home.py와 같은 계산(0–1 실수 RGB) ─────────
    private class D3(val r: Double, val g: Double, val b: Double) {
        fun map(f: (Double) -> Double) = D3(f(r), f(g), f(b))
    }

    private fun rgbOf(argb: Long) = D3(ColorValues.red(argb) / 255.0, ColorValues.green(argb) / 255.0, ColorValues.blue(argb) / 255.0)
    private fun lum(c: D3) = 0.299 * c.r + 0.587 * c.g + 0.114 * c.b
    private fun desat(c: D3, k: Double): D3 { val l = lum(c); return c.map { l + (it - l) * k } }
    private fun norm(c: D3): D3 { val l = maxOf(lum(c), 0.05); return c.map { it / l } }

    /** 회색 축을 둘레로 [deg]만큼 돌림(밝기 평균 유지). */
    private fun rot(c: D3, deg: Double): D3 {
        val a = deg * PI / 180.0
        val co = cos(a); val si = sin(a); val k = 1 / sqrt(3.0)
        val m = (c.r + c.g + c.b) / 3
        val dr = c.r - m; val dg = c.g - m; val db = c.b - m
        val cr = k * (db - dg); val cg = k * (dr - db); val cb = k * (dg - dr)
        return D3(m + dr * co + cr * si, m + dg * co + cg * si, m + db * co + cb * si)
    }

    /** (색상 도, 크로마). */
    private fun hue(c: D3): Pair<Double, Double> {
        val x = 2 * c.r - c.g - c.b
        val y = sqrt(3.0) * (c.g - c.b)
        return atan2(y, x) * 180.0 / PI to hypot(x, y) / 2
    }

    /** 파이썬 `(a - b + 180) % 360 - 180`(나머지는 늘 양수). */
    private fun hd(a: Double, b: Double): Double = ((a - b + 180) % 360 + 360) % 360 - 180

    private fun pull(p: D3, c: D3): D3 {
        val (hp, cp) = hue(p)
        val hc = hue(c).first
        val d = abs(hd(hp, hc))
        if (cp < 0.06 || d <= PULL_DEG) return p
        val amt = (d - PULL_DEG) * PULL_K
        val a = rot(p, amt)
        val b = rot(p, -amt)
        return if (abs(hd(hue(a).first, hc)) < abs(hd(hue(b).first, hc))) a else b
    }

    private fun show(t: D3, k: Double): Long {
        fun ch(x: Double): Int = round(minOf(1.0, x * k).coerceIn(0.0, 1.0) * 255).toInt()
        return ColorValues.rgb(ch(t.r), ch(t.g), ch(t.b))
    }
}
