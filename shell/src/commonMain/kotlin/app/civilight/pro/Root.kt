package app.civilight.pro

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.ui.HiddenSession
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalWebLink
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.ui.OverlayBackdropHost
import app.civilight.pro.core.effects.liquid.MomentDurations
import app.civilight.pro.core.effects.liquid.SplashMoment
import app.civilight.pro.core.effects.liquid.rememberSplashMoment
import androidx.compose.ui.graphics.graphicsLayer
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
import app.civilight.pro.core.ui.BackHandler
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
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import app.civilight.pro.core.ui.LocalWebDesktop
import app.civilight.pro.core.ui.ShellCommands
import androidx.compose.ui.Alignment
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

/** 탐정 테마 id(core:plugin 기본 테마). 액체 은 스플래시는 이 테마일 때만(사용자 결정). */
private const val DETECTIVE_THEME = "lilac-raven"

/**
 * 쌓인 화면. 맨 아래는 늘 홈(앱 첫 화면).
 * 바꾸기는 [work]에 바로 하고(그래서 [current]는 늘 최신), 화면(NavDisplay)이 보는 [stack]에는 한 번에 옮긴다 —
 * 패널이 `toHome(); go(…)`처럼 두 번 불러도 처음 · 끝 화면만 보고 전환을 고르기 위해서(장 넘기기 물결 · 수은 막, [pickLiquid]).
 * 액체 전환이 아니면 같은 흐름 안에서 바로 옮긴다.
 */
private class StackNavigator(
    private val stack: MutableList<NavKey>,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val liquid: LiquidNavHost,
    private val chapterIndex: (String, String) -> Int?,
    /** 늘 남는 바닥 화면 수. 휴대폰 = 1(홈), 웹 = 2(홈 위 서재 — 웹 첫 화면은 서재). */
    private val base: Int = 1,
) : Navigator {
    private val work = mutableStateListOf<NavKey>().apply { addAll(stack) }
    private var pending = false

    override val current: NavKey get() = work.last()
    override fun go(key: NavKey) { if (work.last() != key) { work.add(key); changed(pop = false) } }
    override fun back() { if (work.size > base) { work.removeAt(work.lastIndex); changed(pop = true) } }
    override fun replace(key: NavKey) { if (work.size > base) work[work.lastIndex] = key else work.add(key); changed(pop = false) }
    override fun switchTo(key: ProjectKey) {
        // 같은 프로젝트의 화면을 비우고 목적지 하나만 남긴다.
        while (work.size > 1 && (work.last() as? ProjectKey)?.projectId == key.projectId) work.removeAt(work.lastIndex)
        work.add(key)
        changed(pop = false)
    }
    // 홈으로는 패널(「홈」 · 즐겨찾기 · 조사 노트 앞)에서 주로 부르므로 뒤로 가기로 치지 않는다.
    override fun toHome() { if (work.size > base) { while (work.size > base) work.removeAt(work.lastIndex); changed(pop = false) } }
    override fun toLibrary() { while (work.size > 1) work.removeAt(work.lastIndex); work.add(LibraryKey); changed(pop = false) }

    private fun publish() { if (stack != work) { stack.clear(); stack.addAll(work) } }

    private fun changed(pop: Boolean) {
        if (pending) return
        // 뒤로 가기(예측 뒤로 포함)는 같은 흐름 안에서 끝내야 깜빡이지 않는다 — 장 → 장이 아니면 바로 옮긴다.
        if (!liquid.canRun() || (pop && pickLiquid(stack.last(), work.last(), true, chapterIndex) == null)) { publish(); return }
        pending = true
        val popAtStart = pop
        scope.launch {
            pending = false
            val from = stack.last()
            val to = work.last()
            val pick = if (liquid.canRun()) pickLiquid(from, to, popAtStart, chapterIndex) else null
            if (pick == null) publish() else liquid.start(pick) { publish() }
        }
    }
}

