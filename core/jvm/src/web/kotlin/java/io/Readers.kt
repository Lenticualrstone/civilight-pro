package java.io

import app.civilight.pro.core.jvm.Charset
import app.civilight.pro.core.jvm.Charsets

/** 글 읽기. 실제와 달리 처음 읽을 때 끝까지 한꺼번에 읽어 둔다(파일이 모두 메모리에 있어 나눠 읽을 까닭이 없다). */
abstract class Reader : Closeable {
    abstract fun read(): Int
    abstract fun read(cbuf: CharArray, off: Int, len: Int): Int
}

open class InputStreamReader(private val input: InputStream, private val charset: Charset = Charsets.UTF_8) : Reader() {
    private var text: String? = null
    private var pos = 0

    private fun all(): String = text ?: charset.decode(input.readAllBytes()).also { text = it }

    override fun read(): Int = all().let { if (pos < it.length) it[pos++].code else -1 }
    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        val t = all()
        if (len == 0) return 0
        if (pos >= t.length) return -1
        val n = minOf(len, t.length - pos)
        for (i in 0 until n) cbuf[off + i] = t[pos + i]
        pos += n
        return n
    }
    override fun close() = input.close()
}

open class StringReader(private val text: String) : Reader() {
    private var pos = 0
    override fun read(): Int = if (pos < text.length) text[pos++].code else -1
    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (pos >= text.length) return -1
        val n = minOf(len, text.length - pos)
        for (i in 0 until n) cbuf[off + i] = text[pos + i]
        pos += n
        return n
    }
    override fun close() {}
}

open class BufferedReader(private val input: Reader, @Suppress("UNUSED_PARAMETER") size: Int = 8192) : Reader() {
    private var ahead = -2

    override fun read(): Int = if (ahead != -2) ahead.also { ahead = -2 } else input.read()
    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        if (len == 0 || ahead == -2) return input.read(cbuf, off, len)
        val c = read()
        if (c < 0) return -1
        cbuf[off] = c.toChar()
        return 1 + maxOf(if (len > 1) input.read(cbuf, off + 1, len - 1) else 0, 0)
    }

    /** `\n` · `\r` · `\r\n`까지 한 줄. 끝이면 null. */
    fun readLine(): String? {
        var c = read()
        if (c < 0) return null
        val sb = StringBuilder()
        while (c >= 0 && c != '\n'.code) {
            if (c == '\r'.code) { val n = read(); if (n != '\n'.code) ahead = n; break }
            sb.append(c.toChar())
            c = read()
        }
        return sb.toString()
    }
    override fun close() = input.close()
}
