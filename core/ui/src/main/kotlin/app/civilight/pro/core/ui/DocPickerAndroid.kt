package app.civilight.pro.core.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/*
 * 파일 고르기와 내보낼 자리 고르기(안드로이드: 시스템 파일 창). 웹 갈래에도 같은 이름이 있다(파일 고르기 · 내려받기).
 */

/** 고른 문서. 속은 플랫폼마다 다르다 — 화면은 받아서 저장소에 넘기기만 한다. */
class DocRef(val uri: Uri)

@androidx.compose.runtime.Stable
class DocPicker internal constructor(private val openDoc: (Array<String>) -> Unit, private val createDoc: (String, String, String?) -> Unit) {
    /** 파일 열기. 파일 앱이 없으면 false. */
    fun open(mime: String = "*/*"): Boolean = runCatching { openDoc(arrayOf(mime)) }.isSuccess
    /** 내보낼 자리 고르기. [name] = 추천 파일 이름, [extra] = 결과와 함께 돌려받을 값. */
    fun create(mime: String, name: String, extra: String? = null): Boolean = runCatching { createDoc(mime, name, extra) }.isSuccess

    companion object {
        const val CVLT = "application/vnd.civilight.project+zip"
        const val ZIP = "application/zip"
        const val JSON = "application/json"
    }
}

/** 결과는 [onResult]로 한 번 온다. 취소하면 부르지 않는다. 고르는 사이 화면이 다시 만들어져도 같은 자리로 온다. */
@Composable
fun rememberDocPicker(onResult: (doc: DocRef, extra: String?) -> Unit): DocPicker {
    val now by rememberUpdatedState(onResult)
    var extra by rememberSaveable { mutableStateOf<String?>(null) }
    var mime by rememberSaveable { mutableStateOf(DocPicker.CVLT) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { now(DocRef(it), null) } }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri -> uri?.let { now(DocRef(it), extra) } }
    return remember(open, create) { DocPicker(openDoc = { open.launch(it) }, createDoc = { m, name, e -> extra = e; mime = m; create.launch(name) }) }
}
