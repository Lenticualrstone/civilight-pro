package app.civilight.pro.feature.wiki.api

import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 위키: 찾기 · 분류 칩 · 카드 목록. [categoryId]가 있으면 그 칩을 고른 채로. */
@Serializable
data class WikiKey(override val projectId: String, val categoryId: String? = null) : ProjectKey {
    override val destination get() = Destination.Wiki
}

/** 위키 문서 세부(인포박스 · 섹션 · 각주 · 관계). */
@Serializable
data class PageKey(override val projectId: String, val pageId: String) : ProjectKey {
    override val destination get() = Destination.Wiki
}

/**
 * 조사 노트의 메모 하나(시안 17). 위키 문서 편집기에서 머리 · 인포박스 · 소속 · 관계 · 자물쇠를 뺀 것, 첫 줄이 제목.
 * [focusEnd]면 열자마자 마지막 글 블록에 커서(「메모 적기」 · 공유로 받기).
 */
@Serializable
data class NoteKey(val noteId: String, val focusEnd: Boolean = false) : NavKey
