package app.civilight.pro.feature.home.impl

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.safeGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.MenuButton
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.effects.backdrop.FrostStrength
import app.civilight.pro.core.effects.backdrop.frostSource
import app.civilight.pro.core.effects.backdrop.frostedPanel
import app.civilight.pro.core.effects.backdrop.rememberFrostCapture
import app.civilight.pro.core.effects.card.rememberDevelopFrameState
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.lerp
import app.civilight.pro.core.effects.hourglass.rememberHourglassStageState
import app.civilight.pro.core.effects.input.rememberDeviceTilt
import app.civilight.pro.core.effects.rememberReducedMotion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.navigation3.runtime.NavKey
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import app.civilight.pro.core.effects.melt.HomeOpenMelt
import app.civilight.pro.core.effects.melt.HomeOpenMeltState
import app.civilight.pro.core.effects.melt.HomeOpenSnapshot
import app.civilight.pro.core.effects.melt.HomeStageView
import app.civilight.pro.core.effects.melt.HomeStage as MeltHomeStage
import app.civilight.pro.core.effects.melt.rememberHomeOpenMeltState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.model.BackdropMode
import app.civilight.pro.core.model.FrostLevel
import app.civilight.pro.core.model.HomeLayout
import app.civilight.pro.core.model.HomeView
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalProjectChrome
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.rememberProjectImage
import app.civilight.pro.core.ui.ro
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import app.civilight.pro.core.effects.backdrop.BackdropMode as StageBackdrop
import app.civilight.pro.core.effects.hourglass.HourglassColors as StageColors

/*
 * 홈(탐정 시안 홈 · README 5-6 · 5-7, design/detective-motion/gen/home.py): 앱 첫 화면.
 * - 화면 끝까지 먹 무대(라이트 테마에서도 먹 — 규칙 예외), 시스템 바 투명 · 밝은 아이콘. 글자 · 단추는 safeContent, 넘기기는 safeGestures 안쪽.
 * - 무대는 하나만 두고 움직이지 않는다. 넘기는 실수 위치로 빛 색(네 칸) · 이름 · 소개 · 메타만 섞인다(G25).
 * - 끝 칸 = 빛 꺼진 회색 모래시계 + 「+」 = 새 프로젝트. 즐겨찾기가 없으면 끝 칸만 + 「홈이 비어 있어요」.
 * - 누르면 살짝 반응만(모래시계 340ms · 현상 액자 320ms), 길게 누르면(500ms) 홈 정리. 「열기」는 늘 개요.
 */

/** 무대 위 글자 · 단추 색(테마와 무관하게 늘 먹 위). */
private object StageInk {
    val ground = Color(0xFF0A0A0C)
    val title = Color(0xFFF3F1EC)
    val body = Color(0xFFD2CFC8)
    val meta = Color(0xFFA9A59D)
    val line = Color(0x59FFFFFF)
    val glass = Color(0x1FFFFFFF)
    val panel = Color(0xFF111114)
}

/** 넘기기 · 열기 곡선(home.py MOTION): 놓은 뒤 320ms 강조 감속, ‹ › 420ms 표준. */
private val EmphasizedDecelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val StandardEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * 「열기」 녹음 전환(core:effects `HomeOpenMelt`): 무대가 녹아 화면을 덮은 순간 개요로 가고, 개요 위에서 밀려 올라간다.
 * 무대 사각형([HomeOpenSnapshot.stage])을 넘겨서 「무대 안」 · 펼친 화면에서도 그 자리에서 녹기 시작해 화면 전체로 퍼진다.
 * 오버레이는 홈 · 개요 위 가장 위층이라 앱 껍데기가 [HomeOpenHost]로 감싸고, 홈 · 개요는 [LocalHomeOpen]으로 받는다.
 * 돌아오기(개요 → 홈, 1500ms): 홈에서 녹음으로 연 그 개요(같은 키 객체)에서 뒤로 갈 때만 — 덮은 순간 뒤로, 다시 굳어 무대가 된다.
 * 큰 연출을 끄거나 동작 줄이기면 녹음 없이 기본 화면 전환.
 */
@Stable
internal class HomeOpenTransition(private val melt: HomeOpenMeltState?) {
    private var pending: (() -> Unit)? = null
    /** 녹음으로 연 개요 키(같은 객체일 때만 돌아오기 녹음) · 그때 무대 그림 · 창 크기. */
    private var openedKey by mutableStateOf<NavKey?>(null)
    private var lastSnapshot: HomeOpenSnapshot? = null
    private var openedSize = IntSize.Zero

