@file:Suppress("unused")

package app.civilight.pro.core.jvm

import kotlin.math.abs

/** 앱이 쓰는 글자표 셋. 못 읽는 바이트는 실제처럼 대체 글자(U+FFFD)로. */
class Charset internal constructor(private val name: String, internal val decode: (ByteArray) -> String, internal val encode: (String) -> ByteArray) {
    fun name(): String = name
    override fun toString(): String = name
}

object Charsets {
    val UTF_8: Charset = Charset("UTF-8", { it.decodeToString() }, { it.encodeToByteArray() })
    val US_ASCII: Charset = Charset("US-ASCII", { b -> narrow(b) { if (it < 0x80) it.toChar() else '\uFFFD' } }, { s -> narrow(s, 0x7F) })
    val ISO_8859_1: Charset = Charset("ISO-8859-1", { b -> narrow(b) { it.toChar() } }, { s -> narrow(s, 0xFF) })

    private fun narrow(b: ByteArray, char: (Int) -> Char) = CharArray(b.size) { char(b[it].toInt() and 0xFF) }.concatToString()
    private fun narrow(s: String, max: Int) = ByteArray(s.length) { i -> (if (s[i].code <= max) s[i].code else '?'.code).toByte() }
}

fun String.toByteArray(charset: Charset = Charsets.UTF_8): ByteArray = charset.encode(this)
fun ByteArray.toString(charset: Charset): String = charset.decode(this)

@Suppress("FunctionName") fun String(bytes: ByteArray): String = bytes.decodeToString()
@Suppress("FunctionName") fun String(bytes: ByteArray, charset: Charset): String = charset.decode(bytes)
@Suppress("FunctionName") fun String(bytes: ByteArray, offset: Int, length: Int, charset: Charset): String = charset.decode(bytes.copyOfRange(offset, offset + length))

fun String.format(vararg args: Any?): String = formatText(this, args)
fun String.Companion.format(format: String, vararg args: Any?): String = formatText(format, args)

private val Spec = Regex("%(?:(\\d+)\\$)?([-+ 0,(#]*)(\\d+)?(?:\\.(\\d+))?([a-zA-Z%])")

/**
 * `java.util.Formatter` 가운데 앱이 쓰는 모양만: `%d %x %X %o %s %c %b %f` · `%n` · `%%`(그 밖은 던진다),
 * 자리 수 · `0` · `-` · `+` · 빈칸 · `,`, 소수 자리, 번째(`%1$s`). 지역 설정은 없다(늘 `.`과 `,`).
 */
private fun formatText(format: String, args: Array<out Any?>): String {
    var next = 0
    return Spec.replace(format) { m ->
        val (at, flags, width, precision, kind) = m.destructured
        if (kind == "n") return@replace "\n"
        if (kind == "%") return@replace pad("%", flags.replace("0", ""), width)
        val i = if (at.isEmpty()) next++ else at.toInt() - 1
        if (i !in args.indices) throw IllegalArgumentException("Format specifier '${m.value}'")
        val a = args[i]
        fun wrong(): Nothing = throw IllegalArgumentException("$kind != ${a?.let { it::class.simpleName }}")
        val text = when (kind) {
            "s", "S" -> a.toString().let { if (precision.isEmpty()) it else it.take(precision.toInt()) }
            "b", "B" -> (a as? Boolean ?: (a != null)).toString()
            "c", "C" -> when (a) { null -> "null"; is Char -> a.toString(); is Int -> codePoint(a); else -> wrong() }
            "d" -> if (a == null) "null" else signed(a.whole() ?: wrong(), flags)
            "x", "X", "o" -> if (a == null) "null" else bits(a, if (kind == "o") 8 else 16) ?: wrong()
            "f" -> if (a == null) "null" else decimal((a as? Double) ?: (a as? Float)?.toDouble() ?: wrong(), precision.toIntOrNull() ?: 6, flags)
            else -> throw IllegalArgumentException("모르는 모양: ${m.value}")
        }
        pad(if (kind in setOf("S", "B", "C", "X")) text.uppercase() else text, if (kind in setOf("d", "x", "X", "o", "f")) flags else flags.replace("0", ""), width)
    }
}

