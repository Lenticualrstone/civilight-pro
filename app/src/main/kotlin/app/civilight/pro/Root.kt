package app.civilight.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.brand.BookSplash
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFontChoice
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.OverlayHost
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.effects.light.LightPalette
import app.civilight.pro.core.effects.light.LocalLightPalette
import app.civilight.pro.core.effects.light.LocalPaperLight
import app.civilight.pro.core.effects.light.PaperLight
import app.civilight.pro.core.effects.light.rememberPaperLight
import app.civilight.pro.core.model.LightColor
import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.Flusher
import app.civilight.pro.core.ui.HiddenSession
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalFlusher
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalProjectChrome
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.ProjectChrome
import app.civilight.pro.core.ui.Shell
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.impl.ImportSheet
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.weblink.rememberLinkDoor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 앱의 뿌리. 틀([Frame])에 사이드바 · 종이 · 떠 있는 웹 연결 막대를 놓고, 화면들이 부르는 것([Shell] · Navigator · 저장소)을 채운다.
 * 웹 버전의 뿌리도 이 파일을 그대로 쓴다. 안드로이드에만 있는 것(화면 가리기 · 파일 받기)은 `Platform…`으로 부른다.
 */
@Composable
fun CivilightRoot(
    container: AppContainer,
    playIntro: Boolean,
    pendingOpen: DocRef?,
    onOpenHandled: () -> Unit,
    pendingNote: String? = null,
    onNoteHandled: () -> Unit = {},
) {
    val settings by container.settings.settings.collectAsState()
    val themes by container.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { container.themes.byId(settings.themeId) }
    val copy = remember(settings.terminology) { AppCopy(settings.terminology) }
    val palette = when (settings.light) {
        LightColor.Book -> LightPalette.Book
        LightColor.Spectrum -> LightPalette.Spectrum
        LightColor.Off -> null
    }
    val font = when (settings.scriptFont) {
        ScriptFont.Default -> CvFontChoice.Default
        ScriptFont.Serif -> CvFontChoice.Serif
        ScriptFont.Device -> CvFontChoice.Device
    }
    CivilightTheme(tokens, isDark(settings.darkMode), font) {
        CompositionLocalProvider(LocalAppContainer provides container, LocalAppCopy provides copy, LocalLightPalette provides palette) {
            Box(Modifier.fillMaxSize().background(Cv.colors.bg)) {
                var introDone by rememberSaveable { mutableStateOf(!playIntro) }
                Places(container, pendingOpen, onOpenHandled, pendingNote, onNoteHandled)
                if (!introDone) BookSplash(onDone = { introDone = true })
            }
        }
    }
}

@Composable
private fun Places(container: AppContainer, pendingOpen: DocRef?, onOpenHandled: () -> Unit, pendingNote: String?, onNoteHandled: () -> Unit) {
    val stack = rememberPlaces()
    val nav = remember { StackNavigator(stack) }
    val session = remember { HiddenSession() }
    val flusher = remember { Flusher() }
    val light = rememberPaperLight()
    val drawer = rememberSideDrawer()
    val wide = Cv.frame.wide
    var peek by remember { mutableStateOf<NavKey?>(null) }
    val shell = remember { RootShell(nav, light, drawer) { peek = it } }
    shell.wide = wide
    shell.peek = peek

    val settings by container.settings.settings.collectAsState()
    val ready = rememberTrimmed(container, stack, session)
    val top = stack.last()
    val here = project(stack)
    val hidden = here != null && here in settings.hiddenProjects

    // 화면을 옮기면 사이드 보기는 닫힌다.
    LaunchedEffect(top) { peek = null }
    HiddenGuard(here.takeIf { hidden }, session, nav)
    SecureScreen(hidden || top == HiddenKey)
    Saving(container, flusher)

    val chrome = remember(wide) { ProjectChrome(wide) { drawer.open() } }
    val door = rememberLinkDoor()
    LightPlaces(light, top, here, linked = door.up)
    CompositionLocalProvider(
        LocalNavigator provides nav, LocalShell provides shell, LocalHiddenSession provides session, LocalFlusher provides flusher,
        LocalPaperLight provides light, LocalLinkDoor provides door, LocalDetailPane provides DetailPane, LocalProjectChrome provides chrome,
    ) {
        OverlayHost(
            Modifier
                // 만지거나 글을 쓸 때마다 「쓰는 중」(숨긴 프로젝트의 5분 잠금). 가로채지 않는다.
                .pointerInput(session) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); session.touch() } } }
                .onPreviewKeyEvent { e ->
                    session.touch()
                    // 자판을 이은 기기: Ctrl/⌘ + K 검색.
                    if (e.type == KeyEventType.KeyDown && (e.isCtrlPressed || e.isMetaPressed) && e.key == Key.K) {
                        if (nav.current !is SearchKey) nav.go(SearchKey(project(stack)))
                        true
                    } else false
                },
        ) {
            Frame(
                drawer, light, drag = canSwipe(top), floatRoom = door.room,
                side = { PeekSide(peek.takeIf { wide }, onOpen = { peek = null; nav.go(it) }, onClose = { peek = null }) { SideBar(stack, nav) { drawer.close() } } },
                float = { with(door) { Float() } },
            ) { if (ready) Screens(stack, nav) }
            PeekSheet(peek.takeIf { !wide }) { peek = null }
            SettingsWatch(container, nav)
            if (ready) {
                // 밖에서 연 .cvlt 파일. 무엇이 들어오는지 보여 주고 묻는다. 쓰던 화면은 그대로 둔다.
                ImportSheet(pendingOpen, onDone = { id -> onOpenHandled(); if (id != null) shell.openProject(id) })
                // 공유하기로 받은 메모: 쓰던 화면 위에 연다(뒤로 가면 하던 자리로).
                LaunchedEffect(pendingNote) {
                    val id = pendingNote ?: return@LaunchedEffect
                    flusher.flush()
                    nav.go(NoteKey(id, focusEnd = true))
                    onNoteHandled()
                }
            }
        }
    }
}

