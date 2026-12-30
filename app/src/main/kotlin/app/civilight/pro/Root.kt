package app.civilight.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import app.civilight.pro.core.brand.BookSplash
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChangeover
import app.civilight.pro.core.designsystem.CvFontChoice
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.OverlayHost
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.designsystem.rememberBackPress
import app.civilight.pro.core.effects.light.LightPalette
import app.civilight.pro.core.effects.light.LocalLightPalette
import app.civilight.pro.core.effects.light.LocalPaperLight
import app.civilight.pro.core.effects.light.rememberPaperLight
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.LightColor
import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.DropSeats
import app.civilight.pro.core.ui.Flusher
import app.civilight.pro.core.ui.HiddenSession
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalDropSeats
import app.civilight.pro.core.ui.LocalFindDoor
import app.civilight.pro.core.ui.LocalFlusher
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.Shell
import app.civilight.pro.core.ui.isHeld
import app.civilight.pro.core.ui.rememberNewPage
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.impl.ImportSheet
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import app.civilight.pro.weblink.rememberLinkDoor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    CvChangeover(Look(tokens, isDark(settings.darkMode), font, palette)) { look ->
        CivilightTheme(look.tokens, look.dark, look.font) {
            CompositionLocalProvider(LocalAppContainer provides container, LocalAppCopy provides copy, LocalLightPalette provides look.light) {
                Box(Modifier.fillMaxSize().background(Cv.colors.bg)) {
                    var introDone by rememberSaveable { mutableStateOf(!playIntro) }
                    Places(container, pendingOpen, onOpenHandled, pendingNote, onNoteHandled, intro = !introDone) { introDone = true }
                }
            }
        }
    }
}

/** 화면 전체의 모양. 하나라도 바뀌면 앞 모습이 옅어지며 바뀐다. */
private data class Look(val tokens: ThemeTokens, val dark: Boolean, val font: CvFontChoice, val light: LightPalette?)

