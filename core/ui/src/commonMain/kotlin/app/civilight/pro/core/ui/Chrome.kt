package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.BackButton
import app.civilight.pro.core.designsystem.MenuButton
import app.civilight.pro.core.navigation.LocalNavigator

/** 앱 의존성(저장소들). */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer 없음") }

/**
 * 프로젝트 껍데기(사이드 패널)와 화면 사이의 약속.
 * - [panelPermanent]: 넓은 화면이면 패널이 늘 보이므로 ≡를 그리지 않는다.
 * - [openPanel]: 커버(좁은 화면)에서 ≡를 누르면 부른다.
 */
@Stable
class ProjectChrome(
    val panelPermanent: Boolean,
    val openPanel: () -> Unit,
)

val LocalProjectChrome = staticCompositionLocalOf<ProjectChrome?> { null }

/**
 * 웹의 넓은 창(데스크톱 브라우저)인지. 웹 앱(`:web`)만 창 너비를 보고 켠다 — 안드로이드는 늘 false라 화면이 그대로다.
 * 켜지면: 사이드바가 늘 보이고, 바닥 시트는 가운데 작은 창, 줄 간격은 마우스에 맞게 촘촘히, 읽는 화면은 가운데 단.
 */
val LocalWebDesktop = staticCompositionLocalOf { false }

/** 사이드바 맨 아래 계정 · 저장 자리. 웹 앱이 채운다(안드로이드는 null). */
val LocalAccountSlot = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

/** 웹 단축키(⌘K 찾기 · ⌘\ 사이드바)를 앱 껍데기로 잇는 자리. 껍데기가 채우고 웹 앱이 부른다. 안드로이드는 쓰지 않는다. */
object ShellCommands {
    var search: (() -> Unit)? = null
    var toggleSidebar: (() -> Unit)? = null
}

/**
 * 목록-상세 두 칸의 오른쪽 칸(펼친 화면): 앱이 화면 키를 받아 그 화면을 칸 안에 그린다.
 * 기능 모듈끼리 서로의 impl을 부르지 않게 앱(`Root`)이 넣어 준다. null이면 두 칸을 쓰지 않는다.
 * 쓰는 곳: 연표(사건 분류 페이지) → 사건 문서, 조사 노트 목록 → 메모.
 */
val LocalDetailPane = staticCompositionLocalOf<(@Composable (androidx.navigation3.runtime.NavKey) -> Unit)?> { null }

/** 이 화면이 다른 화면의 오른쪽 칸 안에 그려지는지. 위 막대 ←를 그리지 않는다. */
val LocalInPane = staticCompositionLocalOf { false }

/**
 * 위 막대 왼쪽 버튼: 목적지 첫 화면이면 ≡(커버) 또는 없음(넓은 화면), 그 아래 화면이면 ←.
 * [root] = 이 화면이 목적지의 첫 화면인지.
 */
@Composable
fun ProjectNavButton(root: Boolean): (@Composable () -> Unit)? {
    val chrome = LocalProjectChrome.current
    val nav = LocalNavigator.current
    return when {
        // 목록-상세의 오른쪽 칸 안: 뒤로 갈 곳은 왼쪽 목록이므로 버튼을 그리지 않는다.
        LocalInPane.current -> null
        !root -> ({ BackButton { nav.back() } })
        chrome != null && !chrome.panelPermanent -> ({ MenuButton { chrome.openPanel() } })
        else -> null
    }
}

/** 프로젝트 저장소를 꺼낸다(같은 id면 같은 객체). */
@Composable
fun rememberProjectStore(projectId: String): ProjectStore {
    val app = LocalAppContainer.current
    return remember(projectId) { app.projects.open(projectId) }
}

/** 창 너비 구분. 폴더블: 커버 = Compact, 펼침 = Medium/Expanded. */
enum class WidthClass { Compact, Medium, Expanded }

@Composable
fun rememberWidthClass(): WidthClass {
    val sc = currentWindowAdaptiveInfo().windowSizeClass
    return when {
        sc.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) -> WidthClass.Expanded
        sc.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> WidthClass.Medium
        else -> WidthClass.Compact
    }
}

/** 이 칸이 넓은지(목록-상세 두 칸을 나눌지). 창이 아니라 받은 칸 너비로 판단. */
@Composable
fun WidthAware(modifier: Modifier = Modifier, content: @Composable BoxWithConstraintsScope.(wide: Boolean) -> Unit) {
    BoxWithConstraints(modifier) { content(maxWidth >= 600.dp) }
}
