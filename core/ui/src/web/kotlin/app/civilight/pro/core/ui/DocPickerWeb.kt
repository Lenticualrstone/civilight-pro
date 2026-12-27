package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.data.DocUri

/** 고른 문서. 웹은 고른 파일의 바이트, 내보낼 때는 내려받을 이름. */
class DocRef(val uri: DocUri)

@Stable
class DocPicker internal constructor(private val openDoc: (String) -> Unit, private val createDoc: (String, String, String?) -> Unit) {
    /** 파일 열기. 브라우저의 파일 고르기 창. */
    fun open(mime: String = "*/*"): Boolean = runCatching { openDoc(mime) }.isSuccess

    /** 내보낼 자리 고르기. 웹은 묻지 않고 내려받기 폴더로 간다. */
    fun create(mime: String, name: String, extra: String? = null): Boolean = runCatching { createDoc(mime, name, extra) }.isSuccess

    companion object {
        const val CVLT = "application/vnd.civilight.project+zip"
        const val ZIP = "application/zip"
        const val JSON = "application/json"
    }
}

/** 결과는 [onResult]로 한 번 온다. 고르지 않으면 부르지 않는다. */
@Composable
fun rememberDocPicker(onResult: (doc: DocRef, extra: String?) -> Unit): DocPicker {
    val now by rememberUpdatedState(onResult)
    return remember {
        DocPicker(
            openDoc = { mime ->
                val accept = when (mime) {
                    DocPicker.JSON -> ".json,application/json"
                    DocPicker.CVLT, DocPicker.ZIP -> ".cvlt,.zip"
                    else -> ""
                }
                WebFiles.pick(accept) { name, bytes -> if (name != null) now(DocRef(DocUri(name, bytes)), null) }
            },
            createDoc = { mime, name, extra -> now(DocRef(DocUri(name, save = { WebFiles.download(name, it, mime) })), extra) },
        )
    }
}