    /** 지금 창 크기([HomeOpenHost]가 알려 줌). 펼치거나 접어 바뀌면 열 때의 무대 사각형이 맞지 않아 돌아오기 녹음을 쓰지 않는다. */
    internal var windowSize by mutableStateOf(IntSize.Zero)

    /** 녹는 중(홈 글자 · 단추를 흐리게, 다른 누르기는 「서두르기」). */
    val opening: Boolean get() = melt?.running == true
    val uiAlpha: Float get() = melt?.uiAlpha ?: 1f

    /**
     * [snapshot]이 null이면(큰 연출 끔 · 동작 줄이기) 바로 [go]. [go]는 연 개요 키를 돌려준다.
     * 녹는 동안 다시 누르면 남은 녹기를 서두른다.
     */
    fun start(snapshot: HomeOpenSnapshot?, go: () -> NavKey) {
        val m = melt
        when {
            m == null || snapshot == null -> { openedKey = null; go() }
            m.running -> m.hurry()
            else -> {
                lastSnapshot = snapshot
                openedSize = windowSize
                pending = { openedKey = go() }
                m.open(snapshot)
            }
        }
    }

    /** 이 개요에서 뒤로 갈 때 돌아오기 녹음을 쓸지. */
    fun canClose(key: NavKey): Boolean = melt != null && lastSnapshot != null && openedKey === key && windowSize == openedSize

    /**
     * 돌아오기: 덮은 순간 [back], 다시 굳으면 끝.
     * [fresh]로 열 때의 그림을 지금 값(모래시계 색 · 표지 · 보기)으로 고쳐 쓴다 — 개요에서 색을 바꾸고 돌아와도 새 색으로 굳게.
     */
    fun close(fresh: (HomeOpenSnapshot) -> HomeOpenSnapshot = { it }, back: () -> Unit) {
        val m = melt ?: return back()
        val snap = lastSnapshot ?: return back()
        if (m.running) { m.hurry(); return }
        openedKey = null
        pending = back
        m.close(fresh(snap))
    }

    /** 녹는 동안 화면을 누르면: 남은 녹기를 서두른다. */
    fun hurry() { if (opening) melt?.hurry() }

    internal fun covered() { pending?.invoke(); pending = null }

    internal fun finished() { pending?.invoke(); pending = null }
}

internal val LocalHomeOpen = staticCompositionLocalOf<HomeOpenTransition?> { null }

/**
 * 앱 껍데기를 감싸 「열기」 녹음 오버레이를 맨 위에 둔다(홈 → 개요로 넘어가도 이어서 그림).
 * 녹음이 도는 동안(열기 · 돌아오기 모두)은 앱 껍데기 전체(늘 보이는 앱 패널 · ☰ · 서재 포함)의 누르기와 접근성을 막는다 —
 * 덮인 뒤 개요나 홈이 엉뚱한 화면 위에 쌓이지 않게. 열기 중에 누르면 「서두르기」.
 * [onBusyChange]: 녹음이 도는지(밖에서 들어온 이동 — 공유 · 파일 열기 — 을 녹음이 끝난 뒤로 미루게).
 */
