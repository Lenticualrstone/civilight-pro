package app.civilight.pro.feature.home.api

import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 서재(앱 첫 화면): 이어 쓰기 · 프로젝트 목록 · 진행 중 | 보관. */
@Serializable
data object LibraryKey : NavKey

/** 개요(프로젝트 홈 = 문서 목차). */
@Serializable
data class OverviewKey(override val projectId: String, val focusSearch: Boolean = false) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 분류 페이지: 소속별 묶음 · 분류 안 찾기. */
@Serializable
data class CategoryKey(override val projectId: String, val categoryId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 보관한 문서(숨긴 장 · 위키 문서, 되돌리기). */
@Serializable
data class ArchiveKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}
