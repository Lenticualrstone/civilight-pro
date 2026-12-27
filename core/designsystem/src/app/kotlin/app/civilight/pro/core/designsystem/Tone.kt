package app.civilight.pro.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** 사람(과 프로젝트)을 가르는 색 한 벌: [container] = 얼굴 · 말풍선의 면, [name] = 이름 글자. 글자 대비 4.5:1 이상. */
@Immutable
data class CvTone(val container: Color, val name: Color)

/** 두 색의 대비(WCAG). */
fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return if (x > y) x / y else y / x
}

/** 불투명한 두 색을 섞는다. [t]가 1이면 [b]. */
internal fun mix(a: Color, b: Color, t: Float): Color =
    Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)

/** [color]가 [bg] 위에서 [min] 이상으로 보일 때까지 [toward] 쪽으로 조금씩 옮긴다. */
internal fun ensureContrast(color: Color, bg: Color, toward: Color, min: Float): Color {
    var c = color
    var t = 0f
    while (contrast(c, bg) < min && t < 1f) {
        t += 0.04f
        c = mix(color, toward, t.coerceAtMost(1f))
    }
    return c
}

// ── OKLab(B. Ottosson, 공개 도메인) ──
private fun lin(v: Float): Float = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
private fun gam(v: Float): Float = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - 0.055f

private fun lch(c: Color): FloatArray {
    val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    val a = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
    val bb = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
    return floatArrayOf(0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s, sqrt(a * a + bb * bb), atan2(bb, a))
}

private fun fromLch(l: Float, c: Float, h: Float): Color {
    var chroma = c
    repeat(24) {
        val a = chroma * cos(h); val b = chroma * sin(h)
        val x = (l + 0.3963377774f * a + 0.2158037573f * b).let { it * it * it }
        val y = (l - 0.1055613458f * a - 0.0638541728f * b).let { it * it * it }
        val z = (l - 0.0894841775f * a - 1.2914855480f * b).let { it * it * it }
        val r = 4.0767416621f * x - 3.3077115913f * y + 0.2309699292f * z
        val g = -1.2684380046f * x + 2.6097574011f * y - 0.3413193965f * z
        val bb = -0.0041960863f * x - 0.7034186147f * y + 1.7076147010f * z
        // 화면에 낼 수 없는 색이면 짙기만 낮춘다.
        if (r in -0.0005f..1.0005f && g in -0.0005f..1.0005f && bb in -0.0005f..1.0005f)
            return Color(gam(r.coerceIn(0f, 1f)), gam(g.coerceIn(0f, 1f)), gam(bb.coerceIn(0f, 1f)))
        chroma *= 0.9f
    }
    return fromLch(l, 0f, h)
}

/** 사용자가 고른 대표색(ARGB)에서 얼굴 · 말풍선 · 이름 색을 만든다. 색조만 살리고 밝기는 화면에 맞춘다. */
fun toneOf(argb: Long, dark: Boolean): CvTone {
    val (_, c, h) = lch(Color(argb.toInt()).copy(alpha = 1f)).let { Triple(it[0], it[1], it[2]) }
    return if (dark) CvTone(fromLch(0.36f, min(c, 0.065f), h), fromLch(0.84f, min(c, 0.09f), h))
    else CvTone(fromLch(0.925f, min(c, 0.035f), h), fromLch(0.43f, min(c, 0.13f), h))
}
