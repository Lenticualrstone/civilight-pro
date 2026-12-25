package app.civilight.pro.core.effects.light

import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.pow

/*
 * 테두리 빛의 색띠(시안 tint.js). sRGB로 곧게 섞으면 사이가 탁해지고 마디가 보이므로, OKLab에서 매끈한 고리(Catmull-Rom)로 잇는다.
 */

/** 보라 · 분홍 · 하늘. 밝은 화면, 어두운 화면. */
private val BookRing = arrayOf(
    intArrayOf(0x7A62E6, 0xC858AC, 0x3496BE),
    intArrayOf(0x6548D7, 0xCE4897, 0x2190C5),
)
private val SpectrumRing = arrayOf(
    intArrayOf(0x9658D4, 0xCE4E70, 0x3E94C6),
    intArrayOf(0x8634D4, 0xD6265C, 0x1680CC),
)

/** 한 바퀴 이어지는 색 [n]개. [sky]면 하늘에서, 아니면 보라에서 시작. */
internal fun ringTint(palette: LightPalette, dark: Boolean, sky: Boolean, n: Int): List<Color> {
    val c = (if (palette == LightPalette.Book) BookRing else SpectrumRing)[if (dark) 1 else 0]
    return tintLoop(if (sky) intArrayOf(c[2], c[0], c[1]) else c, n)
}

internal fun tintLoop(colors: IntArray, n: Int): List<Color> {
    val p = colors.map(::lab)
    val k = p.size
    return List(n) { j ->
        val z = j.toFloat() / n * k
        val i = z.toInt()
        val f = z - i
        fun at(d: Int) = p[(i + d + k) % k]
        val a = at(-1); val b = at(0); val c = at(1); val d = at(2)
        color(FloatArray(3) { q -> .5f * (2 * b[q] + (c[q] - a[q]) * f + (2 * a[q] - 5 * b[q] + 4 * c[q] - d[q]) * f * f + (3 * b[q] - a[q] - 3 * c[q] + d[q]) * f * f * f) })
    }
}

private fun lin(v: Float) = if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
private fun srgb(v: Float): Float { val c = v.coerceIn(0f, 1f); return if (c <= .0031308f) 12.92f * c else 1.055f * c.pow(1 / 2.4f) - .055f }

private fun lab(rgb: Int): FloatArray {
    val r = lin(((rgb shr 16) and 255) / 255f)
    val g = lin(((rgb shr 8) and 255) / 255f)
    val b = lin((rgb and 255) / 255f)
    val l = cbrt(.4122214708f * r + .5363325363f * g + .0514459929f * b)
    val m = cbrt(.2119034982f * r + .6806995451f * g + .1073969566f * b)
    val s = cbrt(.0883024619f * r + .2817188376f * g + .6299787005f * b)
    return floatArrayOf(.2104542553f * l + .7936177850f * m - .0040720468f * s, 1.9779984951f * l - 2.4285922050f * m + .4505937099f * s, .0259040371f * l + .7827717662f * m - .8086757660f * s)
}

private fun color(c: FloatArray): Color {
    fun cube(v: Float) = v * v * v
    val l = cube(c[0] + .3963377774f * c[1] + .2158037573f * c[2])
    val m = cube(c[0] - .1055613458f * c[1] - .0638541728f * c[2])
    val s = cube(c[0] - .0894841775f * c[1] - 1.2914855480f * c[2])
    return Color(srgb(4.0767416621f * l - 3.3077115913f * m + .2309699292f * s), srgb(-1.2684380046f * l + 2.6097574011f * m - .3413193965f * s), srgb(-.0041960863f * l - .7034186147f * m + 1.7076147010f * s))
}
