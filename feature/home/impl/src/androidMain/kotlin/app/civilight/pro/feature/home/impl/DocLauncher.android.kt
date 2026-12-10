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
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.importCvlt
import app.civilight.pro.core.data.exportCvlt
import app.civilight.pro.core.model.ProjectMeta

/*
 * 안드로이드: 시스템 파일 고르기(SAF: ACTION_OPEN_DOCUMENT · ACTION_CREATE_DOCUMENT).
 * rememberLauncherForActivityResult를 쓴다. 고르는 사이 화면이 다시 만들어져도 결과는 같은 자리로 온다.
 */

/** 결과는 [onResult]로 한 번 온다. 취소하면 부르지 않는다. [tag]는 부르는 자리 이름(구분용). */
@Composable
internal actual fun rememberDocLauncher(tag: String, onResult: (doc: DocRef, extra: String?) -> Unit): DocLauncher {
    val context = LocalContext.current
    val current by rememberUpdatedState(onResult)
    var extra by rememberSaveable { mutableStateOf<String?>(null) }
    var createMime by rememberSaveable { mutableStateOf("application/vnd.civilight.project+zip") }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { current(DocRef(context, it), null) } }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(createMime)) { uri ->
        uri?.let { current(DocRef(context, it), extra) }
    }
    return remember(open, create) {
        DocLauncher(
            openDoc = { open.launch(it) },
            createDoc = { mime, name, e -> extra = e; createMime = mime; create.launch(name) },
        )
    }
}

/** 안드로이드 문서 = 시스템 파일 창이 준 주소(Uri) + 그것을 읽을 Context. */
internal actual class DocRef(val context: Context, val uri: Uri)

internal actual suspend fun ProjectRepository.importDoc(doc: DocRef): ProjectMeta = importCvlt(doc.context, doc.uri)

internal actual suspend fun ProjectRepository.exportDoc(projectId: String, doc: DocRef) { exportCvlt(doc.context, projectId, doc.uri) }
