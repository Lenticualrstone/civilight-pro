package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.WebFiles

/** 웹 문서: 열기면 고른 파일 바이트, 만들기(내보내기)면 내려받을 이름 · 형식. */
internal actual class DocRef(val name: String, val bytes: ByteArray?, val mime: String)

@Composable
internal actual fun rememberDocLauncher(tag: String, onResult: (doc: DocRef, extra: String?) -> Unit): DocLauncher {
    val current by rememberUpdatedState(onResult)
    return remember {
        DocLauncher(
            openDoc = {
                WebFiles.pick(".${ProjectRepository.FILE_EXTENSION},.zip") { name, bytes ->
                    if (name != null) current(DocRef(name, bytes, ""), null)
                }
            },
            createDoc = { mime, name, extra -> current(DocRef(name, null, mime), extra) },
        )
    }
}

internal actual suspend fun ProjectRepository.importDoc(doc: DocRef): ProjectMeta =
    importCvltBytes(doc.bytes ?: throw IllegalStateException("파일을 읽을 수 없어요"))

internal actual suspend fun ProjectRepository.exportDoc(projectId: String, doc: DocRef) {
    WebFiles.download(doc.name, exportCvltBytes(projectId), doc.mime)
}