@Composable
fun HomeOpenHost(onBusyChange: (Boolean) -> Unit = {}, content: @Composable () -> Unit) {
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState()
    val melt = rememberHomeOpenMeltState()
    val transition = remember(melt) { HomeOpenTransition(melt) }
    val busy = melt.running
    val onBusy by rememberUpdatedState(onBusyChange)
    LaunchedEffect(busy) { onBusy(busy) }
    DisposableEffect(Unit) { onDispose { onBusy(false) } }
    CompositionLocalProvider(LocalHomeOpen provides transition) {
        Box(Modifier.fillMaxSize().onSizeChanged { transition.windowSize = it }) {
            content()
            HomeOpenMelt(
                state = melt,
                modifier = Modifier.fillMaxSize(),
                quality = settings.effectQuality.toStage(),
                onCovered = transition::covered,
                onFinished = transition::finished,
            )
            if (busy) Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { transition.hurry() } }.clearAndSetSemantics { },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.settings.collectAsState()
    val loaded by app.projects.loaded.collectAsState()
    val items = rememberHomeProjects()
    val chrome = LocalProjectChrome.current
    val snackbar = remember { SnackbarHostState() }
    val transition = LocalHomeOpen.current ?: remember { HomeOpenTransition(null) }

    var arranging by rememberSaveable { mutableStateOf(false) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    if (arranging && items.isEmpty()) arranging = false
    BackHandler(enabled = arranging) { arranging = false }

    // 0.3 프로젝트(사진 표지, 뽑아 둔 색 없음)는 홈에 띄울 때 한 번 뽑아 채운다.
    LaunchedEffect(items.map { it.id to (it.hourglass?.photo == null) }) {
        items.filter { it.hourglass?.photo == null && (it.cover?.image != null || it.cover?.shelf != null) }
            .forEach { runCatching { ensureHourglassPhoto(app, it) } }
    }

    val reducedSystem = Cv.reducedMotion || rememberReducedMotion()
    val wide = chrome?.panelPermanent == true
    val fullScreen = wide || settings.homeLayout == HomeLayout.FullScreen
    // 녹음은 화면 전체가 무대일 때만(오버레이가 화면 전체에 같은 자리로 그리므로).
    // 녹음은 큰 연출이 켜져 있을 때만(무대 사각형을 넘기므로 전체 화면 · 「무대 안」 · 펼친 화면 모두).
    val melts = settings.bigEffects && !reducedSystem
    var snapshot by remember { mutableStateOf<(ProjectMeta) -> HomeOpenSnapshot?>({ null }) }
    val open: (ProjectMeta) -> Unit = { m -> transition.start(if (melts) snapshot(m) else null) { openProject(app, nav, m.id) } }
    val openChapter: (ProjectMeta, String) -> Unit = { m, ch -> transition.start(null) { openProject(app, nav, m.id, ch) } }
    LightSystemBars(enabled = fullScreen && !arranging)

    Box(Modifier.fillMaxSize().background(if (arranging) MaterialTheme.colorScheme.background else StageInk.ground)) {
        AnimatedContent(
            targetState = arranging,
            transitionSpec = {
                if (reducedSystem) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else if (targetState) (fadeIn(tween(240)) + slideInVertically(tween(320, easing = EmphasizedDecelerate)) { it / 10 }) togetherWith fadeOut(tween(160))
                else fadeIn(tween(240)) togetherWith (fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 10 })
            },
            label = "홈 정리",
        ) { arrange ->
            if (arrange) HomeArrange(
                items = items,
                snackbar = snackbar,
                onClose = { arranging = false },
            ) else HomeStageScreen(
                items = items,
                loaded = loaded,
                wide = wide,
                fullScreen = fullScreen,
                onOpen = open,
                onOpenChapter = openChapter,
                onNew = { showNew = true },
                onArrange = { if (items.isNotEmpty() && !transition.opening) arranging = true },
                uiAlpha = { transition.uiAlpha },
                onSnapshot = { snapshot = it },
            )
        }
        CvSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        // 녹는 동안 누르기 막기 · 서두르기는 앱 껍데기 맨 위([HomeOpenHost])가 맡는다(늘 보이는 앱 패널까지 덮게).
    }
    BackHandler(enabled = transition.opening) { transition.hurry() }

    if (showNew) NewProjectSheet(
        onDismiss = { showNew = false },
        onCreate = { title, logline ->
            showNew = false
            scope.launch {
                runCatching { app.projects.create(title, logline) }
                    .onSuccess { meta ->
                        // 서재에만 들어간다(즐겨찾기 아님) — 개요가 「즐겨찾기하면 홈에 떠요」를 한 번 알린다.
                        NewProjectNotice.mark(meta.id)
                        openProject(app, nav, meta.id)
                    }
                    .onFailure { snackbar.showSnackbar(copy.say("${copy.project.eulReul()} 만들지 못했어요", "${copy.project.eulReul()} 만들지 못했다.")) }
            }
        },
    )
}

/** 무대 화면(넘기기). 커버 = 전체 화면 또는 「무대 안」, 펼친 화면 = 옆 요약. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeStageScreen(
    items: List<ProjectMeta>,
    loaded: Boolean,
    wide: Boolean,
    fullScreen: Boolean,
    onOpen: (ProjectMeta) -> Unit,
    onOpenChapter: (ProjectMeta, String) -> Unit,
    onNew: () -> Unit,
    onArrange: () -> Unit,
    uiAlpha: () -> Float,
    onSnapshot: ((ProjectMeta) -> HomeOpenSnapshot?) -> Unit,
) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.settings.collectAsState()
    val chrome = LocalProjectChrome.current
    val n = items.size
    val pager = rememberPagerState { n + 1 }
    val pos by remember { derivedStateOf { (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, n.toFloat()) } }
    // 다 읽기 전에는 빈 홈 안내를 그리지 않는다(번쩍임).
    val empty = loaded && n == 0

    // 동작 줄이기(시스템) 또는 큰 연출 끔 = 멈춘 그림 · 글자는 교차 페이드.
    val reduced = Cv.reducedMotion || rememberReducedMotion()
    val still = reduced || !settings.bigEffects
    // 기울기는 State 그대로 두고 무대가 그릴 때만 읽는다(센서 주기마다 이 화면 전체를 다시 구성하지 않게).
    val tiltState = rememberDeviceTilt(settings.tiltFollow && !still)
    val tilt = remember(tiltState) { { tiltState.value } }

    val sets = remember(items) { items.map { it.hourglassSet().toStage() } }
    val settled = pager.settledPage.coerceIn(0, n)
    fun go(page: Int) = scope.launch {
        val p = page.coerceIn(0, n)
        if (reduced) pager.scrollToPage(p) else pager.animateScrollToPage(p, animationSpec = tween(420, easing = StandardEasing))
    }

    val hourglass = rememberHourglassStageState()
    val frame = rememberDevelopFrameState()
    val onTap = {
        if (settled < n) { if (settings.homeView == HomeView.Frame) frame.press() else hourglass.nudge() }
        else onNew()
    }

    // 실수 위치 → 앞뒤 프로젝트 색 섞기 · 끝 칸으로 갈수록 빛이 꺼짐.
    val i0 = floor(pos).toInt().coerceIn(0, n)
    val frac = pos - i0
    fun colorAt(i: Int): StageColors = sets.getOrNull(i) ?: sets.lastOrNull() ?: StageColors.Default
    val colors = if (reduced) colorAt(settled) else lerp(colorAt(i0), colorAt(i0 + 1), frac)
    val lit = when {
        n == 0 -> 0f
        reduced -> if (settled < n) 1f else 0f
        else -> 1f - (pos - (n - 1)).coerceIn(0f, 1f)
    }

    // 「열기」 녹음이 시작할 때 무대를 그대로 넘겨 받을 수 있게 지금 그림을 알려 준다.
    val frameCover = if (settings.homeView == HomeView.Frame) rememberCoverImage(items.getOrNull(settled)) else null
    // 무대가 그려진 사각형(앱 창 좌표 = 녹음 오버레이 좌표) · 배치.
    val stageBox = remember { arrayOf<Rect?>(null) }
    val stageLayout = remember { arrayOf(HourglassLayout.Cover) }
    val snap by rememberUpdatedState(
        HomeOpenSnapshot(
            view = if (settings.homeView == HomeView.Frame) HomeStageView.Frame else HomeStageView.Hourglass,
            colors = colors, cover = frameCover, layout = stageLayout[0],
        ),
    )
    // 기울기는 누른 순간의 값(구성 중에 읽지 않음).
    LaunchedEffect(Unit) { onSnapshot { snap.copy(layout = stageLayout[0], stage = stageBox[0], tilt = tiltState.value) } }

    val label = { k: Int -> if (k < n) items[k].title else "새 ${copy.project}" }
    val a11y = Modifier.semantics {
        contentDescription = if (empty) copy.say("${copy.home.iGa()} 비어 있어요", "${copy.home.iGa()} 비어 있다")
        else "${label(settled)}, ${n + 1}개 가운데 ${settled + 1}번째"
        customActions = buildList {
            if (settled < n) add(CustomAccessibilityAction("다음") { go(settled + 1); true })
            if (settled > 0) add(CustomAccessibilityAction("이전") { go(settled - 1); true })
            if (settled < n) add(CustomAccessibilityAction("열기") { onOpen(items[settled]); true })
            else add(CustomAccessibilityAction("새 ${copy.project}") { onNew(); true })
            if (n > 0) add(CustomAccessibilityAction("${copy.home} 정리") { onArrange(); true })
        }
    }

    val stage: @Composable (Modifier, HourglassLayout) -> Unit = { mod, layout ->
        stageLayout[0] = layout
        HomeStage(
            modifier = mod.onGloballyPositioned { stageBox[0] = it.boundsInRoot() },
            view = settings.homeView,
            items = items,
            pos = if (reduced) settled.toFloat() else pos,
            colors = colors,
            lit = lit,
            tilt = tilt,
            quality = settings.effectQuality.toStage(),
            still = still,
            layout = layout,
            hourglass = hourglass,
            frame = frame,
        )
    }
    val swipe: @Composable (Modifier) -> Unit = { mod ->
        HomeSwipe(pager, mod.then(a11y), onTap = onTap, onLongPress = onArrange, reduced = reduced)
    }

    when {
        wide -> HomeWide(items, pos, settled, n, empty, stage, swipe, ::go, onOpen, onOpenChapter, onNew, reduced)
        fullScreen -> Box(Modifier.fillMaxSize().background(StageInk.ground)) {
            stage(Modifier.fillMaxSize(), HourglassLayout.Cover)
            swipe(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeGestures.only(WindowInsetsSides.Horizontal)))
            PlusOnStage(n, pos, settled, reduced, onNew, Modifier.align(Alignment.Center))
            // 위: ☰ · 서재(아이콘만 — 링 · 바탕 없음).
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = uiAlpha() }.windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (chrome != null && !chrome.panelPermanent) PlainIcon(Icons.Outlined.Menu, "사이드 패널 열기") { chrome.openPanel() }
                Spacer(Modifier.weight(1f))
                PlainIcon(Icons.Outlined.AutoStories, copy.library) { nav.toLibrary() }
            }
            HomeBottom(
                items, pos, settled, n, empty, reduced, ::go, onOpen, onNew,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { alpha = uiAlpha() }
                    .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(bottom = 8.dp),
            )
        }
        else -> Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            // 「무대 안」: 위 막대(테마) · 아래 시스템 막대 사이에만 먹 무대.
            CvTopBar(
                title = copy.home,
                navigation = if (chrome != null && !chrome.panelPermanent) ({ MenuButton { chrome.openPanel() } }) else null,
                actions = {
                    androidx.compose.material3.IconButton(onClick = { nav.toLibrary() }) { Icon(Icons.Outlined.AutoStories, contentDescription = copy.library) }
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth().background(StageInk.ground)) {
                stage(Modifier.fillMaxSize(), HourglassLayout.Cover)
                swipe(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeGestures.only(WindowInsetsSides.Horizontal)))
                PlusOnStage(n, pos, settled, reduced, onNew, Modifier.align(Alignment.Center))
                HomeBottom(
                    items, pos, settled, n, empty, reduced, ::go, onOpen, onNew,
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Horizontal))
                        .padding(bottom = 12.dp),
                )
            }
            Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** 무대 — 홈 보기에 따라 모래시계 또는 현상 액자(core:effects `HomeStage`, 셰이더가 없는 기기면 효과 쪽이 대체 그림). */
@Composable
private fun HomeStage(
    modifier: Modifier,
    view: HomeView,
    items: List<ProjectMeta>,
    pos: Float,
    colors: StageColors,
    lit: Float,
    tilt: () -> Offset,
    quality: app.civilight.pro.core.effects.EffectQuality,
    still: Boolean,
    layout: HourglassLayout,
    hourglass: app.civilight.pro.core.effects.hourglass.HourglassStageState,
    frame: app.civilight.pro.core.effects.card.DevelopFrameState,
) {
    // 두 보기가 한 무대를 나눠 써서, 보기를 바꾸면 효과 쪽이 「녹아 다시 굳음」으로 넘어간다. 표지는 늘 읽어 둔다(보기를 바꾸며 녹는 동안에도 액자에 그림이 남게).
    val frameView = view == HomeView.Frame
    val i0 = floor(pos).toInt()
    val a = rememberCoverImage(items.getOrNull(i0))
    val b = rememberCoverImage(items.getOrNull(i0 + 1))
    MeltHomeStage(
        view = if (frameView) HomeStageView.Frame else HomeStageView.Hourglass,
        modifier = modifier,
        colors = colors,
        tilt = tilt,
        quality = quality,
        lit = lit,
        reducedMotion = still,
        hourglass = hourglass,
        frame = frame,
        layout = layout,
        cover = a,
        coverNext = b,
        coverMix = (pos - i0).coerceIn(0f, 1f),
    )
}

/** 현상 액자에 넣을 표지 그림(선반 3:4가 있으면 그것). */
@Composable
internal fun rememberCoverImage(meta: ProjectMeta?): ImageBitmap? {
    val app = LocalAppContainer.current
    val path = meta?.cover?.let { it.shelf ?: it.image }
    val store = remember(meta?.id, path != null) { if (meta != null && path != null) app.projects.open(meta.id) else null }
    return rememberProjectImage(store, path)
}

/**
 * 넘기는 판: 보이지 않는 쪽 넘기기(HorizontalPager)만 맡는다 — 쪽마다 그리는 것은 없고, 위치만 무대 · 글자에 넘긴다.
 * 누르기 = 살짝 반응(끝 칸이면 새 프로젝트), 길게 누르기(500ms 이상) = 홈 정리.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeSwipe(pager: PagerState, modifier: Modifier, onTap: () -> Unit, onLongPress: () -> Unit, reduced: Boolean) {
    val base = LocalViewConfiguration.current
    val slow = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis: Long get() = maxOf(500L, base.longPressTimeoutMillis)
        }
    }
    HorizontalPager(
        state = pager,
        modifier = modifier,
        flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = tween(if (reduced) 0 else 320, easing = EmphasizedDecelerate)),
        beyondViewportPageCount = 0,
    ) {
        CompositionLocalProvider(LocalViewConfiguration provides slow) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clearAndSetSemantics { }
                    .combinedClickable(interactionSource = null, indication = null, onClick = onTap, onLongClick = onLongPress),
            )
        }
    }
}

/** 끝 칸의 「+」(무대 가운데). 빛이 반쯤 꺼진 뒤 0.92배 → 1배로 나타난다. */
@Composable
private fun PlusOnStage(n: Int, pos: Float, settled: Int, reduced: Boolean, onNew: () -> Unit, modifier: Modifier) {
    val copy = LocalAppCopy.current
    val t = if (reduced) (if (settled == n) 1f else 0f) else ((pos - (n - 1) - 0.5f) * 2f).coerceIn(0f, 1f)
    if (t <= 0f) return
    Box(
        modifier
            .graphicsLayer { alpha = t; scaleX = 0.92f + 0.08f * t; scaleY = scaleX }
            .size(64.dp)
            .clip(CircleShape)
            .background(StageInk.glass)
            .border(1.dp, StageInk.line, CircleShape)
            .clickable(role = Role.Button, onClickLabel = "새 ${copy.project}", onClick = onNew)
            .semantics { contentDescription = "새 ${copy.project}" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Add, null, Modifier.size(28.dp), tint = StageInk.title) }
}

/** 아래: 이름 · 소개 · 메타(위치로 건너뛰는 페이드) → ‹ 열기 › → 점. 빈 홈이면 안내 + 「서재로」. */
@Composable
private fun HomeBottom(
    items: List<ProjectMeta>,
    pos: Float,
    settled: Int,
    n: Int,
    empty: Boolean,
    reduced: Boolean,
    go: (Int) -> Unit,
    onOpen: (ProjectMeta) -> Unit,
    onNew: () -> Unit,
    modifier: Modifier,
) {
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    Column(modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (empty) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    copy.say("${copy.home.iGa()} 비어 있어요", "${copy.home.iGa()} 비어 있군"),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
                    color = StageInk.title, textAlign = TextAlign.Center,
                )
                Text(
                    copy.say("서재에서 별을 누르시면 여기에 띄워 둘게요.", "서재에서 별을 누르면 여기에 띄워 두자."),
                    style = MaterialTheme.typography.bodyMedium, color = StageInk.body, textAlign = TextAlign.Center,
                )
            }
            StageButton(Icons.Outlined.AutoStories, copy.library.ro()) { nav.toLibrary() }
            return@Column
        }
        // 글자 층: 겹치지 않게 나가는 것은 처음 절반, 들어오는 것은 나머지 절반에(+ 4dp 흐름).
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.BottomCenter) {
            if (reduced) Crossfade(settled, animationSpec = tween(150), label = "이름") { k -> StageTexts(items, k, n) }
            else for (k in 0..n) {
                val d = pos - k
                val alpha = (1f - 2f * abs(d)).coerceIn(0f, 1f)
                if (alpha > 0f) Box(Modifier.graphicsLayer { this.alpha = alpha; translationX = -d * 8.dp.toPx() }) { StageTexts(items, k, n) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoundIcon(Icons.Outlined.ChevronLeft, "이전 ${copy.project}", enabled = settled > 0) { go(settled - 1) }
            if (settled < n) StageButton(Icons.Outlined.AutoStories, "열기") { onOpen(items[settled]) }
            else StageButton(Icons.Outlined.Add, "새 ${copy.project}", onClick = onNew)
            RoundIcon(Icons.Outlined.ChevronRight, "다음 ${copy.project}", enabled = settled < n) { go(settled + 1) }
        }
        PageDots(n, pos, settled, reduced)
    }
}

