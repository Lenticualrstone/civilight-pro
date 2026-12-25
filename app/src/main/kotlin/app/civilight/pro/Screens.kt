package app.civilight.pro

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.NavigationBackHandler
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.effects.light.LocalPaperLight
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.ui.LocalArrival
import app.civilight.pro.core.ui.LocalPeel
import app.civilight.pro.core.ui.LocalShared
import app.civilight.pro.core.ui.Peel
import app.civilight.pro.core.ui.rises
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
import kotlin.math.tanh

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

/**
 * 화면을 바꾸는 법: 앞 화면이 다 빠진 뒤 새 화면. 이어지는 것은 `Modifier.shared`가, 본문이 살짝 올라오는 것은 [Page]가 맡는다.
 * 동작 줄이기에서는 짧은 투명도만.
 */
private fun change(reduced: Boolean): ContentTransform = ContentTransform(
    targetContentEnter = if (reduced) fadeIn(tween(CvMotion.OUT)) else fadeIn(tween(IN, delayMillis = LATE, easing = LinearEasing)),
    initialContentExit = if (reduced) fadeOut(tween(CvMotion.OUT)) else fadeOut(tween(90, easing = LinearEasing)),
    sizeTransform = null,
)

private const val IN = 150
private const val LATE = 80

/** 손가락으로 미는 뒤로 가기: 두 화면이 끝까지 다 보이고, 작아지고 옅어지는 것은 [Page]가 그린다. */
private fun peeling(reduced: Boolean): ContentTransform =
    if (reduced) change(true) else ContentTransform(EnterTransition.None, fadeOut(tween(Peel.TIME, easing = { if (it < 1f) 0f else 1f })), sizeTransform = null)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Screens(stack: List<NavKey>, nav: Navigator) {
    val reduced = Cv.reducedMotion
    val light = LocalPaperLight.current
    val pull = remember { Pull() }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalShared provides this, LocalPeel provides pull.peel) {
            val saved = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
            val page = remember(pull) { NavEntryDecorator<NavKey>(decorate = { entry -> Page(pull) { entry.Content() } }) }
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
            val scenes = rememberSceneState(entries, listOf(SinglePaneSceneStrategy()), onBack = { nav.back() })
            val gesture = rememberNavigationEventState(scenes)
            // 메인 홈으로 돌아가는 중이면 빛도 민 만큼 내려온다.
            val lit = stack.getOrNull(stack.lastIndex - 1) == HomeKey && project(stack) != null
            NavigationBackHandler(scenes, gesture, onBackCancelled = { if (lit) light?.stay() }, onBackCompleted = { nav.back() })
            // 밀기 시작과 끝만 화면을 다시 짠다. 미는 동안의 값은 그리는 단계에서만 바뀐다.
            val moving by remember(gesture) { derivedStateOf { (gesture.transitionState as? NavigationEventTransitionState.InProgress)?.direction == NavigationEventTransitionState.TRANSITIONING_BACK } }
            pull.hold(moving, reduced)
            LaunchedEffect(gesture, moving, lit) {
                // 미는 도중에 화면이 바뀌어 끝을 듣지 못했어도 빛이 매달려 있지 않게. 밀지 않았으면 아무 일도 없다.
                if (!moving) light?.stay()
                if (moving) snapshotFlow { (gesture.transitionState as? NavigationEventTransitionState.InProgress)?.latestEvent }.collect { e ->
                    if (e == null) return@collect
                    pull.follow(e)
                    if (lit) light?.pull(shrink(e.progress))
                }
            }
            NavDisplay(
                scenes, gesture, Modifier.fillMaxSize(),
                transitionSpec = { change(reduced) },
                popTransitionSpec = { change(reduced) },
                predictivePopTransitionSpec = { peeling(reduced) },
            )
        }
    }
}

/** 민 만큼([at] 0–1) 종이가 작아지는 정도 0–1: 처음에 빠르고 갈수록 뻑뻑하다. 화면 폭의 0.6에서 다 작아진다. */
private fun shrink(at: Float): Float { val r = (at / 0.6f).coerceIn(0f, 1f); return 1 - (1 - r) * (1 - r) }

/** 미는 손가락과 그 뒤의 이어짐([Peel]). */
@Stable
private class Pull {
    val peel = Peel()
    /** 미는 쪽: 왼쪽 끝에서면 1, 오른쪽 끝에서면 -1. */
    var side = 1f; private set
    /** 시작한 높이에서 벗어난 만큼(px). 놓은 뒤에도 남는다. */
    var dy by mutableFloatStateOf(0f); private set
    private var y0 = Float.NaN
    private var held = false
    private var pages = 0

