package app.civilight.pro

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.NavigationBackHandler
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.home.impl.ArchiveScreen
import app.civilight.pro.feature.home.impl.HiddenScreen
import app.civilight.pro.feature.home.impl.HomeScreen
import app.civilight.pro.feature.home.impl.LibraryScreen
import app.civilight.pro.feature.home.impl.NotesScreen
import app.civilight.pro.feature.home.impl.OverviewScreen
import app.civilight.pro.feature.home.impl.ProjectSettingsScreen
import app.civilight.pro.feature.home.impl.SearchScreen
import app.civilight.pro.feature.home.impl.TrashScreen
import app.civilight.pro.feature.home.impl.UnreadScreen
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.mindmap.impl.NodesScreen
import app.civilight.pro.feature.mindmap.impl.NoteMapScreen
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.scenario.impl.ChapterScreen
import app.civilight.pro.feature.scenario.impl.ManuscriptScreen
import app.civilight.pro.feature.settings.api.AboutKey
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.FontKey
import app.civilight.pro.feature.settings.api.LicenseKey
import app.civilight.pro.feature.settings.api.LinkSettingsKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.api.TermsKey
import app.civilight.pro.feature.settings.api.ThemeKey
import app.civilight.pro.feature.settings.impl.AboutScreen
import app.civilight.pro.feature.settings.impl.AppIconScreen
import app.civilight.pro.feature.settings.impl.FontScreen
import app.civilight.pro.feature.settings.impl.LicenseScreen
import app.civilight.pro.feature.settings.impl.LinkSettingsScreen
import app.civilight.pro.feature.settings.impl.SettingsScreen
import app.civilight.pro.feature.settings.impl.TermsScreen
import app.civilight.pro.feature.settings.impl.ThemeScreen
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import app.civilight.pro.feature.wiki.impl.NoteScreen
import app.civilight.pro.feature.wiki.impl.PagePeek
import app.civilight.pro.feature.wiki.impl.PageScreen
import app.civilight.pro.feature.wiki.impl.WikiScreen
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** 설정 갈래의 화면인지(사이드바에서 「설정」을 고른 채로). */
internal fun isSettings(key: NavKey): Boolean = key == SettingsKey || key == ThemeKey || key == FontKey || key == AppIconKey || key == TermsKey || key == LinkSettingsKey || key == AboutKey || key == LicenseKey || key is TrashKey

/** 접은 화면에서 종이를 옆으로 쓸어 사이드바를 열 수 있는 첫 화면. 관계도는 끌기와 겹치므로 ≡로만. */
internal fun canSwipe(key: NavKey): Boolean = when (key) {
    HomeKey, LibraryKey, HiddenKey, NotesKey, SettingsKey, is OverviewKey, is ManuscriptKey -> true
    is WikiKey -> key.categoryId == null
    else -> false
}

/** 목록-상세의 오른쪽 칸. 기능 모듈끼리 impl을 부르지 않게 앱이 이어 준다. */
internal val DetailPane: @Composable (NavKey) -> Unit = { key ->
    when (key) {
        is PageKey -> PageScreen(key)
        is NoteKey -> NoteScreen(key)
        is NoteMapKey -> NoteMapScreen(key)
        // 펼친 설정의 옆 칸.
        is TrashKey -> TrashScreen(key)
        else -> Unit
    }
}

/** 사이드 보기의 속(읽기만). */
@Composable
internal fun PeekContent(key: NavKey) {
    if (key is PageKey) PagePeek(key)
}

/** 앞으로 갈 때: 새 화면이 제자리에서 짧게 나타난다. 서랍에서 고른 것은 서랍 밑에서 바로 바뀐다. 앞 화면은 [Page]가 바로 거둔다. */
private fun forward() = ContentTransform(fadeIn(tween(FADE)), ExitTransition.None, sizeTransform = null)

/** 뒤로 갈 때: 아무 움직임도 없이 바로 앞 화면이다. */
private fun backward() = ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

private const val FADE = 80
/** 막 들어온 화면이 누름을 받지 않는 동안(두 번 두드린 둘째 손가락이 새 화면을 누르지 않게). */
private val GUARD = 230.milliseconds

