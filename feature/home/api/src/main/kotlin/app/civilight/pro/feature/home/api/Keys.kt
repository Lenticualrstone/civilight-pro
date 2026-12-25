package app.civilight.pro.feature.home.api

import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/**
 * 홈(앱 첫 화면 · 쌓인 화면의 맨 아래, 탐정 시안 홈 · 용어에 따라 「홈」 · 「사무소」):
 * 먹 무대 위 모래시계(또는 현상 액자)를 좌우로 넘겨 즐겨찾기 프로젝트를 고르고 「열기」로 개요.
 */
@Serializable
data object HomeKey : NavKey

/** 서재(관리 화면): 이어 쓰기 · 프로젝트 목록 · 진행 중 | 보관. */
@Serializable
data object LibraryKey : NavKey

/** 개요(프로젝트 홈 = 문서 목차). */
@Serializable
data class OverviewKey(override val projectId: String, val focusSearch: Boolean = false) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 검색: 제목과 본문을 함께. [projectId]가 null이면 모든 프로젝트와 메모에서. */
@Serializable
data class SearchKey(val projectId: String? = null, val query: String = "") : NavKey

/** 휴지통: 지운 지 30일이 안 된 것. [projectId]가 null이면 모든 프로젝트. */
@Serializable
data class TrashKey(val projectId: String? = null) : NavKey

/** 보관함: 이 프로젝트에서 보관한 장과 페이지. */
@Serializable
data class ArchiveKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 서재 패널 › 가린 항목: 기기 잠금(지문 · PIN)으로 연 뒤 가린 프로젝트 목록. */
@Serializable
data object HiddenKey : NavKey

/** 프로젝트 설정: 이름 · 소개, 표지, 분류, 즐겨찾기, 내보내기, 가리기, 보관, 지우기. */
@Serializable
data class ProjectSettingsKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}

/** 서재 패널 › 조사 노트: 프로젝트 밖 메모 · 노드 노트 목록(고정 + 최근 고친 순), 아래 「메모 적기」 막대(시안 17). */
@Serializable
data object NotesKey : NavKey

/** 읽지 못한 부분: 못 읽은 자리의 목록과 원본 내보내기. */
@Serializable
data class UnreadKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Overview
}