private fun Any.whole(): Long? = when (this) { is Long -> this; is Int -> toLong(); is Short -> toLong(); is Byte -> toLong(); else -> null }

/** 음수는 제 크기의 두 보수로(`%02x`에 바이트를 넣는 자리). */
private fun bits(a: Any, radix: Int): String? = when (a) {
    is Byte -> (a.toInt() and 0xFF).toString(radix)
    is Short -> (a.toInt() and 0xFFFF).toString(radix)
    is Int -> a.toUInt().toString(radix)
    is Long -> a.toULong().toString(radix)
    else -> null
}

private fun codePoint(c: Int): String =
    if (c < 0x10000) c.toChar().toString() else (c - 0x10000).let { charArrayOf((0xD800 + (it shr 10)).toChar(), (0xDC00 + (it and 0x3FF)).toChar()).concatToString() }

private fun sign(negative: Boolean, flags: String) = if (negative) "-" else if ('+' in flags) "+" else if (' ' in flags) " " else ""
private fun group(digits: String, flags: String) = if (',' in flags) digits.reversed().chunked(3).joinToString(",").reversed() else digits
private fun signed(v: Long, flags: String) = sign(v < 0, flags) + group(v.toString().removePrefix("-"), flags)

/** 소수. 실제와 같이 반올림은 반이면 위로(적힌 가장 짧은 십진수를 놓고). */
private fun decimal(v: Double, digits: Int, flags: String): String {
    if (v.isNaN()) return "NaN"
    val minus = v < 0 || (v == 0.0 && 1 / v < 0)
    if (v.isInfinite()) return sign(minus, flags) + "Infinity"
    val (whole, part) = plain(abs(v))
    var all = (whole + part.padEnd(digits, '0').take(digits)).toCharArray()
    if (part.length > digits && part[digits] >= '5') {
        var i = all.lastIndex
        while (i >= 0 && all[i] == '9') all[i--] = '0'
        if (i >= 0) all[i] = all[i] + 1 else all = charArrayOf('1') + all
    }
    val s = all.concatToString()
    return sign(minus, flags) + group(s.dropLast(digits), flags) + (if (digits > 0) "." + s.takeLast(digits) else "")
}

/** 지수 없는 십진수의 앞자리 · 뒷자리. */
private fun plain(v: Double): Pair<String, String> {
    val s = v.toString().lowercase()
    val base = s.substringBefore('e')
    val exp = s.substringAfter('e', "0").removePrefix("+").toInt()
    val whole = base.substringBefore('.')
    val part = base.substringAfter('.', "")
    val digits = whole + part
    val point = whole.length + exp
    return when {
        point <= 0 -> "0" to "0".repeat(-point) + digits
        point >= digits.length -> digits.padEnd(point, '0') to ""
        else -> digits.substring(0, point) to digits.substring(point)
    }.let { (a, b) -> a.trimStart('0').ifEmpty { "0" } to b }
}

private fun pad(text: String, flags: String, width: String): String {
    val w = width.toIntOrNull() ?: return text
    if (text.length >= w) return text
    if ('-' in flags) return text.padEnd(w)
    if ('0' !in flags) return text.padStart(w)
    val head = text.takeWhile { it == '-' || it == '+' || it == ' ' }
    return head + text.substring(head.length).padStart(w - head.length, '0')
}

// ── java.lang.StringBuilder ─────────────────────────────
fun StringBuilder.replace(start: Int, end: Int, str: String): StringBuilder = setRange(start, minOf(end, length), str)
fun StringBuilder.delete(start: Int, end: Int): StringBuilder = deleteRange(start, minOf(end, length))
fun StringBuilder.deleteCharAt(index: Int): StringBuilder = deleteAt(index)
fun StringBuilder.setCharAt(index: Int, ch: Char) = set(index, ch)