    /** 화면을 짜는 동안, [NavDisplay]보다 먼저. */
    fun hold(now: Boolean, reduced: Boolean) {
        if (now == held) return
        held = now
        if (now) { y0 = Float.NaN; dy = 0f; if (!reduced) peel.on = true }
        // 뒤 화면이 나오기도 전에 놓았으면 이을 것이 없다.
        else if (pages <= 1) peel.on = false
    }

    fun follow(e: NavigationEvent) {
        if (y0.isNaN()) { y0 = e.touchY; side = if (e.swipeEdge == NavigationEvent.EDGE_RIGHT) -1f else 1f }
        // 버튼으로 부른 뒤로 가기에는 손가락의 자리가 없다.
        val moved = e.touchY - y0
        if (moved.isFinite()) dy = moved
    }

    fun shown() { pages++ }
    /** 겹쳐 있던 화면이 하나 사라졌다: 하나만 남았으면 다 옮긴 것이다. */
    fun gone() { pages--; if (pages <= 1 && !held) peel.on = false }
}

/**
 * 잇달아 두 번 누르기를 막는다: 떠나는 화면([leaving])은 손을 받지 않고, 막 들어오는 화면([coming])은 다 보일 때까지 누름만 버린다
 * (목록을 두 번 두드리다 열린 화면의 같은 자리까지 눌리는 일). 들어오는 화면도 밀어 넘기기는 바로 된다.
 */
private fun Modifier.once(leaving: () -> Boolean, coming: () -> Boolean): Modifier = pointerInput(Unit) {
    // 들어오는 동안 닿은 손가락. 늦게 떼어도 누름이 아니다.
    val early = HashSet<PointerId>()
    awaitPointerEventScope {
        while (true) for (c in awaitPointerEvent(PointerEventPass.Initial).changes) {
            if (c.changedToDownIgnoreConsumed() && coming()) early += c.id
            val drop = !c.pressed && early.remove(c.id)
            if (leaving() || drop) c.consume()
        }
    }
}

/**
 * 화면 한 장. 여느 때에는 본문이 살짝 아래에서 올라오고, 손가락으로 뒤로 밀면 앞 화면이 둥근 종이로 작아지며 뒤 화면이 비친다.
 * 값은 모두 그리는 단계에서만 읽는다.
 */
@Composable
private fun Page(pull: Pull, content: @Composable () -> Unit) {
    DisposableEffect(pull) { pull.shown(); onDispose { pull.gone() } }
    // 앱을 켠 채로 동작 줄이기를 바꿔도 화면을 다시 만들지 않게, 속은 한 자리에서만 부른다.
    val calm = Cv.reducedMotion
    val peel = pull.peel.on && !calm
    val transition = LocalNavAnimatedContentScope.current.transition
    // -1 = 들어오기 전, 0 = 보임, 1 = 나간 뒤.
    val at = transition.animateFloat({ if (calm) tween(CvMotion.OUT) else if (peel) tween(Peel.TIME, easing = LinearEasing) else tween(IN, LATE, LinearOutSlowInEasing) }, label = "화면") {
        when (it) { EnterExitState.PreEnter -> -1f; EnterExitState.Visible -> 0f; EnterExitState.PostExit -> 1f }
    }
    val arrival = remember(at, pull, calm) { derivedStateOf { if (pull.peel.on || calm) 0f else (-at.value).coerceIn(0f, 1f) } }
    val c = Cv.colors
    val dark = c.dark
    CompositionLocalProvider(LocalArrival provides arrival) {
        Box(
            Modifier.fillMaxSize().once({ transition.targetState != EnterExitState.Visible }, { at.value < 0f }).then(
                if (calm) Modifier
                else if (!peel) Modifier.rises(arrival)
                else Modifier.graphicsLayer {
                    val f = at.value
                    if (f <= 0f) return@graphicsLayer
                    val e = shrink(f)
                    scaleX = 1 - 0.1f * e; scaleY = scaleX
                    translationX = pull.side * 16.dp.toPx() * e
                    translationY = 28.dp.toPx() * tanh(pull.dy / 160.dp.toPx()) * e
                    alpha = 1 - Peel.smooth(0.42f, 0.75f, f)
                    shape = RoundedCornerShape(28.dp * (e * 6).coerceAtMost(1f)); clip = true
                    if (!dark) shadowElevation = 16.dp.toPx() * e
                }.drawWithContent {
                    val f = at.value
                    if (f > 0f) drawRect(c.bg)
                    drawContent()
                    if (f > 0f) {
                        val w = 1.dp.toPx(); val r = CornerRadius(28.dp.toPx() * (shrink(f) * 6).coerceAtMost(1f))
                        drawRoundRect(if (dark) Color.White.copy(alpha = 0.25f) else c.line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), r, style = Stroke(w))
                    } else if (f < 0f) drawRect(Color.Black, alpha = 0.2f * shrink(1 + f) * (1 - Peel.smooth(0.42f, 0.75f, 1 + f)))
                },
            ),
        ) { content() }
    }
}
