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

/** 서재 패널 › 즐겨찾기: 즐겨찾기한 프로젝트. */
@Serializable
data object FavoritesKey : NavKey

/** 서재 패널 › 가린 항목: 기기 잠금(지문 · PIN)으로 연 뒤 가린 프로젝트 목록. */
@Serializable
data object HiddenKey : NavKey

/** 프로젝트 설정: 이름 · 소개, 표지, 분류, 즐겨찾기, 내보내기, 가리기, 보관, 지우기. */
@Serializable
data class ProjectSettingsKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 프로젝트 패널 › 즐겨찾기: 별을 붙인 위키 문서(분류별). */
@Serializable
data class ProjectFavoritesKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Favorites
}

/** 서재 패널 › 조사 노트: 프로젝트 밖 메모 · 노드 노트 목록(고정 + 최근 고친 순), 아래 「메모 적기」 막대(시안 17). */
@Serializable
data object NotesKey : NavKey
