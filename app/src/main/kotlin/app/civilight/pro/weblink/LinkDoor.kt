package app.civilight.pro.weblink

import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvPortal
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.NoticeRoom
import app.civilight.pro.core.designsystem.rememberCvPresence
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AuthResult
import app.civilight.pro.core.ui.LinkDoor
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.rememberDeviceAuth
import app.civilight.pro.core.ui.rememberSecureAsk
import app.civilight.pro.core.ui.rememberTextSender
import app.civilight.pro.core.ui.timeLabel
import app.civilight.pro.feature.scenario.api.ChapterKey

/** 판이 뜨거나 단계가 바뀐 직후의 누름은 버린다(앞 화면을 두 번 두드리다 답까지 눌리는 일을 막는다). */
private const val GUARD = 300L

private const val CUT = "웹 연결 끊김 · 받은 글까지 저장됨"

/**
 * 웹 연결의 문과, 종이 맨 아래에 뜨는 판 · 막대.
 * 흐름([LinkFlow])은 앱에 하나라 화면이 다시 만들어져도 이어지고, 여기에는 그리는 데 드는 것만 둔다.
 */
@Stable
internal class AppLinkDoor(internal val flow: LinkFlow, private val container: AppContainer, internal val nearby: NearbyPermission) : LinkDoor {
    override val title: String get() = "웹 연결"
    override val label: String? get() = if (live) "연결됨" else null
    override val live: Boolean get() = flow.status.channelOpen

    /** 판이나 막대가 떠 있는 동안(메인 홈의 빛을 끈다 — 빛은 한 화면에 하나). */
    val up: Boolean get() = flow.stage != LinkStage.Off

    /** 막대가 떠 있는 동안 목록 아래를 비울 높이. 원고는 입력 막대의 자리를 스스로 비운다. */
    var room: Dp by mutableStateOf(0.dp)
        internal set

    override fun start() {
        if (flow.start(container.settings.settings.value.webAddressSeen)) container.settings.setWebAddressSeen()
    }

    override fun disconnect() = flow.disconnect()

    /** 「연결」: 처음 한 번은 권한 창을 거친다. */
    internal fun accept() { if (flow.ask() && !nearby.askOnce()) flow.accept() }

    @Composable
    override fun Settings() = LinkSettings(this)

    @Composable
    fun BoxScope.Float() = LinkFloat(this@AppLinkDoor)
}

@Composable
internal fun rememberLinkDoor(): AppLinkDoor {
    val container = LocalAppContainer.current
    val flow = rememberLinkFlow()
    val nearby = rememberNearby { flow.accept() }
    return remember(flow, container, nearby) { AppLinkDoor(flow, container, nearby) }
}

/** 판이 지금 어느 층에 있는지. 막대는 종이 안(화면을 막지 않음), 판은 맨 위 층(뒤 화면을 덮음)에 놓인다. */
@Stable
private class PlateHost {
    var paper by mutableStateOf(IntRect.Zero)
    /** 맨 위 층이 그려졌는지. 그 뒤에 옮겨야 한순간도 비지 않는다. */
    var ready by mutableStateOf(false)
    var above by mutableStateOf(false)
}

@Composable
private fun BoxScope.LinkFloat(door: AppLinkDoor) {
    val flow = door.flow
    val stage = flow.stage
    val motion = rememberPlateMotion(stage)
    val host = remember { PlateHost() }
    val inScript = LocalNavigator.current.current is ChapterKey

    // 종이의 자리만 잰다.
    Box(Modifier.matchParentSize().onGloballyPositioned { host.paper = IntRect(it.positionInWindow().round(), it.size) })

    Told(door)
    // 이어져 있지도, 판이 움직이고 있지도 않으면 글을 재지 않는다(앱을 켤 때마다 드는 일).
    if (!stage.held && !motion.present) { SideEffect { door.room = 0.dp }; return }
    val sizes = rememberPlateSizes(IntSize(host.paper.width, host.paper.height), inScript)
    val taken = if (stage.held) sizes.barHeightDp + sizes.barBottomDp else 0.dp
    SideEffect { door.room = if (!stage.held) 0.dp else if (inScript) (taken + sizes.barBottomDp - 116.dp).coerceAtLeast(0.dp) else taken }
    if (stage.held) NoticeRoom(taken)

    val look = rememberLook(door, stage)
    val act = rememberActions(door)
    val floor = rememberFloor(host)
    // 같은 판을 두 층 사이에서 옮긴다. 빛 · 글 · 움직임이 끊기지 않는다.
    val plate = remember { movableContentOf<PlateLook, PlateSizes, () -> IntRect> { l, s, paper -> LinkPlate(l, s, motion, act, paper, floor) } }

    val above = stage.modal || motion.moving
    SideEffect { host.above = above && host.ready }
    if (!host.above) plate(look, sizes) { IntRect(IntOffset.Zero, host.paper.size) }
    CvPortal(above || host.above, rememberCvPresence(above || host.above, snap(), snap())) {
        DisposableEffect(Unit) { host.ready = true; onDispose { host.ready = false; host.above = false } }
        CvBack(flow.stage.modal) { act.dismiss() }
        var origin by remember { mutableStateOf(IntOffset.Zero) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow().round() }) {
            Veil(motion, flow.stage.modal, act)
            if (host.above) plate(look, sizes) { host.paper.translate(-origin) }
        }
    }
}

/** 뒤를 덮는 막. 누르면 취소(자세히에서는 막대로). */
@Composable
private fun Veil(motion: PlateMotion, active: Boolean, act: PlateActions) {
    val scrim = Cv.colors.scrim
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(scrim, alpha = motion.veil.value.coerceIn(0f, 1f)) }
            .then(if (active) Modifier.pointerInput(act) { detectTapGestures { act.dismiss() } }.semantics { onClick("닫기") { act.dismiss(); true } } else Modifier),
    )
}

