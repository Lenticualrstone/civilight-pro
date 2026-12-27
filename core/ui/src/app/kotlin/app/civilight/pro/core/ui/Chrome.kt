package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore

/** 앱 의존성(저장소들). */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer 없음") }

/**
 * 목록-상세 두 칸의 오른쪽 칸(펼친 화면): 앱이 화면 키를 받아 그 화면을 칸 안에 그린다.
 * 기능 모듈끼리 서로의 impl을 부르지 않게 앱(`Root`)이 넣어 준다. null이면 두 칸을 쓰지 않는다.
 * 쓰는 곳: 연표(사건 분류 페이지) → 사건 문서, 조사 노트 목록 → 메모.
 */
val LocalDetailPane = staticCompositionLocalOf<(@Composable (androidx.navigation3.runtime.NavKey) -> Unit)?> { null }

/** 이 화면이 다른 화면의 오른쪽 칸 안에 그려지는지. 위 막대 ←를 그리지 않는다. */
val LocalInPane = staticCompositionLocalOf { false }

/** 프로젝트 저장소를 꺼낸다(같은 id면 같은 객체). */
@Composable
fun rememberProjectStore(projectId: String): ProjectStore {
    val app = LocalAppContainer.current
    return remember(projectId) { app.projects.open(projectId) }
}
