package app.civilight.pro.core.data

import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream

/**
 * 가져오는 파일을 읽는 흐름: 읽은 만큼(0–1)을 1%마다 알리고, 그만두면([job]이 끝나면) 다음 읽기에서 바로 멈춘다.
 * 파일의 크기를 알 수 없으면(다른 앱이 흘려보내는 파일) 알리지 않는다 — 모르는 것을 꾸며 말하지 않는다.
 */
internal class ReadingFile(input: InputStream, private val job: Job?, private val onRead: (Float) -> Unit, private val size: Long = sizeOf(input)) : FilterInputStream(input) {
    private var seen = 0L
    private var told = -1

    private fun on(n: Int) {
        seen += n
        if (size <= 0) return
        val at = (seen * 100 / size).coerceAtMost(100).toInt()
        if (at != told) { told = at; onRead(at / 100f) }
    }

    override fun read(): Int = super.read().also { if (it >= 0) on(1) }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        job?.ensureActive()
        return super.read(b, off, len).also { if (it > 0) on(it) }
    }

    private companion object {
        fun sizeOf(s: InputStream): Long = runCatching { (s as? FileInputStream)?.channel?.size() }.getOrNull() ?: 0
    }
}