@Composable
internal fun Screens(stack: List<NavKey>, nav: Navigator, covered: () -> Boolean = { false }) {
    val way = remember { Way() }
    // [NavDisplay]보다 먼저, 화면을 짜는 동안.
    way.turn(stack.toList()) { Snapshot.withoutReadObservation(covered) }
    val saved = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val page = remember(way) { NavEntryDecorator<NavKey>(decorate = { entry -> Page(way, entry.contentKey) { entry.Content() } }) }
    val screens = remember { entryProvider<NavKey> {
        entry<HomeKey> { HomeScreen() }
        entry<LibraryKey> { LibraryScreen() }
        entry<SearchKey> { SearchScreen(it) }
        entry<HiddenKey> { HiddenScreen() }
        entry<TrashKey> { TrashScreen(it) }
        entry<OverviewKey> { OverviewScreen(it) }
        entry<ProjectSettingsKey> { ProjectSettingsScreen(it) }
        entry<ArchiveKey> { ArchiveScreen(it) }
        entry<UnreadKey> { UnreadScreen(it) }
        entry<ManuscriptKey> { ManuscriptScreen(it) }
        entry<ChapterKey> { ChapterScreen(it) }
        entry<NodesKey> { NodesScreen(it) }
        entry<WikiKey> { WikiScreen(it) }
        entry<PageKey> { PageScreen(it) }
        entry<NotesKey> { NotesScreen() }
        entry<NoteKey> { NoteScreen(it) }
        entry<NoteMapKey> { NoteMapScreen(it) }
        entry<SettingsKey> { SettingsScreen() }
        entry<AppIconKey> { AppIconScreen() }
        entry<TermsKey> { TermsScreen() }
        entry<ThemeKey> { ThemeScreen() }
        entry<FontKey> { FontScreen() }
        entry<LinkSettingsKey> { LinkSettingsScreen() }
        entry<AboutKey> { AboutScreen() }
        entry<LicenseKey> { LicenseScreen() }
    } }
    val entries = rememberDecoratedNavEntries(stack, remember(saved, page) { listOf(saved, page) }, screens)
    way.top = entries.last().contentKey
    val scenes = rememberSceneState(entries, listOf(SinglePaneSceneStrategy()), onBack = { nav.back() })
    val gesture = rememberNavigationEventState(scenes)
    NavigationBackHandler(scenes, gesture, onBackCancelled = {}, onBackCompleted = { nav.back() })
    // 미는 동안에는 화면을 움직이지 않는다: 손짓이 닿지 않는 상태를 넘겨, 놓은 뒤 바뀐 차례만 그리게 한다.
    val still = rememberNavigationEventState(scenes)
    NavDisplay(
        scenes, still, Modifier.fillMaxSize(),
        transitionSpec = { if (way.still) backward() else forward() }, popTransitionSpec = { if (way.still) backward() else forward() }, predictivePopTransitionSpec = { backward() },
    )
}

/** 화면이 바뀌는 길. [back] = 방금 바뀐 것이 뒤로 간 것인지: 쌓인 화면이 위에서부터 걷히기만 했다. */
internal class Way {
    var back = false; private set
    /** 맨 위에 쌓인 화면의 표. 전환이 어디까지 왔든 이 화면만 보이고 이 화면만 손을 받는다. */
    var top by mutableStateOf<Any?>(null)
    /** 짜여 있는 화면들. */
    private val live = mutableStateSetOf<Any>()

    /** [key]의 화면을 놓을지. 맨 위의 화면이 아직 짜이지 않았으면 보던 것을 그대로 둔다(빈 종이가 보이지 않게). */
    fun shows(key: Any): Boolean = key == top || top !in live
    fun enter(key: Any) { live += key }
    fun leave(key: Any) { live -= key }

    private var last: List<NavKey> = emptyList()

    /** 움직임 없이 바꿀지: 뒤로 갔거나, 서랍이 덮고 있다(서랍이 닫히며 드러나는 것 하나면 된다). */
    var still = false; private set

    fun turn(now: List<NavKey>, covered: () -> Boolean = { false }) {
        if (now == last) return
        back = now.size < last.size && last.subList(0, now.size) == now
        still = back || covered()
        last = now
    }
}

/**
 * 잇달아 두 번 누르기를 막는다: 떠나는 화면([leaving])은 손을 받지 않고, 막 들어온 화면([coming])은 잠깐 누름만 버린다
 * (목록을 두 번 두드리다 열린 화면의 같은 자리까지 눌리는 일). 들어온 화면도 밀어 넘기기는 바로 된다.
 */
private fun Modifier.once(leaving: () -> Boolean, coming: () -> Boolean): Modifier = pointerInput(Unit) {
    // 그 잠깐 사이에 닿은 손가락. 늦게 떼어도 누름이 아니다.
    val early = HashSet<PointerId>()
    awaitPointerEventScope {
        while (true) for (c in awaitPointerEvent(PointerEventPass.Initial).changes) {
            if (c.changedToDownIgnoreConsumed() && coming()) early += c.id
            val drop = !c.pressed && early.remove(c.id)
            if (leaving() || drop) c.consume()
        }
    }
}

/** 화면 한 장. 떠나는 화면은 바로 놓이지 않게 된다. 전환의 상태로 정하지 않는다 — 나타나는 도중에 되돌아가면 전환은 거꾸로 감기만 해서, 앞 화면이 그만큼 늦게 보인다. */
@Composable
private fun Page(way: Way, key: Any, content: @Composable () -> Unit) {
    DisposableEffect(way, key) { way.enter(key); onDispose { way.leave(key) } }
    val here = way.top == key
    // 되돌아온 화면은 첫 누름부터 바로 받는다.
    val since = remember(here) { if (way.back) null else TimeSource.Monotonic.markNow() }
    val now by rememberUpdatedState(since)
    Box(
        Modifier.fillMaxSize().once({ way.top != key }, { now?.let { it.elapsedNow() < GUARD } == true })
            .layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { if (way.shows(key)) p.place(0, 0) } },
    ) { content() }
}
