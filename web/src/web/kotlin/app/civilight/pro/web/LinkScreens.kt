package app.civilight.pro.web

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.brand.BookMark
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.PanelShape
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Spinner
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.effects.light.LightPalette
import app.civilight.pro.core.effects.light.LinkGlow
import app.civilight.pro.core.effects.light.LinkLight
import app.civilight.pro.core.effects.light.LocalLightPalette
import app.civilight.pro.core.model.LightColor
import kotlinx.coroutines.delay

/*
 * 앱 밖의 화면: 연결 전 · 연결하는 중 · 끊김. 앱과 같은 부품(시안 design/simple-system)만 쓰고, 단계가 바뀌어도
 * 책 · 제목 · QR 판 · 걸음 · 버튼의 자리는 그대로 둔다. 배경 빛은 없고, 이어지는 동안에만 QR 판 안에 단계 빛이 켜진다.
 */

/** 앱 밖에서도 앱과 같은 테마 · 빛의 색을 입힌다. */
@Composable
internal fun ThemeOf(c: AppContainer, content: @Composable () -> Unit) {
    val settings by c.settings.settings.collectAsState()
    val themes by c.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { c.themes.byId(settings.themeId) }
    val palette = when (settings.light) {
        LightColor.Book -> LightPalette.Book
        LightColor.Spectrum -> LightPalette.Spectrum
        LightColor.Off -> null
    }
    CivilightTheme(tokens, isDark(settings.darkMode)) { CompositionLocalProvider(LocalLightPalette provides palette, content = content) }
}

/** 지금 바탕색을 브라우저 창에도 입히고 적어 둔다. 다음에 열 때 index.html이 그 색으로 시작해 번쩍이지 않는다. */
@Composable
internal fun PageLook() {
    val c = Cv.colors
    LaunchedEffect(c) { keepLook(hex(c.bg), hex(c.sub)) }
}

private fun hex(c: Color) = "#" + (c.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')
private fun keepLook(bg: String, sub: String): Unit = js("window.civilightLook && window.civilightLook(bg, sub, true)")

/**
 * 연결 전 · 끊김 화면. 이어지면 「연결됨」을 잠깐 보이고 그 밑에 이미 그려진 앱 위에서 걷힌다. 끊기면 바로 덮는다.
 */
@Composable
internal fun LinkCover(model: PhoneLinkModel) {
    val phase = model.phase
    val linked = phase is LinkPhase.Connected
    val seen = remember { Animatable(1f) }
    var gone by remember { mutableStateOf(false) }
    val calm = Cv.reducedMotion
    LaunchedEffect(linked) {
        gone = false
        if (!linked) { seen.snapTo(1f); return@LaunchedEffect }
        delay(JOINED_MS)
        if (calm) seen.snapTo(0f) else seen.animateTo(0f, tween(CvMotion.OUT + 80))
        gone = true
    }
    if (linked && gone) return
    // 이 화면이 떠 있는 동안 기억하고 있던 휴대폰. 지운 뒤에도 그 줄의 자리는 남긴다.
    val shown = remember(linked) { mutableStateListOf<KeptPhones.Phone>() }
    for (p in model.keptPhones) if (shown.none { it.id == p.id }) shown += p
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = if (linked) seen.value else 1f }.background(Cv.colors.bg)
            // 걷히기 전에는 밑의 앱이 눌리지 않게.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        CvSwap(phase, Modifier.fillMaxSize(), Alignment.TopCenter, key = { it is LinkPhase.Lost }) { p ->
            if (p is LinkPhase.Lost) LostPage(model, p, shown.size) else ConnectPage(model, p, shown)
        }
    }
}

/** 가운데 한 칸. 두 화면의 높이를 같게 잡아 책과 제목이 같은 자리에 온다(기억한 휴대폰의 줄만큼은 함께 길어진다). 창이 낮으면 넘긴다. */
@Composable
private fun LinkPage(title: String, foot: String, phones: Int, content: @Composable ColumnScope.() -> Unit) {
    val c = Cv.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = PAGE + KEPT_ROW * phones), horizontalAlignment = Alignment.CenterHorizontally) {
            BookMark(Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text(title, Modifier.semantics { heading() }, style = Cv.type.title, color = c.on, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Column(Modifier.width(PLATE), content = content)
            Spacer(Modifier.height(24.dp))
            Text(foot, style = Cv.type.caption, color = c.sub, textAlign = TextAlign.Center)
        }
    }
}

// ── 연결 전 · 연결하는 중 ──