@androidx.compose.runtime.Stable
private class RootShell(private val nav: StackNavigator, private val light: PaperLight, private val drawer: SideDrawer, private val onPeek: (NavKey?) -> Unit) : Shell {
    override var wide by mutableStateOf(false)
    override var peek by mutableStateOf<NavKey?>(null)
    override fun openSidebar() = drawer.open()
    override fun openProject(projectId: String, x: Float) {
        if (nav.current == HomeKey) light.enter(x)
        nav.switchTo(OverviewKey(projectId))
    }
    override fun peek(key: NavKey?) = onPeek(key)
    override fun openTarget(target: RestoreTarget) {
        val p = target.projectId
        val chapter = target.chapterId; val page = target.pageId; val map = target.mapId
        val notes = p == ProjectRepository.NOTES_ID
        when {
            notes && map != null -> nav.go(NoteMapKey(map))
            notes && page != null -> nav.go(NoteKey(page))
            chapter != null -> nav.go(ChapterKey(p, chapter, target.blockId))
            page != null -> nav.go(PageKey(p, page))
            else -> openProject(p, 0.5f)
        }
    }
}

/**
 * 되살린 자리 가운데 없어졌거나 숨긴 프로젝트가 있으면 그 앞에서 자른다(숨긴 것은 앱을 다시 켜면 늘 잠겨 있다).
 * 프로젝트 목록을 읽기 전에는 false — 그동안은 빈 종이.
 */
@Composable
private fun rememberTrimmed(container: AppContainer, stack: MutableList<NavKey>, session: HiddenSession): Boolean {
    var done by remember { mutableStateOf(stack.none { it is ProjectKey }) }
    if (!done) LaunchedEffect(Unit) {
        container.projects.loaded.first { it }
        val alive = container.projects.projects.value.mapTo(HashSet()) { it.id }
        val hidden = container.settings.settings.value.hiddenProjects
        val cut = stack.indexOfFirst { it is ProjectKey && (it.projectId !in alive || (it.projectId in hidden && !session.unlocked)) }
        if (cut > 0) while (stack.size > cut) stack.removeAt(stack.lastIndex)
        done = true
    }
    return done
}

/** 메인 홈의 빛: 홈에서만 켜지고, 프로젝트에서 돌아오면 온 길로 내려온다. 웹 연결의 판 · 막대([linked])가 떠 있으면 꺼진다 — 빛은 한 화면에 하나. */
@Composable
private fun LightPlaces(light: PaperLight, top: NavKey, project: String?, linked: Boolean) {
    var from by remember { mutableStateOf(project) }
    LaunchedEffect(top, project, linked) {
        if (top == HomeKey && from != null) light.back()
        light.home = top == HomeKey && !linked
        from = project
    }
}

/** 숨긴 프로젝트: 5분 동안 쓰지 않으면 잠그고, 잠기면 숨긴 프로젝트 화면으로 돌아가 다시 인증한다. */
@Composable
private fun HiddenGuard(project: String?, session: HiddenSession, nav: StackNavigator) {
    LaunchedEffect(project, session.unlocked) { if (project != null && !session.unlocked) { nav.toHome(); nav.go(HiddenKey) } }
    LaunchedEffect(session.unlocked) {
        while (session.unlocked) {
            delay(5_000)
            if (session.expired()) session.lock()
        }
    }
    // 화면 자판의 입력은 손가락 이벤트가 아니므로 저장되는 것도 「쓰는 중」으로 센다.
    if (project != null) {
        val store = rememberProjectStore(project)
        LaunchedEffect(store) { store.meta.collect { session.touch() } }
    }
}

/** 설정 파일에 생긴 일: 잃어버려 모두 숨긴 채로 켰을 때 한 번, 바꾼 것을 적지 못했을 때마다 알린다. */
@Composable
private fun SettingsWatch(container: AppContainer, nav: StackNavigator) {
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    var told by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (told || !container.settings.settingsLost) return@LaunchedEffect
        container.projects.loaded.first { it }
        told = true
        confirm.ask("설정 초기화됨", "설정 파일이 손상되어 숨김 여부를 알 수 없음 · 모든 프로젝트를 숨긴 채로 시작 · 작품은 그대로", "숨긴 프로젝트", cancel = "닫기") { nav.go(HiddenKey) }
    }
    val failed by container.settings.saveFailed.collectAsState()
    LaunchedEffect(failed) { if (failed) notice.show("설정 저장 안 됨 · 저장 공간 확인", "다시 저장") { container.settings.retrySave() } }
}

/**
 * 쓰던 글을 잃지 않게: 앱이 뒤로 갈 때, 그리고 웹 편집이 시작되고 끝나는 순간에 저장소로 넘긴다.
 * 웹 편집의 잠금은 넘긴 뒤에 건다. 화면은 다시 만들지 않으므로 스크롤 · 펼친 서랍 · 커서가 남는다.
 */
@Composable
private fun Saving(container: AppContainer, flusher: Flusher) {
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flusher.flush(); container.scope.launch { container.session.flush() } }
    val wanted by container.webEdit.wanted.collectAsState()
    LaunchedEffect(wanted) {
        if (container.webEdit.active.value != wanted) { flusher.flush(); container.webEdit.settle() }
    }
}
