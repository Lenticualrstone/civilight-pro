package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.model.ProjectMeta

/*
 * 파일 열기(.cvlt 가져오기) · 새 파일 만들기(내보내기).
 * 안드로이드: 시스템 파일 창(SAF). 웹: 파일 고르기 · 내려받기(파일은 브라우저 밖으로 나가지 않음).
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

/** 고른 문서(안드로이드: 파일 창이 준 주소, 웹: 고른 파일 바이트 · 내려받을 이름). */
internal expect class DocRef

/** 결과는 [onResult]로 한 번 온다. 취소하면 부르지 않는다. [tag]는 부르는 자리 이름(구분용). */
@Composable
internal expect fun rememberDocLauncher(tag: String, onResult: (doc: DocRef, extra: String?) -> Unit): DocLauncher

/** 고른 .cvlt 문서를 새 프로젝트로 가져온다. */
internal expect suspend fun ProjectRepository.importDoc(doc: DocRef): ProjectMeta

/** 프로젝트를 고른 문서로 내보낸다. */
internal expect suspend fun ProjectRepository.exportDoc(projectId: String, doc: DocRef)