/** QR 판에 보일 것. [key]가 같으면 바꾸어 그리지 않는다. */
private sealed interface Face {
    val key: Any
    data class Qr(val text: String) : Face { override val key get() = text }
    data class Busy(val title: String, val note: String) : Face { override val key get() = title + note }
    data class Done(val title: String) : Face { override val key get() = "done" }
    data class Fail(val title: String, val note: String) : Face { override val key get() = title }
}

private fun faceOf(p: LinkPhase): Face = when (p) {
    is LinkPhase.Waiting -> when {
        p.qr != null -> Face.Qr(p.qr)
        p.relayFailed -> Face.Fail("인터넷 없음", "와이파이나 모바일 데이터 확인")
        else -> Face.Busy("QR 준비 중", "")
    }
    is LinkPhase.Connecting -> Face.Busy(p.device, if (p.loading) "프로젝트 받는 중" else "연결하는 중")
    is LinkPhase.Connected -> Face.Done(p.device)
    is LinkPhase.Lost -> Face.Busy("", "")
}

@Composable
private fun ConnectPage(model: PhoneLinkModel, phase: LinkPhase, phones: List<KeptPhones.Phone>) = LinkPage(
    "휴대폰과 연결",
    when {
        // 끊긴 뒤 「다시 연결」로 온 화면: 창 안에만 있는 글을 계속 밝힌다.
        phase !is LinkPhase.Connected && model.unreached > 0 -> "휴대폰에 닿지 않은 파일 ${model.unreached}개 · 창을 닫으면 사라짐"
        phase !is LinkPhase.Connected && model.drafting -> "입력 칸에 쓰던 글 있음 · 창을 닫으면 사라짐"
        model.keptPhones.isEmpty() -> "글은 휴대폰에만 저장 · 이 브라우저에는 남지 않음"
        else -> "글은 휴대폰에만 저장 · 이 브라우저에는 연결 열쇠만 남음"
    },
    phones.size,
) {
    val waiting = phase as? LinkPhase.Waiting
    QrPlate(
        faceOf(phase),
        when (phase) { is LinkPhase.Connecting -> LinkGlow.Join; is LinkPhase.Connected -> LinkGlow.Live; else -> LinkGlow.Off },
    )
    Spacer(Modifier.height(20.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Step(1, "휴대폰에서 Civilight 열기")
        Step(2, "「웹 연결」 누르기", "메인 홈 위 또는 더 보기")
        Step(3, if (model.keptPhones.isEmpty()) "이 QR 스캔" else "이 컴퓨터 누르기 또는 QR 스캔")
    }
    Spacer(Modifier.height(20.dp))
    // 까닭 한 줄과 할 일 하나. 글이 없을 때에도 버튼은 같은 자리에 있다.
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            val why = when { waiting?.declined == true -> "휴대폰에서 취소함"; waiting?.connectFailed == true -> "연결하지 못함"; else -> null }
            if (why != null) Text(why, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Cv.type.item, color = Cv.colors.on)
            if (waiting?.qr != null) Countdown(waiting.expiresAt)
        }
        SecondaryButton(
            if (waiting?.relayFailed == true) "다시 시도" else "새 QR", model::renew,
            enabled = waiting != null && (waiting.qr != null || waiting.relayFailed), alternatives = listOf("새 QR", "다시 시도"),
        )
    }
    for (p in phones) KeptRow(p.device, still = model.keptPhones.any { it.id == p.id }, enabled = waiting != null) { model.forget(p.id) }
}

/** 스캔 없이 들어올 수 있는 휴대폰. 지우면 글만 바뀌고 줄은 남는다. */
@Composable
private fun KeptRow(device: String, still: Boolean, enabled: Boolean, onForget: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(KEPT_ROW), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(device, style = Cv.type.item, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (still) "기억한 휴대폰 · 스캔 없이 연결" else "지움 · 다음에는 QR 스캔", style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (still) RowAction("지우기", onForget, enabled = enabled, description = "$device 기억 지우기")
    }
}

@Composable
private fun Step(n: Int, text: String, desc: String? = null) {
    val c = Cv.colors
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(24.dp).background(c.fill, CircleShape), contentAlignment = Alignment.Center) { Text("$n", style = Cv.type.caption, color = c.on) }
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Text(text, style = Cv.type.item, color = c.on)
            if (desc != null) Text(desc, style = Cv.type.caption, color = c.sub)
        }
    }
}

