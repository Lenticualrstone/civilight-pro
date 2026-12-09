package app.civilight.pro

import android.net.Uri
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.civilight.pro.core.ui.HiddenSession
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.FavoritesKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.impl.NotesScreen
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.mindmap.impl.NoteMapScreen
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.impl.NoteScreen
import app.civilight.pro.feature.home.api.ProjectFavoritesKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.home.impl.FavoritesScreen
import app.civilight.pro.feature.home.impl.HiddenScreen
import app.civilight.pro.feature.home.impl.ProjectFavoritesScreen
import app.civilight.pro.feature.home.impl.ProjectSettingsScreen
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import app.civilight.pro.core.brand.InkDropSplash
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalProjectChrome
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.ProjectChrome
import app.civilight.pro.core.ui.WidthClass
import app.civilight.pro.core.ui.rememberWidthClass
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.CoverSettingsKey
import app.civilight.pro.feature.home.api.HourglassColorsKey
import app.civilight.pro.feature.home.impl.HomeOpenHost
import app.civilight.pro.feature.home.impl.HomeScreen
import app.civilight.pro.feature.home.impl.CoverSettingsScreen
import app.civilight.pro.feature.home.impl.HourglassColorsScreen
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.impl.ArchiveScreen
import app.civilight.pro.feature.home.impl.CategoryScreen
import app.civilight.pro.feature.home.impl.LibraryScreen
import app.civilight.pro.feature.home.impl.OverviewScreen
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.impl.NodesScreen
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.scenario.impl.ChapterScreen
import app.civilight.pro.feature.scenario.impl.ManuscriptScreen
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.TermsKey
import app.civilight.pro.feature.settings.api.EffectsKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.impl.AppIconScreen
import app.civilight.pro.feature.settings.impl.TermsScreen
import app.civilight.pro.feature.settings.impl.EffectsScreen
import app.civilight.pro.feature.settings.impl.SettingsScreen
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import app.civilight.pro.feature.wiki.impl.PageScreen
import app.civilight.pro.feature.wiki.impl.WikiScreen
import kotlinx.coroutines.launch