@Composable
private fun StageTexts(items: List<ProjectMeta>, k: Int, n: Int, amount: String = "") {
    val copy = LocalAppCopy.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val m = items.getOrNull(k)
        Text(
            m?.title ?: "새 ${copy.project}",
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp),
            color = StageInk.title, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        val intro = if (m != null) m.logline else copy.say("여기서 새 ${copy.project.eulReul()} 시작해요", "여기서 새 ${copy.project.eulReul()} 시작해 보자")
        if (intro.isNotBlank()) Text(intro, style = MaterialTheme.typography.bodyMedium, color = StageInk.body, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        // 메타 줄: 날짜(+ 펼친 화면은 이미 연 저장소에서 장 · 문서 수 — 서재 이어 쓰기 카드와 같은 값).
        if (m != null) Text(listOf(formatWhen(maxOf(m.updatedAt, m.openedAt)), amount).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = StageInk.meta)
        if (k == n && n > 0) Text(copy.say("${copy.library}에 넣어 두고, ${copy.favorites}하면 여기에 떠요", "${copy.library}에 넣어 두고, ${copy.favorites}하면 여기에 뜬다"), style = MaterialTheme.typography.bodySmall, color = StageInk.meta, textAlign = TextAlign.Center)
    }
}

/** 몇 번째인지: 점(지금 = 긴 알약) + 끝에 작은 +. 8칸이 넘으면 「2 / 9」 숫자. 읽기는 넘기는 판이 한다. */
@Composable
private fun PageDots(n: Int, pos: Float, settled: Int, reduced: Boolean) {
    Row(Modifier.clearAndSetSemantics { }.height(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (n + 1 > 8) {
            Text(if (settled < n) "${settled + 1} / $n" else "+", style = MaterialTheme.typography.labelMedium, color = StageInk.body)
            return@Row
        }
        for (k in 0..n) {
            val near = if (reduced) (if (k == settled) 1f else 0f) else (1f - abs(pos - k)).coerceIn(0f, 1f)
            if (k == n) Icon(Icons.Outlined.Add, null, Modifier.size(10.dp), tint = StageInk.title.copy(alpha = 0.4f + 0.6f * near))
            else Box(
                Modifier
                    .size(width = (5 + 9 * near).dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(StageInk.title.copy(alpha = 0.4f + 0.6f * near)),
            )
        }
    }
}

/** 무대 위 아이콘 단추(누름 영역 48dp, 링 · 바탕 없음) — ☰ · 서재. */
@Composable
private fun PlainIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(24.dp), tint = StageInk.title) }
}