@Composable
private fun Places(container: AppContainer, pendingOpen: DocRef?, onOpenHandled: () -> Unit, pendingNote: String?, onNoteHandled: () -> Unit, intro: Boolean, onIntroDone: () -> Unit) {
    val stack = rememberPlaces { container.session.place }
    val nav = remember { StackNavigator(stack) }
    // 새로 켜면 늘 잠겨 있다. 화면 · 사이드바 · 저장소가 숨긴 프로젝트를 만지기 전에 그 자리부터 끊는다.
    val session = remember {
        val hidden = if (container.settings.settingsLost) null else container.settings.settings.value.hiddenProjects.toSet()
        stack.cut(unlocked(stack, hidden))
        HiddenSession()
    }
    val flusher = remember { Flusher() }
    val light = rememberPaperLight()
    val drawer = rememberSideDrawer()
    val wide = Cv.frame.wide
    var peek by remember { mutableStateOf<NavKey?>(null) }
    val shell = remember { RootShell(nav, drawer, { container.settings.update { it.copy(sideShut = false) } }) { peek = it } }
    shell.wide = wide
    shell.peek = peek

    val settings by container.settings.settings.collectAsState()
    // 사이드 보기는 사이드바의 칸에서 열린다. 접어 두었어도 보는 동안에는 그 칸이 나오고, 닫으면 다시 접힌다.
    shell.shut = wide && settings.sideShut && peek == null
    val ready = rememberTrimmed(container, stack, session)
    val top = stack.last()
    val here = project(stack)
    shell.project = here
    val hidden = here != null && here in settings.hiddenProjects

    // 화면을 옮기면 사이드 보기는 닫힌다.
    LaunchedEffect(top) { peek = null }
    HiddenGuard(here.takeIf { hidden }, here, session, nav)
    SecureScreen(hidden || top == HiddenKey)
    Saving(container, flusher)
    // 다음에 켤 때 돌아올 자리. 되살린 것을 거른 뒤부터 적는다.
    if (ready) LaunchedEffect(stack) { snapshotFlow { placeText(stack) }.collect { container.session.place = it } }

    val door = rememberLinkDoor()
    val hot = remember { HotKeys() }
    // 메인 홈의 빛은 홈에서만. 웹 연결의 판 · 막대가 떠 있으면 꺼진다 — 빛은 한 화면에 하나.
    LaunchedEffect(top == HomeKey, door.up) { light.covered = door.up; light.home = top == HomeKey }
    CompositionLocalProvider(
        LocalNavigator provides nav, LocalShell provides shell, LocalHiddenSession provides session, LocalFlusher provides flusher,
        LocalPaperLight provides light, LocalLinkDoor provides door, LocalDetailPane provides DetailPane,
        LocalDropSeats provides remember { DropSeats() },
    ) {
        OverlayHost(
            Modifier
                // 만지거나 글을 쓸 때마다 「쓰는 중」(숨긴 프로젝트의 5분 잠금). 가로채지 않는다.
                .pointerInput(session) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); session.touch() } } }
                .onPreviewKeyEvent { e ->
                    session.touch()
                    // 자판을 이은 기기: Ctrl/⌘ + K 찾기(없는 화면에서는 검색) · N 새 페이지 · [ 뒤로 · \\ 사이드바. 목록은 기기의 단축키 도우미에도 낸다([MainActivity]).
                    if (e.type != KeyEventType.KeyDown || e.isHeld() || !(e.isCtrlPressed || e.isMetaPressed)) false
                    else when (e.key) {
                        // 메뉴나 시트가 떠 있으면 그것이 먼저다.
                        Key.K -> { hot.find?.invoke(); true }
                        Key.N -> { hot.newPage?.invoke(); true }
                        Key.LeftBracket -> { hot.back?.invoke(); true }
                        Key.Backslash -> {
                            if (!hot.free) Unit
                            else if (!wide) { if (drawer.opened) drawer.close() else drawer.open() }
                            // 사이드 보기가 떠 있으면 먼저 그것을 닫는다.
                            else if (peek != null) peek = null
                            else container.settings.update { it.copy(sideShut = !it.sideShut) }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            Hot(container, stack, nav, hot, ready)
            val doors = here?.let { key(it) { rememberSideDoors(it, nav) { drawer.close() } } }
            Frame(
                drawer, light, drag = canSwipe(top), shut = shell.shut, floatRoom = door.room,
                side = { PeekSide(peek.takeIf { wide }, onOpen = { peek = null; nav.go(it) }, onClose = { peek = null }) { SideBar(stack, nav, doors) { drawer.close() } } },
                float = { with(door) { Float() } },
            ) { if (ready) Screens(stack, nav) { drawer.at.value > 0f } }
            PeekSheet(peek.takeIf { !wide }) { peek = null }
            SettingsWatch(container, nav)
            if (ready) {
                // 밖에서 연 .cvlt 파일. 무엇이 들어오는지 보여 주고 묻는다. 쓰던 화면은 그대로 둔다.
                ImportSheet(pendingOpen, onDone = { onOpenHandled() })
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
    if (intro) BookSplash(onIntroDone)
}

/** 단축키가 부르는 일. 할 수 없을 때는 null. */
private class HotKeys { var free = false; var find: (() -> Unit)? = null; var newPage: (() -> Unit)? = null; var back: (() -> Unit)? = null }

@Composable
private fun Hot(container: AppContainer, stack: List<NavKey>, nav: StackNavigator, hot: HotKeys, ready: Boolean) {
    val overlay = LocalOverlay.current
    val press = rememberBackPress()
    val door = rememberNewPage(container) { p -> nav.go(if (p.isChapter) ChapterKey(p.projectId, p.id) else PageKey(p.projectId, p.id)) }
    val find = LocalFindDoor.current
    SideEffect {
        val free = ready && !overlay.open
        hot.free = free
        hot.find = if (free) ({ find.open?.let { it() } ?: run { if (nav.current !is SearchKey) nav.go(SearchKey(project(stack))) } }) else null
        hot.newPage = if (free) ({ door.open(project(stack)) }) else null
        hot.back = if (ready) press else null
    }
}

@androidx.compose.runtime.Stable
private class RootShell(private val nav: StackNavigator, private val drawer: SideDrawer, private val onUnfold: () -> Unit, private val onPeek: (NavKey?) -> Unit) : Shell {
    override var wide by mutableStateOf(false)
    override var shut by mutableStateOf(false)
    override var peek by mutableStateOf<NavKey?>(null)
    override var project by mutableStateOf<String?>(null)
    override fun openSidebar() = if (wide) onUnfold() else drawer.open()
    override fun openProject(projectId: String) = nav.switchTo(OverviewKey(projectId))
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
            else -> openProject(p)
        }
    }
}

/**
 * 되살린 자리를 거른다: 없어졌거나 숨긴 프로젝트(앱을 다시 켜면 늘 잠겨 있다), 지운 장 · 페이지 · 메모가 있으면 그 앞에서 자른다.
 * 다 거르기 전에는 false — 그동안은 빈 종이. 잠긴 프로젝트의 저장소는 열어 보지도 않는다.
 */
@Composable
private fun rememberTrimmed(container: AppContainer, stack: MutableList<NavKey>, session: HiddenSession): Boolean {
    var done by remember { mutableStateOf(stack.size <= 1) }
    if (!done) LaunchedEffect(Unit) {
        val projects = container.projects
        projects.loaded.first { it }
        stack.cut(openable(stack, projects.projects.value.mapTo(HashSet()) { it.id }, if (session.unlocked) emptySet() else container.settings.settings.value.hiddenProjects.toSet()))
        stack.cut(living(stack.toList()) { key ->
            when (key) {
                is ChapterKey -> projects.has(key.projectId) { it.chapter(key.chapterId) }
                is PageKey -> projects.has(key.projectId) { it.page(key.pageId) }
                // 지운 종류의 목록은 위키의 첫 화면으로. 타임라인은 종류가 없어도 있다.
                is WikiKey -> key.categoryId == null || key.categoryId == Category.Event || projects.has(key.projectId) { s -> s.meta.value?.categories?.firstOrNull { it.id == key.categoryId } }
                is NoteKey -> projects.has(ProjectRepository.NOTES_ID) { it.page(key.noteId) }
                is NoteMapKey -> projects.has(ProjectRepository.NOTES_ID) { it.namedMap(key.mapId) }
                else -> true
            }
        })
        done = true
    }
    return done
}

/** 저장소를 다 읽은 뒤 [find]가 있는지. 5초 안에 읽지 못하면 없는 것으로 친다 — 읽지 못하는 프로젝트 때문에 빈 종이에 머물지 않게. */
private suspend fun ProjectRepository.has(id: String, find: (ProjectStore) -> Any?): Boolean =
    withTimeoutOrNull(5_000) { open(id).let { s -> s.loaded.first { it }; find(s) != null } } ?: false

private fun MutableList<NavKey>.cut(count: Int) { while (size > count) removeAt(lastIndex) }

/** 숨긴 프로젝트: 5분 동안 쓰지 않으면 잠그고, 잠기면 숨긴 프로젝트 화면으로 돌아가 다시 인증한다. */
@Composable
private fun HiddenGuard(project: String?, here: String?, session: HiddenSession, nav: StackNavigator) {
    val shut = project != null && !session.opens(project)
    LaunchedEffect(project, shut) { if (shut) { nav.toHome(); nav.go(HiddenKey) } }
    LaunchedEffect(here) { session.at(here) }
    LaunchedEffect(session.awake) {
        while (session.awake) {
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
