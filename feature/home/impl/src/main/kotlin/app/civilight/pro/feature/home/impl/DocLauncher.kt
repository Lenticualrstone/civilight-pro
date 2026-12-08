package app.civilight.pro.feature.home.impl

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/*
 * 시스템 파일 고르기(SAF: ACTION_OPEN_DOCUMENT · ACTION_CREATE_DOCUMENT).
 * rememberLauncherForActivityResult를 쓴다. 고르는 사이 화면이 다시 만들어져도 결과는 같은 자리로 온다.
 */

/** 화면이 쓰는 손잡이. */
internal class DocLauncher(
    private val openDoc: (Array<String>) -> Unit,
    private val createDoc: (mime: String, name: String, extra: String?) -> Unit,
) {
    /** 파일 열기. */
    fun open(mime: String = "*/*"): Boolean = runCatching { openDoc(arrayOf(mime)) }.isSuccess

    /** 새 파일 만들기(내보내기). [name] = 추천 파일 이름, [extra] = 결과와 함께 돌려받을 값. */
    fun create(mime: String, name: String, extra: String? = null): Boolean = runCatching { createDoc(mime, name, extra) }.isSuccess
}

/** 결과는 [onResult]로 한 번 온다. 취소하면 부르지 않는다. [tag]는 부르는 자리 이름(구분용). */
@Composable
internal fun rememberDocLauncher(@Suppress("UNUSED_PARAMETER") tag: String, onResult: (uri: Uri, extra: String?) -> Unit): DocLauncher {
    val current by rememberUpdatedState(onResult)
    var extra by rememberSaveable { mutableStateOf<String?>(null) }
    var createMime by rememberSaveable { mutableStateOf("application/vnd.civilight.project+zip") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { current(it, null) } }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(createMime)) { uri ->
        uri?.let { current(it, extra) }
    }
    return remember(open, create) {
        DocLauncher(
            openDoc = { open.launch(it) },
            createDoc = { mime, name, e -> extra = e; createMime = mime; create.launch(name) },
        )
    }
}