/** 무대 위 둥근 단추(48dp, 반투명 유리 + 머리카락 테) — 이전 · 다음. */
@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(StageInk.glass)
            .border(1.dp, StageInk.line, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = StageInk.title.copy(alpha = if (enabled) 1f else 0.35f)) }
}

/** 무대 위 주 단추: 흰 알약 + 먹 글자(「열기」 · 「새 프로젝트」 · 「서재로」). */
@Composable
private fun StageButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(StageInk.title)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = StageInk.ground)
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = StageInk.ground)
    }
}

// ─────────────────────────── 펼친 화면: 옆 요약 ───────────────────────────
/**
 * 패널(Root가 왼쪽에 늘 둠) 오른쪽 끝까지 먹 무대, 모래시계는 패널과 요약 사이 「모래시계 영역」(무대 폭 58%) 가운데.
 * 요약 판은 무대 위에 떠 있고 「뒤 배경 처리」를 따른다(어둡게만 = 반투명 먹, 배경 블러 · 서리유리 = 뒤 무대를 흐려 깖).
 */
@Composable
private fun HomeWide(
    items: List<ProjectMeta>,
    pos: Float,
    settled: Int,
    n: Int,
    empty: Boolean,
    stage: @Composable (Modifier, HourglassLayout) -> Unit,
    swipe: @Composable (Modifier) -> Unit,
    go: (Int) -> Unit,
    onOpen: (ProjectMeta) -> Unit,
    onOpenChapter: (ProjectMeta, String) -> Unit,
    onNew: () -> Unit,
    reduced: Boolean,
) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val settings by app.settings.settings.collectAsState()
    val capture = rememberFrostCapture()
    val frosted = settings.backdrop != BackdropMode.Dim
    val layout = HourglassLayout.WideSideSummary
    BoxWithConstraints(Modifier.fillMaxSize().background(StageInk.ground)) {
        val areaW = maxWidth * layout.areaFraction
        stage(Modifier.fillMaxSize().then(if (frosted) Modifier.frostSource(capture) else Modifier), layout)
        swipe(Modifier.width(areaW).fillMaxHeight().windowInsetsPadding(WindowInsets.safeGestures.only(WindowInsetsSides.Start)))
        Box(Modifier.width(areaW).fillMaxHeight()) {
            PlusOnStage(n, pos, settled, reduced, onNew, Modifier.align(Alignment.Center))
            Row(
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Bottom)).padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                RoundIcon(Icons.Outlined.ChevronLeft, "이전 ${copy.project}", enabled = settled > 0) { go(settled - 1) }
                PageDots(n, pos, settled, reduced)
                RoundIcon(Icons.Outlined.ChevronRight, "다음 ${copy.project}", enabled = settled < n) { go(settled + 1) }
            }
        }
        // 옆 요약 판.
        val mode = when (settings.backdrop) { BackdropMode.Dim -> StageBackdrop.DimOnly; BackdropMode.Blur -> StageBackdrop.Frosted; BackdropMode.Frost -> StageBackdrop.Frosted }
        val strength = when (settings.frostLevel) { FrostLevel.Strong -> FrostStrength.Strong; FrostLevel.Medium -> FrostStrength.Medium; FrostLevel.Weak -> FrostStrength.Weak }
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .width(maxWidth - areaW)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                .padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
                .clip(shape)
                .then(if (frosted) Modifier.frostedPanel(mode, strength, StageInk.panel, capture) else Modifier.background(StageInk.panel.copy(alpha = 0.72f)))
                .border(1.dp, StageInk.line.copy(alpha = 0.2f), shape)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PlainIcon(Icons.Outlined.AutoStories, copy.library) { nav.toLibrary() }
            }
            if (empty) {
                Text(copy.say("${copy.home.iGa()} 비어 있어요", "${copy.home.iGa()} 비어 있군"), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SerifFamily), color = StageInk.title)
                Text(copy.say("서재에서 별을 누르시면 여기에 띄워 둘게요.", "서재에서 별을 누르면 여기에 띄워 두자."), style = MaterialTheme.typography.bodyMedium, color = StageInk.body)
                StageButton(Icons.Outlined.AutoStories, copy.library.ro()) { nav.toLibrary() }
                return@Column
            }
            Crossfade(settled, animationSpec = tween(if (reduced) 150 else 220), label = "요약") { k ->
                val m = items.getOrNull(k)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    StageTexts(items, k, n, if (m != null) projectAmount(m) else "")
                    if (m != null) {
                        RecentPlaces(m) { ch -> onOpenChapter(m, ch) }
                        StageButton(Icons.Outlined.AutoStories, "열기", Modifier.align(Alignment.CenterHorizontally)) { onOpen(m) }
                    } else StageButton(Icons.Outlined.Add, "새 ${copy.project}", Modifier.align(Alignment.CenterHorizontally), onClick = onNew)
                }
            }
            Text("${copy.project} 바로 가기", style = MaterialTheme.typography.labelMedium, color = StageInk.meta, modifier = Modifier.padding(top = 10.dp))
            val sets = remember(items) { items.map { it.hourglassSet() } }
            items.forEachIndexed { k, m ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { go(k) }.heightIn(min = 44.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(sets[k].light.toInt())))
                    Text(m.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (k == settled) FontWeight.Bold else FontWeight.Normal), color = if (k == settled) StageInk.title else StageInk.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** 장 · 문서 수(서재 이어 쓰기 카드와 같은 셈). 저장소를 열어 읽으므로 이미 「최근에 쓴 곳」이 연 펼친 화면 요약에서만. */