/** 지금 보일 글. 판이 내려가는 동안에는 마지막 것을 붙잡아 둔다. */
@Composable
private fun rememberLook(door: AppLinkDoor, stage: LinkStage): PlateLook {
    val flow = door.flow
    val s = flow.status
    val hidden = LocalAppCopy.current.hiddenProject
    val settings by LocalAppContainer.current.settings.settings.collectAsState()
    val last = remember { arrayOfNulls<PlateLook>(1) }
    if (stage != LinkStage.Off || last[0] == null) {
        val near = door.nearby.granted
        val vault = vaultWords(settings.hiddenProjects.isNotEmpty(), s.vaultOpen, s.vaultSending)
        last[0] = PlateLook(
            stage, wordsOf(stage, s.browser, door.nearby.first, s.fail, (flow.before as? BeforeLink.NoScanner)?.why, s.kept != null),
            DetailRow("연결 방법", wayText(s.via, near, timeLabel(flow.savedAt)), if (needsNearby(s.via, near)) "켜기" else null, label = "주변 기기 권한 켜기"),
            DetailRow(hidden, vault.desc, vault.action, vault.busy, label = vault.action?.let { "$hidden ${if (s.vaultOpen) "웹에서 잠그기" else it}" }),
            flow.keep,
        )
    }
    return last[0]!!
}

@Composable
private fun rememberActions(door: AppLinkDoor): PlateActions {
    val flow = door.flow
    val send = rememberTextSender()
    val auth = rememberDeviceAuth()
    val secure = rememberSecureAsk()
    val notice = LocalNotice.current
    val hidden = LocalAppCopy.current.hiddenProject
    val born = remember { longArrayOf(0L) }
    val stage = flow.stage
    remember(stage) { born[0] = System.currentTimeMillis() }
    val openVault by rememberUpdatedState {
        if (flow.status.vaultOpen) flow.closeVault()
        else if (secure()) auth.authenticate("웹에서 $hidden 열기") { r ->
            when (r) {
                AuthResult.Success -> flow.openVault()
                AuthResult.Cancelled -> Unit
                is AuthResult.Unavailable -> notice.show(r.message)
            }
        }
    }
    val share by rememberUpdatedState(send)
    return remember(door) {
        object : PlateActions {
            private fun early() = System.currentTimeMillis() - born[0] < GUARD
            override fun left() {
                if (early()) return
                if (flow.stage == LinkStage.Address || flow.stage == LinkStage.NoScanner) share("https://$WEB_ADDRESS") else flow.dismiss()
            }
            override fun right() {
                if (early()) return
                when (flow.stage) {
                    // 찾는 중에는 기억한 컴퓨터일 때만 눌린다: 기다리지 않고 스캔으로.
                    LinkStage.Address, LinkStage.NoScanner, LinkStage.Find -> flow.scan()
                    LinkStage.Failed -> flow.retry()
                    LinkStage.Ask -> door.accept()
                    LinkStage.Live, LinkStage.More -> flow.disconnect()
                    else -> Unit
                }
            }
            override fun openMore() { if (!early()) flow.start(true) }
            override fun dismiss() { if (!early()) flow.dismiss() }
            override fun way() = door.nearby.turnOn()
            override fun vault() = openVault()
            override fun keep(on: Boolean) = flow.turnKeep(on)
        }
    }
}

/** 종이 바닥에서 판을 띄울 높이: 제스처 막대, 판일 때는 자판도. 넓은 화면의 종이는 이미 제스처 막대 위에 있다. */
@Composable
private fun rememberFloor(host: PlateHost): (Float) -> Float {
    val density = LocalDensity.current
    val nav = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    val window = LocalWindowInfo.current
    return remember(density, nav, ime, window) {
        { bar ->
            val under = (window.containerSize.height - host.paper.bottom).coerceAtLeast(0)
            val n = (nav.getBottom(density) - under).coerceAtLeast(0).toFloat()
            val k = (ime.getBottom(density) - under).toFloat().coerceAtLeast(n)
            k + (n - k) * bar.coerceIn(0f, 1f)
        }
    }
}

/** 단계가 바뀔 때 함께 일어나는 일: 자판 내리기 · 짧은 떨림 · 끊김 알림. */
@Composable
private fun Told(door: AppLinkDoor) {
    val flow = door.flow
    val stage = flow.stage
    val notice = LocalNotice.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val was = remember { arrayOf(stage) }
    LaunchedEffect(stage) {
        val from = was[0]
        was[0] = stage
        if (stage.modal) keyboard?.hide()
        if (from != stage && (stage == LinkStage.Ask || (stage == LinkStage.Live && from == LinkStage.Join))) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        // 다시 잇기 시작하면 앞의 「끊김」은 지난 말이다.
        if (from == LinkStage.Off && stage != LinkStage.Off) notice.clear(CUT)
    }
    // 끊긴 사이 웹에 남아 있던 숨긴 프로젝트의 글: 제목 없이, 어떻게 하면 들어오는지만.
    val hidden = LocalAppCopy.current.hiddenProject
    val held = flow.status.channelOpen && flow.status.held > 0
    if (held) LaunchedEffect(Unit) { notice.show(heldNote(hidden)) }
    // 앱이 뒤에 있는 동안 끊겼으면 돌아왔을 때 알린다.
    val life by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (flow.cut && life.isAtLeast(Lifecycle.State.RESUMED)) LaunchedEffect(Unit) {
        notice.show(CUT, "다시 연결") { door.start() }
        flow.told()
    }
}
