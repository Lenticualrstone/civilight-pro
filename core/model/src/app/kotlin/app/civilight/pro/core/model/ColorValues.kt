package app.civilight.pro.core.model; import java.lang.*; import app.civilight.pro.core.jvm.*

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * 색 값 다루기(순수 Kotlin — 화면 · 파일 · 테스트 공용). 색은 늘 ARGB Long(0xFFRRGGBB), 투명도는 쓰지 않는다(늘 FF).
 * 파일에는 `"#RRGGBB"`(대문자 여섯 자리)로 적는다([HexColorSerializer]).
 */
object ColorValues {

    /** 불투명으로 맞춘 ARGB. */
    fun opaque(argb: Long): Long = (argb and 0xFFFFFFL) or 0xFF000000L

    fun rgb(r: Int, g: Int, b: Int): Long =
        0xFF000000L or (r.coerceIn(0, 255).toLong() shl 16) or (g.coerceIn(0, 255).toLong() shl 8) or b.coerceIn(0, 255).toLong()

    fun red(argb: Long): Int = ((argb shr 16) and 0xFF).toInt()
    fun green(argb: Long): Int = ((argb shr 8) and 0xFF).toInt()
    fun blue(argb: Long): Int = (argb and 0xFF).toInt()

    /** `#RRGGBB`(대문자). */
    fun toHex(argb: Long): String = "#%06X".format(argb and 0xFFFFFFL)

    /**
     * 사람이 적은 색 글자 → ARGB. 못 읽으면 null(화면은 앞 색을 유지한다).
     * 받는 것: `#1F2A44` · `1f2a44` · `#abc`(세 자리) · `rgb(31, 42, 68)`. 앞뒤 공백 무시, 대소문자 무시. 투명도 자리는 받지 않는다.
     */
    fun parse(text: String): Long? {
        val t = text.trim()
        RgbRe.matchEntire(t.lowercase())?.let { m ->
            val (r, g, b) = m.destructured
            val v = listOf(r, g, b).map { it.toIntOrNull() ?: return null }
            if (v.any { it !in 0..255 }) return null
            return rgb(v[0], v[1], v[2])
        }
        val h = t.removePrefix("#")
        if (!h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return when (h.length) {
            6 -> 0xFF000000L or h.toLong(16)
            3 -> 0xFF000000L or h.map { "$it$it" }.joinToString("").toLong(16)
            else -> null
        }
    }

    private val RgbRe = Regex("""rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)""")

    // ── HSV(색 고르기 막대 · 판) ──
    /** 색상 0–360 · 채도 0–1 · 밝기 0–1. */
    data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
        fun toArgb(): Long = fromHsv(hue, saturation, value)
        fun withMinValue(min: Float): Hsv = if (value >= min) this else copy(value = min)
    }

    fun toHsv(argb: Long): Hsv {
        val r = red(argb) / 255f
        val g = green(argb) / 255f
        val b = blue(argb) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        val h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val s = if (max == 0f) 0f else d / max
        return Hsv(h, s, max)
    }

    fun fromHsv(hue: Float, saturation: Float, value: Float): Long {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val v = value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r, g, b) = when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = kotlin.math.round((f + m) * 255f).toInt()
        return rgb(ch(r), ch(g), ch(b))
    }

    /** 밝기(HSV 값)가 [min]보다 낮으면 [min]으로 올린 색. 색상 · 채도는 그대로. */
    fun clampValue(argb: Long, min: Float): Long {
        if (min <= 0f) return opaque(argb)
        val hsv = toHsv(argb)
        return if (hsv.value >= min) opaque(argb) else hsv.copy(value = min).toArgb()
    }

    /** 상대 휘도(WCAG). 칩 테 · 체크 색을 정할 때. */
    fun luminance(argb: Long): Double {
        fun lin(c: Int): Double { val s = c / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(red(argb)) + 0.7152 * lin(green(argb)) + 0.0722 * lin(blue(argb))
    }

    /** 대비(WCAG, 1–21). */
    fun contrast(a: Long, b: Long): Double {
        val la = luminance(a) + 0.05
        val lb = luminance(b) + 0.05
        return if (la > lb) la / lb else lb / la
    }

    /**
     * 스포이트: 그림 화소([pixels], 줄 우선 ARGB Int, 너비 [width] · 높이 [height])에서 ([x], [y]) 둘레 [size]×[size](처음 5×5)의 평균 색.
     * 그림 좌표(화면 좌표가 아님). 가장자리는 안쪽 화소를 되풀이해 쓴다(clamp). 투명도는 버린다.
     */
    fun averageAround(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, size: Int = 5): Long {
        require(width > 0 && height > 0 && pixels.size >= width * height) { "잘못된 그림 크기" }
        val half = size / 2
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (dy in -half..half) for (dx in -half..half) {
            val px = (x + dx).coerceIn(0, width - 1)
            val py = (y + dy).coerceIn(0, height - 1)
            val c = pixels[py * width + px]
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
        }
        return rgb(((r + n / 2) / n).toInt(), ((g + n / 2) / n).toInt(), ((b + n / 2) / n).toInt())
    }
}

/**
 * 파일 속 색 칸: `"#RRGGBB"` ↔ ARGB Long. 못 읽는 글자는 「색 없음」(null)으로 읽는다 — 문서 전체를 잃지 않게.
 * 쓰는 곳: `@Serializable(with = HexColorSerializer::class) val color: Long? = null`.
 */
object HexColorSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("app.civilight.HexColor", PrimitiveKind.STRING).nullable

    override fun serialize(encoder: Encoder, value: Long?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(ColorValues.toHex(value))
    }

    override fun deserialize(decoder: Decoder): Long? {
        // JSON이면 값 하나를 통째로 읽어 본다 — 숫자 · 객체 · null 같은 다른 모양도 예외 없이 「색 없음」.
        val raw: String? = if (decoder is JsonDecoder) {
            (decoder.decodeJsonElement() as? JsonPrimitive)?.takeIf { it.isString }?.content
        } else {
            if (!decoder.decodeNotNullMark()) decoder.decodeNull() else decoder.decodeString()
        }
        return raw?.trim()?.takeIf { it.startsWith("#") && it.length == 7 }?.let(ColorValues::parse)
    }
}
