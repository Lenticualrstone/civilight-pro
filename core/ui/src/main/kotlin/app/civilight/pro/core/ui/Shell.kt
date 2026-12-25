package app.civilight.pro.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalIconSeat
import app.civilight.pro.core.designsystem.TopBar
import app.civilight.pro.core.navigation.LocalNavigator

/*
 * 앱 껍데기와 화면 사이의 약속. 껍데기(app)가 채우고 화면은 이것만 부른다.
 * 화면은 자기 바탕을 칠하지 않는다 — 종이와 그 위의 빛은 껍데기가 그린다.
 */

/** 껍데기가 화면에 해 주는 일. */
@Stable
interface Shell {
    /** 사이드바가 늘 보이는 넓은 화면(840 이상)인지. */
    val wide: Boolean

    /** 지금 들어와 있는 프로젝트(메모처럼 그 위에 띄운 화면이어도). 프로젝트 밖이면 null. */
    val project: String? get() = null

    /** 접은 화면의 사이드바(서랍)를 연다. 넓은 화면에서는 아무 일도 없다. */
    fun openSidebar()

    /** 프로젝트로 들어간다. [x] = 누른 자리의 가로 0–1(메인 홈의 빛이 거기서 양옆으로 갈라져 오른다). */
    fun openProject(projectId: String, x: Float = 0.5f)

    /** 사이드 보기로 열어 둔 페이지. */
    val peek: NavKey?

    /** 사이드 보기: 접은 화면은 아래에서 올라오는 시트, 넓은 화면은 사이드바와 같은 칸. null이면 닫기. */
    fun peek(key: NavKey?)

    /** 복원한 것이 있는 자리로 간다(알림의 「열기」). */
    fun openTarget(target: RestoreTarget)
}

val LocalShell = staticCompositionLocalOf<Shell> { error("Shell 없음") }

/** 종이의 맨 아래에서 비울 높이(제스처 막대 · 떠 있는 웹 연결 막대). 목록의 아래 여백에 더한다. */
val LocalPaperBottom = compositionLocalOf { 0.dp }

/** 넘기는 화면의 안쪽 여백: 좌우는 화면 여백, 아래는 48 + [LocalPaperBottom]. */
@Composable
fun pagePadding(top: Dp = 8.dp, bottom: Dp = 48.dp, horizontal: Dp = Cv.gutter): PaddingValues =
    PaddingValues(start = horizontal, end = horizontal, top = top, bottom = bottom + LocalPaperBottom.current)

/** 화면 맨 아래에 붙는 것(입력 막대 · 옮기기 막대)을 키보드나 제스처 막대 위로 올린다. */
@Composable
fun Modifier.paperBottom(): Modifier = windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))

/**
 * 화면의 위 막대. 접은 화면은 [root]면 ≡, 아니면 ←. 넓은 화면은 경로([crumbs])만, 경로가 없고 [root]도 아니면 ← 와 제목.
 * 목록 옆 칸([LocalInPane])에서는 제목도 버튼도 그리지 않고 오른쪽 아이콘만 남긴다.
 */
@Composable
fun PageBar(
    title: String,
    modifier: Modifier = Modifier,
    root: Boolean = false,
    crumbs: List<Crumb> = emptyList(),
    onTitle: (() -> Unit)? = null,
    titleLabel: String? = null,
    line: Boolean = true,
    onBack: (() -> Unit)? = null,
    titleOpen: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val shell = LocalShell.current
    val nav = LocalNavigator.current
    if (LocalInPane.current) {
        TopBar(title = "", modifier = modifier, line = false, actions = actions)
        return
    }
    CompositionLocalProvider(LocalIconSeat provides BarSeat) { Box(modifier.holds()) { TopBar(
        title = title,
        crumbs = if (shell.wide) crumbs.ifEmpty { if (title.isEmpty()) emptyList() else listOf(Crumb(title)) } else emptyList(),
        onMenu = if (root && !shell.wide) ({ shell.openSidebar() }) else null,
        onBack = if (root) null else onBack ?: ({ nav.back() }),
        onTitle = onTitle,
        titleLabel = titleLabel,
        line = false,
        titleOpen = titleOpen,
        actions = actions,
    )
        if (line) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().stays("bar-line").height(1.dp).background(Cv.colors.line))
    } }
}

/** 화면을 옮겨도 위 막대에서 제자리에 남는 아이콘들. 그 밖의 아이콘은 화면과 함께 바뀐다. */
private val BarSeat: @Composable (ImageVector) -> Modifier = { icon ->
    when (icon) {
        Ic.Back -> Modifier.stays("bar-back")
        Ic.Menu -> Modifier.stays("bar-menu")
        Ic.More -> Modifier.stays("bar-more")
        // 메인 홈의 검색 칸 · 검색 화면의 입력란과 이어진다.
        Ic.Search -> Modifier.shared("search")
        else -> Modifier
    }
}

/**
 * 고칠 수 없는 프로젝트인지: 앱보다 새 형식이거나, 지금 웹에서 편집 중. 웹 연결이 이어지고 끊길 때 바로 따라 바뀐다.
 */
@Composable
fun rememberReadOnly(store: ProjectStore): Boolean {
    val lock by LocalAppContainer.current.webEdit.active.collectAsState()
    val loaded by store.loaded.collectAsState()
    return remember(store, lock, loaded) { store.readOnly }
}

/** 지금 웹에서 편집 중인지(휴대폰은 읽기 전용). */
@Composable
fun webEditing(): Boolean = LocalAppContainer.current.webEdit.active.collectAsState().value != null

/** 쓰던 글을 저장소로 넘기는 일들. 껍데기가 앱이 뒤로 갈 때와 웹 편집이 시작되기 직전에 한꺼번에 부른다. */
@Stable
class Flusher {
    private val jobs = LinkedHashSet<() -> Unit>()
    fun add(job: () -> Unit) { jobs += job }
    fun remove(job: () -> Unit) { jobs -= job }
    fun flush() { jobs.toList().forEach { it() } }
}

val LocalFlusher = staticCompositionLocalOf { Flusher() }

/** 글을 쓰는 화면이 단다: 화면을 떠날 때 · 앱이 뒤로 갈 때 · 웹 편집이 시작되기 직전에 [save]. 여러 번 불려도 괜찮아야 한다. */
@Composable
fun OnFlush(save: () -> Unit) {
    val flusher = LocalFlusher.current
    val now by rememberUpdatedState(save)
    DisposableEffect(flusher) {
        val job = { now() }
        flusher.add(job)
        onDispose { flusher.remove(job); job() }
    }
}