@Composable
fun CivilightRoot(
    container: AppContainer,
    playIntro: Boolean,
    pendingOpen: ProjectImport?,
    onOpenHandled: () -> Unit,
    pendingNote: String? = null,
    onNoteHandled: () -> Unit = {},
    /** 첫 화면을 서재로(웹). 그러면 홈(모래시계 무대) 위에 서재가 늘 깔리고, 「홈으로」도 서재로 간다. */
    startAtLibrary: Boolean = false,
) {
    val settings by container.settings.settings.collectAsState()
    val themes by container.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { container.themes.byId(settings.themeId) }
    val dark = isDark(settings.darkMode)

    val copy = remember(settings.terminology, settings.voiceTone) { AppCopy(settings.terminology, settings.voiceTone) }

    CivilightTheme(tokens, dark) {
        CompositionLocalProvider(LocalAppContainer provides container, LocalAppCopy provides copy) {
            var introDone by rememberSaveable { mutableStateOf(!playIntro) }
            val stack = remember { if (startAtLibrary) mutableStateListOf<NavKey>(HomeKey, LibraryKey) else mutableStateListOf<NavKey>(HomeKey) }
            val liquid = remember { LiquidNavHost() }
            val fx = rememberFx()
            liquid.fx = fx
            val navScope = rememberCoroutineScope()
            val navigator = remember {
                StackNavigator(stack, navScope, liquid, chapterIndex = { projectId, chapterId ->
                    container.projects.open(projectId).chapters.value.firstOrNull { it.id == chapterId }?.index
                }, base = if (startAtLibrary) 2 else 1)
            }

            // 홈 「열기」 · 돌아오기 녹음이 도는 중인지(HomeOpenHost가 알려 줌). 밖에서 들어온 이동은 녹음이 끝난 뒤에 한다 —
            // 녹음이 덮인 순간 하는 이동(개요 열기 · 뒤로)이 새 화면 위에 겹치지 않게(길어야 1.8초).
            // 키에 넣지 않고 이동 직전에만 기다린다(녹음이 시작 · 끝날 때 파일 가져오기가 중간에 끊기지 않게).
            val meltBusy = remember { mutableStateOf(false) }
            suspend fun awaitMeltIdle() { snapshotFlow { meltBusy.value }.first { !it } }

            // 밖에서 연 .cvlt 파일 → 가져와서 개요로.
            val toast = rememberToaster()
            LaunchedEffect(pendingOpen) {
                val open = pendingOpen ?: return@LaunchedEffect
                runCatching { open.run(container.projects) }
                    .onSuccess { awaitMeltIdle(); navigator.toHome(); navigator.go(OverviewKey(it.id)) }
                    .onFailure { toast(it.message ?: copy.say("파일을 열 수 없어요", "파일을 열 수 없군."), true) }
                onOpenHandled()
            }

            // 공유하기로 받은 메모 → 조사 노트 › 그 메모(커서는 끝에).
            LaunchedEffect(pendingNote) {
                val id = pendingNote ?: return@LaunchedEffect
                awaitMeltIdle()
                navigator.toHome()
                navigator.go(NotesKey)
                navigator.go(NoteKey(id, focusEnd = true))
                onNoteHandled()
            }

            // 웹: 휴대폰에서 기밀 서고를 「웹에서도 열기」 했으면 처음부터 풀린 채로(서재를 다시 띄울 때마다 새로 정한다).
            val webLink = LocalWebLink.current
            val session = remember { HiddenSession().also { if (webLink?.vaultOpen == true) it.unlock() } }
            // 주사율 설정(평소 무대 · 전환)은 모든 연출이 LocalEffectsPacing으로 읽는다.
            CompositionLocalProvider(LocalNavigator provides navigator, LocalHiddenSession provides session, LocalEffectsPacing provides fx.pacing, LocalLibraryLanding provides startAtLibrary) {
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
                    // 창 · 시트 · 메뉴 뒤 배경 처리(어둡게만 · 블러 · 서리유리)는 앱 전체에 한 번.
                    // 홈 「열기」 녹음은 홈 · 개요 위 맨 위층에 그린다(홈 → 개요로 넘어가도 이어서).
                    // 시작 장면: 탐정 테마 + 큰 연출이면 액체 은 스플래시(1600ms) 뒤 첫 화면으로 350ms 교차 페이드, 아니면 「먹 한 방울」 그대로.
                    // 둘 다 강제 재생(누르면 건너뛰기 · 일찍 끊기 없음), 동작 줄이기면 장면 없이 첫 화면.
                    val silver = remember { settings.themeId == DETECTIVE_THEME && fx.live }
                    var fading by rememberSaveable { mutableStateOf(false) }
                    if (introDone || fading) OverlayBackdropHost(fx, Modifier.fillMaxSize()) { HomeOpenHost(onBusyChange = { meltBusy.value = it }) { AppShell(stack, navigator, liquid) } }
                    if (!introDone) {
                        if (silver) SilverSplash(fx, onFade = { fading = true }, onFinished = { introDone = true; fading = false }, modifier = Modifier.fillMaxSize())
                        else InkDropSplash(settings.appIcon, onFinished = { introDone = true }, modifier = Modifier.fillMaxSize())
                    }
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
private fun AppShell(stack: List<NavKey>, navigator: Navigator, liquid: LiquidNavHost) {
    val top = stack.last()
    val projectKey = top as? ProjectKey
    // 홈 · 서재 · 즐겨찾기 · 조사 노트 목록 · 가린 항목 = 앱 패널 쪽 화면(☰). 메모 · 노드 노트는 그 아래 화면(←).
    val libraryContext = top == HomeKey || top == LibraryKey || top == FavoritesKey || top == HiddenKey || top == NotesKey
    val width = rememberWidthClass()
    // 웹의 넓은 창: 사이드바(프로젝트 밖 = 앱 패널, 안 = 프로젝트 패널)가 어디서나 늘 보인다. ⌘\로 접고 펼친다.
    val web = LocalWebDesktop.current
    var sidebarOpen by rememberSaveable { mutableStateOf(true) }
    val permanent = web || width == WidthClass.Expanded
    // 펼친 화면의 홈은 앱 패널이 늘 보이고(시안 홈 4 · 옆 요약), 무대가 패널과 요약 사이를 채운다.
    val homePanel = permanent && (top == HomeKey || (web && projectKey == null))
    val showPanel = !web || sidebarOpen
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val app = LocalAppContainer.current
    val session = LocalHiddenSession.current
    val settings by app.settings.settings.collectAsState()
    val hiddenProject = projectKey != null && projectKey.projectId in settings.hiddenProjects
    val toast = rememberToaster()

    // 캡처 · 최근 앱 미리보기 막기.
    SecureWindow(top == HiddenKey || hiddenProject)
    // 가린 프로젝트 안인데 잠겼으면(5분 · 자물쇠) 가린 항목으로 돌아가 다시 인증.
    LaunchedEffect(hiddenProject, session.unlocked) {
        if (hiddenProject && !session.unlocked) { navigator.toHome(); navigator.go(HiddenKey) }
    }
    // 웹(휴대폰과 연결): 5분 잠금은 웹 연결 쪽이 센다(탭이 뒤에 있어 화면이 멈춰도 잠그고 휴대폰에 알리도록).
    // 앱은 지금 기밀 서고 프로젝트 안인지만 알린다 — 잠길 때 그 안이었으면 「잠겼어요」 안내.
    val webLink = LocalWebLink.current
    if (webLink != null) LaunchedEffect(hiddenProject) { webLink.viewingVault(hiddenProject) }
    // 5분 동안 쓰지 않으면 다시 잠근다.
    LaunchedEffect(session.unlocked) {
        while (session.unlocked && webLink == null) {
            delay(5_000)
            if (session.expired()) session.lock()
        }
    }
    // 가린 프로젝트를 고치는 것도 「쓰는 중」으로 센다(키보드 입력은 손가락 이벤트가 아니므로).
    if (hiddenProject && projectKey != null) {
        val store = rememberProjectStore(projectKey.projectId)
        LaunchedEffect(store) { store.meta.collect { session.touch() } }
    }

    val projectChrome = remember(permanent, drawer, web, sidebarOpen) {
        if (web) ProjectChrome(sidebarOpen) { sidebarOpen = true } else ProjectChrome(permanent) { scope.launch { drawer.open() } }
    }
    val libraryChrome = remember(drawer) { ProjectChrome(false) { scope.launch { drawer.open() } } }
    val homeChrome = remember(web, sidebarOpen) { if (web) ProjectChrome(sidebarOpen) { sidebarOpen = true } else ProjectChrome(true) {} }

    // 웹 단축키: ⌘K = 찾기(프로젝트 안이면 개요의 찾기 칸, 밖이면 서재), ⌘\ = 사이드바 접기 · 펼치기.
    if (web) DisposableEffect(projectKey?.projectId) {
        ShellCommands.search = {
            val id = projectKey?.projectId
            if (id != null) navigator.switchTo(OverviewKey(id, focusSearch = true)) else navigator.toLibrary()
        }
        ShellCommands.toggleSidebar = { sidebarOpen = !sidebarOpen }
        onDispose { ShellCommands.search = null; ShellCommands.toggleSidebar = null }
    }
    val chrome = when {
        projectKey != null -> projectChrome
        homePanel -> homeChrome
        libraryContext -> libraryChrome
        else -> null
    }
    val panelInDrawer = !web && ((libraryContext && !homePanel) || (projectKey != null && !permanent))
    val content: @Composable () -> Unit = { Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalProjectChrome provides chrome, LocalDetailPane provides DetailPane) {
            liquid.Host(Modifier.fillMaxSize()) { Screens(stack, navigator, liquid) }
            // 웹: 오른쪽 보조 창은 늘 서 있는 단 대신 떠 있는 작은 창(사용자 결정) — 장 목차 · 인물로 바로 가기.
            if (web && projectKey != null && (top is ChapterKey || top is ManuscriptKey || top is PageKey)) {
                FloatingAux(projectKey, navigator, Modifier.align(Alignment.TopEnd))
            }
            // 열릴 때마다 새로 등록해(가장 나중 = 먼저 받음) 화면 안 뒤로 가기(개요의 홈 돌아오기 녹음 등)보다 패널 닫기를 먼저 한다.
            if (panelInDrawer && drawer.isOpen) BackHandler { scope.launch { drawer.close() } }
        }
    } }

    // 덮개 패널이 없는 화면(설정 · 넓은 화면의 프로젝트)으로 가면 닫는다.
    LaunchedEffect(panelInDrawer) { if (!panelInDrawer) drawer.snapTo(DrawerValue.Closed) }
    ModalNavigationDrawer(
        drawerState = drawer,
        // 홈은 좌우로 넘겨 프로젝트를 바꾸므로 쓸기로 패널을 열지 않는다(☰로만).
        // 다만 열린 뒤에는 홈에서도 켠다 — 꺼 두면 반대로 쓸기 · 바깥 누르기(scrim)로 닫히지 않는다.
        gesturesEnabled = panelInDrawer && (top != HomeKey || drawer.currentValue == DrawerValue.Open || drawer.targetValue == DrawerValue.Open),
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
                    LibraryPanel(navigator, onNavigated = close, onNotice = { toast(it, false) })
                } else last.value?.let { k -> ProjectPanel(k, navigator, onNavigated = close) }
            }
        },
    ) {
        if (permanent) {
            Row(Modifier.fillMaxSize()) {
                if (homePanel && showPanel) Box(Modifier.width(if (web) 264.dp else 300.dp).fillMaxHeight()) {
                    LibraryPanel(navigator, onNavigated = {}, onNotice = { toast(it, false) })
                }
                AnimatedVisibility(
                    visible = projectKey != null && showPanel,
                    enter = if (Cv.reducedMotion) fadeIn(tween(0)) else slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { -it },
                    exit = if (Cv.reducedMotion) fadeOut(tween(0)) else slideOutHorizontally(tween(200, easing = CvMotion.EmphasizedAccelerate)) { -it },
                ) {
                    val last = remember { mutableStateOf<ProjectKey?>(null) }
                    if (projectKey != null) last.value = projectKey
                    last.value?.let { k ->
                        Box(Modifier.width(if (web) 264.dp else 280.dp).fillMaxHeight()) { ProjectPanel(k, navigator, onNavigated = {}) }
                    }
                }
                Box(Modifier.weight(1f)) {
                    // 웹: 마우스에 맞게 누르는 자리 최소 크기를 줄인다(손가락 48 → 36).
                    if (web) CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 36.dp) { content() }
                    else content()
                }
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
private fun Screens(stack: List<NavKey>, navigator: Navigator, liquid: LiquidNavHost) {
    val reduced = Cv.reducedMotion
    NavDisplay(
        backStack = stack,
        onBack = { navigator.back() },
        transitionSpec = {
            // 액체 전환(장 넘기기 물결 · 수은 막)이 대신 그릴 때는 바로 바꾼다.
            if (reduced || liquid.instant) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { it / 8 } + fadeIn(tween(CvMotion.Medium)))
                .togetherWith(fadeOut(tween(CvMotion.Short)))
        },
        popTransitionSpec = {
            if (reduced || liquid.instant) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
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
            entry<OverviewKey> { WebColumn(WebCol.Wide) { OverviewScreen(it) } }
            entry<CategoryKey> { WebColumn(WebCol.Wide) { CategoryScreen(it) } }
            entry<ArchiveKey> { WebColumn(WebCol.Wide) { ArchiveScreen(it) } }
            entry<ManuscriptKey> { WebColumn(WebCol.Read) { ManuscriptScreen(it) } }
            entry<ChapterKey> { WebColumn(WebCol.Read) { ChapterScreen(it) } }
            entry<NodesKey> { NodesScreen(it) }
            entry<WikiKey> { WebColumn(WebCol.Wide) { WikiScreen(it) } }
            entry<PageKey> { WebColumn(WebCol.Read) { PageScreen(it) } }
            entry<FavoritesKey> { WebColumn(WebCol.Wide) { FavoritesScreen() } }
            entry<HiddenKey> { WebColumn(WebCol.Wide) { HiddenScreen() } }
            entry<NotesKey> { WebColumn(WebCol.Wide) { NotesScreen() } }
            entry<NoteKey> { WebColumn(WebCol.Read) { NoteScreen(it) } }
            entry<NoteMapKey> { NoteMapScreen(it) }
            entry<ProjectSettingsKey> { WebColumn(WebCol.Wide) { ProjectSettingsScreen(it) } }
            entry<HourglassColorsKey> { WebColumn(WebCol.Wide) { HourglassColorsScreen(it) } }
            entry<CoverSettingsKey> { WebColumn(WebCol.Wide) { CoverSettingsScreen(it) } }
            entry<ProjectFavoritesKey> { WebColumn(WebCol.Wide) { ProjectFavoritesScreen(it) } }
            entry<SettingsKey> { WebColumn(WebCol.Wide) { SettingsScreen() } }
            entry<AppIconKey> { WebColumn(WebCol.Wide) { AppIconScreen() } }
            entry<TermsKey> { WebColumn(WebCol.Wide) { TermsScreen() } }
            entry<EffectsKey> { WebColumn(WebCol.Wide) { EffectsScreen() } }
        },
    )
}

/**
 * 액체 은 스플래시(탐정 시안 순간 효과 「스플래시」): 바탕 위 은 물방울 → 「C」 → Civilight 글자 1600ms,
 * 끝 그림을 둔 채 [onFade](첫 화면을 아래에 그리기 시작) → 350ms 동안 사라진 뒤 [onFinished].
 */
@Composable
private fun SilverSplash(fx: app.civilight.pro.core.ui.Fx, onFade: () -> Unit, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val state = rememberSplashMoment()
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    val fade by androidx.compose.runtime.rememberUpdatedState(onFade)
    val finish by androidx.compose.runtime.rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        state.play()
        delay(MomentDurations.SPLASH.toLong())
        fade()
        alpha.animateTo(0f, tween(MomentDurations.SPLASH_CROSSFADE, easing = androidx.compose.animation.core.LinearEasing))
        finish()
    }
    Box(modifier.graphicsLayer { this.alpha = alpha.value }.background(MaterialTheme.colorScheme.background)) {
        SplashMoment(Modifier.fillMaxSize(), state = state, dark = fx.dark, quality = fx.quality, reducedMotion = false)
    }
}