/** 쌓인 화면. 맨 아래는 늘 홈(앱 첫 화면). */
private class StackNavigator(private val stack: MutableList<NavKey>) : Navigator {
    override val current: NavKey get() = stack.last()
    override fun go(key: NavKey) { if (stack.last() != key) stack.add(key) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun replace(key: NavKey) { if (stack.size > 1) stack[stack.lastIndex] = key else stack.add(key) }
    override fun switchTo(key: ProjectKey) {
        // 같은 프로젝트의 화면을 비우고 목적지 하나만 남긴다.
        while (stack.size > 1 && (stack.last() as? ProjectKey)?.projectId == key.projectId) stack.removeAt(stack.lastIndex)
        stack.add(key)
    }
    override fun toHome() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun toLibrary() { toHome(); stack.add(LibraryKey) }
}

@Composable
fun CivilightRoot(
    container: AppContainer,
    playIntro: Boolean,
    pendingOpen: Uri?,
    onOpenHandled: () -> Unit,
    pendingNote: String? = null,
    onNoteHandled: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsState()
    val themes by container.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { container.themes.byId(settings.themeId) }
    val dark = isDark(settings.darkMode)

    val copy = remember(settings.terminology, settings.voiceTone) { AppCopy(settings.terminology, settings.voiceTone) }

    CivilightTheme(tokens, dark) {
        CompositionLocalProvider(LocalAppContainer provides container, LocalAppCopy provides copy) {
            var introDone by rememberSaveable { mutableStateOf(!playIntro) }
            val stack = remember { mutableStateListOf<NavKey>(HomeKey) }
            val navigator = remember { StackNavigator(stack) }

            // 밖에서 연 .cvlt 파일 → 가져와서 개요로.
            val ctx = LocalContext.current
            LaunchedEffect(pendingOpen) {
                val uri = pendingOpen ?: return@LaunchedEffect
                runCatching { container.projects.importCvlt(uri) }
                    .onSuccess { navigator.toHome(); navigator.go(OverviewKey(it.id)) }
                    .onFailure { Toast.makeText(ctx, it.message ?: copy.say("파일을 열 수 없어요", "파일을 열 수 없군."), Toast.LENGTH_LONG).show() }
                onOpenHandled()
            }

            // 공유하기로 받은 메모 → 조사 노트 › 그 메모(커서는 끝에).
            LaunchedEffect(pendingNote) {
                val id = pendingNote ?: return@LaunchedEffect
                navigator.toHome()
                navigator.go(NotesKey)
                navigator.go(NoteKey(id, focusEnd = true))
                onNoteHandled()
            }

            val session = remember { HiddenSession() }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalHiddenSession provides session) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        // 만질 때마다 「쓰는 중」(가린 항목 5분 잠금). 이벤트는 가로채지 않는다.
                        .pointerInput(session) {
                            awaitPointerEventScope {
                                while (true) { awaitPointerEvent(PointerEventPass.Initial); session.touch() }
                            }
                        },
                ) {
                    // 홈 「열기」 녹음은 홈 · 개요 위 맨 위층에 그린다(홈 → 개요로 넘어가도 이어서).
                    if (introDone) HomeOpenHost { AppShell(stack, navigator) }
                    else InkDropSplash(settings.appIcon, onFinished = { introDone = true }, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/**
 * 프로젝트 안이면 프로젝트 패널, 서재 · 즐겨찾기 · 가린 항목이면 서재 패널(시안 13)을 두른다. 설정 화면은 화면만.
 * 넓은 화면에서 프로젝트 패널은 늘 보이고, 서재 패널은 어디서나 ☰로 여는 덮개.
 * 가린 프로젝트 · 가린 항목 화면은 캡처 · 최근 앱 미리보기를 막고(FLAG_SECURE), 잠기면 가린 항목으로 돌아간다.
 */
@Composable
private fun AppShell(stack: List<NavKey>, navigator: Navigator) {
    val top = stack.last()
    val projectKey = top as? ProjectKey
    // 홈 · 서재 · 즐겨찾기 · 조사 노트 목록 · 가린 항목 = 앱 패널 쪽 화면(☰). 메모 · 노드 노트는 그 아래 화면(←).
    val libraryContext = top == HomeKey || top == LibraryKey || top == FavoritesKey || top == HiddenKey || top == NotesKey
    val width = rememberWidthClass()
    val permanent = width == WidthClass.Expanded
    // 펼친 화면의 홈은 앱 패널이 늘 보이고(시안 홈 4 · 옆 요약), 무대가 패널과 요약 사이를 채운다.
    val homePanel = permanent && top == HomeKey
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val app = LocalAppContainer.current
    val session = LocalHiddenSession.current
    val settings by app.settings.settings.collectAsState()
    val hiddenProject = projectKey != null && projectKey.projectId in settings.hiddenProjects
    val ctx = LocalContext.current

    // 캡처 · 최근 앱 미리보기 막기.
    val secure = top == HiddenKey || hiddenProject
    val activity = LocalActivity.current
    DisposableEffect(secure, activity) {
        val w = activity?.window
        if (secure) w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
    // 가린 프로젝트 안인데 잠겼으면(5분 · 자물쇠) 가린 항목으로 돌아가 다시 인증.
    LaunchedEffect(hiddenProject, session.unlocked) {
        if (hiddenProject && !session.unlocked) { navigator.toHome(); navigator.go(HiddenKey) }
    }
    // 5분 동안 쓰지 않으면 다시 잠근다.
    LaunchedEffect(session.unlocked) {
        while (session.unlocked) {
            delay(5_000)
            if (session.expired()) session.lock()
        }
    }
    // 가린 프로젝트를 고치는 것도 「쓰는 중」으로 센다(키보드 입력은 손가락 이벤트가 아니므로).
    if (hiddenProject && projectKey != null) {
        val store = rememberProjectStore(projectKey.projectId)
        LaunchedEffect(store) { store.meta.collect { session.touch() } }
    }

    val projectChrome = remember(permanent, drawer) { ProjectChrome(permanent) { scope.launch { drawer.open() } } }
    val libraryChrome = remember(drawer) { ProjectChrome(false) { scope.launch { drawer.open() } } }
    val homeChrome = remember { ProjectChrome(true) {} }
    val chrome = when {
        projectKey != null -> projectChrome
        homePanel -> homeChrome
        libraryContext -> libraryChrome
        else -> null
    }
    val panelInDrawer = (libraryContext && !homePanel) || (projectKey != null && !permanent)
    val content: @Composable () -> Unit = {
        CompositionLocalProvider(LocalProjectChrome provides chrome, LocalDetailPane provides DetailPane) {
            Screens(stack, navigator)
            // 열릴 때마다 새로 등록해(가장 나중 = 먼저 받음) 화면 안 뒤로 가기(개요의 홈 돌아오기 녹음 등)보다 패널 닫기를 먼저 한다.
            if (panelInDrawer && drawer.isOpen) BackHandler { scope.launch { drawer.close() } }
        }
    }

    // 덮개 패널이 없는 화면(설정 · 넓은 화면의 프로젝트)으로 가면 닫는다.
    LaunchedEffect(panelInDrawer) { if (!panelInDrawer) drawer.snapTo(DrawerValue.Closed) }
    ModalNavigationDrawer(
        drawerState = drawer,
        // 홈은 좌우로 넘겨 프로젝트를 바꾸므로 쓸기로 패널을 열지 않는다(☰로만).
        gesturesEnabled = panelInDrawer && top != HomeKey,
        drawerContent = {
            // 패널 틀은 늘 둔다: 폭이 0이 되면 닫힘 위치를 잃어 다음에 패널이 열린 채 시작한다.
            val last = remember { mutableStateOf<ProjectKey?>(null) }
            if (projectKey != null) last.value = projectKey
            ModalDrawerSheet(
                drawerContainerColor = Cv.colors.band,
                drawerContentColor = Cv.colors.onBand,
                modifier = Modifier.width(300.dp),
            ) {
                val close = { scope.launch { drawer.close() }; Unit }
                if (libraryContext || last.value == null) {
                    LibraryPanel(navigator, onNavigated = close, onNotice = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() })
                } else last.value?.let { k -> ProjectPanel(k, navigator, onNavigated = close) }
            }
        },
    ) {
        if (permanent) {
            Row(Modifier.fillMaxSize()) {
                if (homePanel) Box(Modifier.width(300.dp).fillMaxHeight()) {
                    LibraryPanel(navigator, onNavigated = {}, onNotice = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() })
                }
                AnimatedVisibility(
                    visible = projectKey != null,
                    enter = if (Cv.reducedMotion) fadeIn(tween(0)) else slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { -it },
                    exit = if (Cv.reducedMotion) fadeOut(tween(0)) else slideOutHorizontally(tween(200, easing = CvMotion.EmphasizedAccelerate)) { -it },
                ) {
                    val last = remember { mutableStateOf<ProjectKey?>(null) }
                    if (projectKey != null) last.value = projectKey
                    last.value?.let { k ->
                        Box(Modifier.width(280.dp).fillMaxHeight()) { ProjectPanel(k, navigator, onNavigated = {}) }
                    }
                }
                Box(Modifier.weight(1f)) { content() }
            }
        } else content()
    }
}

/**
 * 목록-상세의 오른쪽 칸에 그릴 화면(기능 모듈끼리 impl을 부르지 않게 앱이 이어 준다).
 * 연표(사건 분류 페이지) → 사건 문서, 조사 노트 목록 → 메모.
 */
private val DetailPane: @Composable (NavKey) -> Unit = { key ->
    when (key) {
        is PageKey -> PageScreen(key)
        is NoteKey -> NoteScreen(key)
        else -> Unit
    }
}

@Composable
private fun Screens(stack: List<NavKey>, navigator: Navigator) {
    val reduced = Cv.reducedMotion
    NavDisplay(
        backStack = stack,
        onBack = { navigator.back() },
        transitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { it / 8 } + fadeIn(tween(CvMotion.Medium)))
                .togetherWith(fadeOut(tween(CvMotion.Short)))
        },
        popTransitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else fadeIn(tween(CvMotion.Medium)).togetherWith(
                slideOutHorizontally(tween(200, easing = CvMotion.EmphasizedAccelerate)) { it / 8 } + fadeOut(tween(200))
            )
        },
        predictivePopTransitionSpec = {
            fadeIn(tween(CvMotion.Medium)).togetherWith(slideOutHorizontally(tween(200)) { it / 8 } + fadeOut(tween(200)))
        },
        entryProvider = entryProvider {
            entry<HomeKey> { HomeScreen() }
            entry<LibraryKey> { LibraryScreen() }
            entry<OverviewKey> { OverviewScreen(it) }
            entry<CategoryKey> { CategoryScreen(it) }
            entry<ArchiveKey> { ArchiveScreen(it) }
            entry<ManuscriptKey> { ManuscriptScreen(it) }
            entry<ChapterKey> { ChapterScreen(it) }
            entry<NodesKey> { NodesScreen(it) }
            entry<WikiKey> { WikiScreen(it) }
            entry<PageKey> { PageScreen(it) }
            entry<FavoritesKey> { FavoritesScreen() }
            entry<HiddenKey> { HiddenScreen() }
            entry<NotesKey> { NotesScreen() }
            entry<NoteKey> { NoteScreen(it) }
            entry<NoteMapKey> { NoteMapScreen(it) }
            entry<ProjectSettingsKey> { ProjectSettingsScreen(it) }
            entry<HourglassColorsKey> { HourglassColorsScreen(it) }
            entry<CoverSettingsKey> { CoverSettingsScreen(it) }
            entry<ProjectFavoritesKey> { ProjectFavoritesScreen(it) }
            entry<SettingsKey> { SettingsScreen() }
            entry<AppIconKey> { AppIconScreen() }
            entry<TermsKey> { TermsScreen() }
            entry<EffectsKey> { EffectsScreen() }
        },
    )
}