@Composable
private fun projectAmount(meta: ProjectMeta): String {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val store = remember(meta.id) { app.projects.open(meta.id) }
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    if (!loaded) return ""
    return listOfNotNull(
        chapters.count { !it.archived }.takeIf { it > 0 }?.let { "${copy.manuscript} ${it}장" },
        pages.count { !it.archived }.takeIf { it > 0 }?.let { "${copy.wiki} $it" },
    ).joinToString(" · ")
}

/** 「최근에 쓴 곳」: 최근 고친 장 셋. 누르면 그 장으로(개요 위에 쌓임). */
@Composable
private fun RecentPlaces(meta: ProjectMeta, onChapter: (String) -> Unit) {
    val app = LocalAppContainer.current
    val store = remember(meta.id) { app.projects.open(meta.id) }
    val chapters by store.chapters.collectAsState()
    val recent = chapters.filter { !it.archived }.sortedByDescending { it.updatedAt }.take(3)
    if (recent.isEmpty()) return
    Text("최근에 쓴 곳", style = MaterialTheme.typography.labelMedium, color = StageInk.meta, modifier = Modifier.padding(top = 6.dp))
    recent.forEach { c ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onChapter(c.id) }.heightIn(min = 44.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.EditNote, null, Modifier.size(16.dp), tint = StageInk.meta)
            Text(c.title, style = MaterialTheme.typography.bodyMedium, color = StageInk.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ─────────────────────────── 시스템 바 ───────────────────────────
/**
 * 먹 무대가 보이는 동안 상태 표시줄 · 내비 막대 아이콘을 밝게(시안 ㄱ), 3버튼 내비의 반투명 띠도 끈다.
 * 떠날 때는 앱 테마(라이트면 어두운 아이콘)로 되돌린다.
 */
@Composable
private fun LightSystemBars(enabled: Boolean) {
    val view = LocalView.current
    val dark = Cv.colors.dark
    DisposableEffect(enabled, dark, view) {
        val window = view.context.findActivity()?.window
        if (window == null || !enabled) return@DisposableEffect onDispose { }
        val c = WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = false
        c.isAppearanceLightNavigationBars = false
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        onDispose {
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = true
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