/** 새 QR로 바뀔 때까지. 숫자의 폭을 같게 해 초마다 글이 흔들리지 않는다. */
@Composable
private fun Countdown(expiresAt: Double) {
    var now by remember { mutableStateOf(nowMs()) }
    LaunchedEffect(expiresAt) { while (true) { now = nowMs(); delay(1000) } }
    val left = ((expiresAt - now) / 1000).toInt().coerceAtLeast(0)
    Text("${left / 60}:${(left % 60).toString().padStart(2, '0')} 뒤 새 QR", style = Cv.type.caption.copy(fontFeatureSettings = "tnum"), color = Cv.colors.sub)
}

/** QR이 놓이는 판. 이어지는 동안에는 QR이 걷히고 그 자리에 휴대폰 이름과 단계가 온다. */
@Composable
private fun QrPlate(face: Face, glow: LinkGlow) {
    val c = Cv.colors
    val t = Cv.type
    Box(Modifier.size(PLATE).background(c.fill, PanelShape), contentAlignment = Alignment.Center) {
        LinkLight(glow, PanelShape, Modifier.matchParentSize())
        CvSwap(face, Modifier.fillMaxSize(), key = { it.key }) { f ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (f is Face.Qr) QrTile(f.text)
                else Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (f) { is Face.Busy -> Spinner(size = 24.dp); is Face.Done -> Icon(Ic.Check, null, Modifier.size(24.dp), tint = c.on); else -> Icon(Ic.Alert, null, Modifier.size(24.dp), tint = c.on) }
                    Spacer(Modifier.height(12.dp))
                    val (title, note) = when (f) { is Face.Busy -> f.title to f.note; is Face.Done -> f.title to "연결됨"; is Face.Fail -> f.title to f.note; is Face.Qr -> "" to "" }
                    Text(title, style = t.section, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (note.isNotEmpty()) Text(note, style = t.caption, color = c.sub, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** 시험용: 그린 QR 칸을 연결 층에 남겨 둔다(브라우저 바코드 읽기로 확인). */
private fun setDebugMatrix(rows: String): Unit = js("void (CivLink.debug.on && (CivLink.debug.qrMatrix = rows))")

/** QR: 흰 바탕 · 검은 칸, 가장자리 4칸 여백. 어두운 화면에서도 카메라가 읽도록 늘 흰 판이다. */
@Composable
private fun QrTile(text: String) {
    val qr = remember(text) {
        QrCode.encode(text).also { q -> setDebugMatrix((0 until q.size).joinToString("\n") { y -> (0 until q.size).joinToString("") { x -> if (q[x, y]) "1" else "0" } }) }
    }
    Canvas(Modifier.size(240.dp).background(Color.White, RoundedCornerShape(12.dp)).semantics { contentDescription = "휴대폰으로 스캔할 QR" }) {
        val cell = size.minDimension / (qr.size + 8)
        for (y in 0 until qr.size) for (x in 0 until qr.size) if (qr[x, y]) {
            drawRect(Color(0xFF111111), Offset((x + 4) * cell, (y + 4) * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

// ── 끊김 ──

@Composable
private fun LostPage(model: PhoneLinkModel, phase: LinkPhase.Lost, phones: Int) = LinkPage(
    "휴대폰과 연결이 끊김", if (model.kept) "${phase.device} · 휴대폰에서 이 컴퓨터를 눌러도 이어짐" else phase.device, phones,
) {
    val left = phase.pending
    val safe = left == 0 && !phase.drafting
    FillCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(horizontal = 16.dp, vertical = 16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RowIcon(if (safe) Ic.Check else Ic.Alert)
            Column(Modifier.weight(1f)) {
                Text(
                    when { left > 0 -> "휴대폰에 닿지 않은 파일 ${left}개"; phase.drafting -> "입력 칸에 쓰던 글 있음"; else -> "고친 글은 모두 휴대폰에 저장됨" },
                    style = Cv.type.item, color = Cv.colors.on,
                )
                if (!safe) {
                    Text(if (left > 0) "다시 연결하면 이어서 보냄" else "다시 연결하면 입력 칸에 그대로", style = Cv.type.caption, color = Cv.colors.sub)
                    Text("창을 닫으면 사라짐", style = Cv.type.caption, color = Cv.colors.sub)
                }
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("다시 연결", model::reconnect, Modifier.fillMaxWidth())
}

private val PLATE = 288.dp
/** 두 화면의 높이. 「연결 전」의 내용(656쯤)보다 작으면 끊길 때 책과 제목이 내려앉는다. */
private val PAGE = 664.dp
/** 기억한 휴대폰 한 줄. */
private val KEPT_ROW = 64.dp
/** 이어진 것을 알아볼 만큼. */
private const val JOINED_MS = 900L
