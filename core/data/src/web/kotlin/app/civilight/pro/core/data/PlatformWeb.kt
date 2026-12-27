package app.civilight.pro.core.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 파일 · 그림 읽기를 맡는 줄. 웹에는 따로 줄이 없다. */
val IoDispatcher: CoroutineDispatcher = Dispatchers.Default

/**
 * 고른 문서(안드로이드의 `Uri` 자리). 연 파일이면 [bytes], 내보낼 파일이면 [save](다 쓴 바이트를 받아 내려받게 함).
 * 브라우저에는 「쓰다 만 파일」이 없어, 쓰는 쪽이 닫을 때 한 번에 내려받는다.
 */
class DocUri(val name: String, private val bytes: ByteArray? = null, private val save: ((ByteArray) -> Unit)? = null) {
    fun input(): InputStream? = bytes?.let { ByteArrayInputStream(it) }

    fun output(): OutputStream? = save?.let { done ->
        object : ByteArrayOutputStream() {
            private var closed = false
            override fun close() {
                if (closed) return
                closed = true
                done(toByteArray())
            }
        }
    }
}

/** 웹의 저장소: [files] = 메모리 디스크의 폴더, 테마 · 템플릿은 [Bundled]. */
fun webStorage(files: File): AppStorage = AppStorage(
    files = files,
    bundled = { dir -> Bundled.texts(dir, ".json") },
    input = { it.input() },
    output = { it.output() },
)
