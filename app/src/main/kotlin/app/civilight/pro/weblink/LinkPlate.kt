package app.civilight.pro.weblink

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSwitch
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.PanelShape
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.floating
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.LinkGlow
import app.civilight.pro.core.effects.light.LinkLight
import kotlin.math.roundToInt

/** 자세히의 한 줄. */
@Immutable
internal data class DetailRow(val name: String, val desc: String, val action: String? = null, val busy: Boolean = false, val label: String? = null)

/** 판이 지금 보일 것 한 장. 판이 내려가는 동안에는 마지막 것을 그대로 쓴다. */
@Immutable
internal data class PlateLook(val stage: LinkStage, val words: LinkWords, val way: DetailRow, val vault: DetailRow, val keep: Boolean = false)

/** 판에서 누르는 것. */
internal interface PlateActions {
    fun left()
    fun right()
    fun openMore()
    fun dismiss()
    fun way()
    fun vault()
    fun keep(on: Boolean)
}

private fun glowOf(s: LinkStage): LinkGlow = when (s) {
    LinkStage.Off, LinkStage.Address, LinkStage.Fetching, LinkStage.NoScanner -> LinkGlow.Off
    LinkStage.Find -> LinkGlow.Find
    LinkStage.Ask -> LinkGlow.Ask
    LinkStage.Join -> LinkGlow.Join
    LinkStage.Failed -> LinkGlow.Fail
    LinkStage.Live, LinkStage.More -> LinkGlow.Live
}

/**
 * 판 하나. 단계가 바뀌어도 이름 · 설명 · 버튼의 자리는 같고, 이어지면 막대가 되어 아래에 앉는다.
 * [paper] = 이 판을 그리는 곳에서 본 종이의 자리(판은 늘 종이의 가운데 아래에 놓인다), [floor] = 종이 바닥에서 띄울 만큼(제스처 막대, 막대가 아니면 자판도).
 */
@Composable
internal fun LinkPlate(look: PlateLook, sizes: PlateSizes, motion: PlateMotion, act: PlateActions, paper: () -> IntRect, floor: (live: Boolean) -> Float) {
    val c = Cv.colors
    Layout(
        content = {
            Box(
                Modifier.graphicsLayer { alpha = motion.alpha.value.coerceIn(0f, 1f) }
                    .drawBehind {
                        val l = 1.dp.toPx()
                        drawRoundRect(c.line, Offset(-l, -l), Size(size.width + l * 2, size.height + l * 2), CornerRadius(29.dp.toPx()))
                    }
                    .floating(PanelShape, c.sheet).clip(PanelShape)
                    .pointerInput(Unit) { detectTapGestures {} }
                    .semantics {
                        isTraversalGroup = true
                        paneTitle = "웹 연결"
                        if (look.stage.modal) dismiss { act.dismiss(); true }
                    },
            ) { PlateBody(look, sizes, act) }
        },
        modifier = Modifier.fillMaxSize(),
    ) { ms, cons ->
        val p = paper()
        if (p.isEmpty) return@Layout layout(cons.maxWidth, cons.maxHeight) {}
        val live = look.stage == LinkStage.Live
        val w = if (live) sizes.barW else sizes.panelW
        val h = if (live) sizes.barH else sizes.panelHeight(look.stage)
        val bottom = floor(live) + if (live) sizes.barBottom else 8.dp.toPx()
        val it = ms.first().measure(Constraints.fixed(w.roundToInt().coerceAtLeast(0), h.roundToInt().coerceAtLeast(0)))
        layout(cons.maxWidth, cons.maxHeight) {
            it.place(p.left + ((p.width - w) / 2).roundToInt(), (p.bottom - bottom - h + (h + bottom + 24.dp.toPx()) * motion.sink.value).roundToInt())
        }
    }
}

@Composable
private fun PlateBody(look: PlateLook, sizes: PlateSizes, act: PlateActions) {
    val c = Cv.colors
    val stage = look.stage
    val live = stage == LinkStage.Live
    Box(Modifier.fillMaxSize()) {
        LinkLight(glowOf(stage), PanelShape, Modifier.matchParentSize())
        key(stage) { if (live) BarText(look, sizes, act::openMore) else PanelText(look, sizes, act) }
        Box(
            Modifier.offset { if (live) IntOffset(8.dp.roundToPx(), sizes.discInBar.roundToInt()) else IntOffset(24.dp.roundToPx(), 24.dp.roundToPx()) }
                .size(48.dp).background(c.fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(if (stage == LinkStage.Failed || stage == LinkStage.NoScanner) Ic.Alert else Ic.Globe, null, Modifier.size(24.dp), tint = c.on) }
        if (!live) LeftButton(look, sizes, act::left)
        RightButton(look, sizes, live, act::right)
    }
}

/** 이름 · 한 줄 · 설명(확인에서는 그 아래에 「이 컴퓨터 기억」, 자세히에서는 대신 두 줄). */
@Composable
private fun PanelText(look: PlateLook, sizes: PlateSizes, act: PlateActions) {
    val c = Cv.colors
    val t = Cv.type
    val more = look.stage == LinkStage.More
    val ask = look.stage == LinkStage.Ask
    val lines = if (sizes.big) 2 else 1
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 24.dp).padding(bottom = sizes.footDp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.size(48.dp))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; heading() }) {
                Text(look.words.title, style = t.heading, color = c.on, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(look.words.who, style = sizes.whoStyle, color = c.sub, maxLines = lines, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (more) { InfoRow(look.way, lines, act::way); InfoRow(look.vault, lines, act::vault) }
            else Text(rememberParted(look.words.note, t.note, sizes.panelW), Modifier.fillMaxWidth().heightIn(min = if (ask) NOTE_MIN else 0.dp), style = t.note, color = c.sub)
            if (ask && WEB_KEEPS) { Spacer(Modifier.size(16.dp)); KeepRow(look.keep, act::keep) }
        }
    }
}

/** 두 마디(「… · …」)가 한 줄에 안 들어가면 마디 가운데가 아니라 점 앞에서 줄을 나눈다. */
@Composable
private fun rememberParted(note: String, style: TextStyle, panelW: Float): String {
    val measurer = rememberTextMeasurer(3)
    val density = LocalDensity.current
    return remember(note, style, panelW, density) {
        val room = panelW - with(density) { 48.dp.toPx() }
        fun fits(t: String) = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width <= room
        val at = note.indexOf(" · ")
        if (at < 0 || fits(note) || !fits(note.take(at)) || !fits(note.substring(at + 1))) note else note.take(at) + "\n" + note.substring(at + 1)
    }
}

@Composable
private fun InfoRow(row: DetailRow, lines: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = ROW_GAP), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(row.name, style = Cv.type.item, color = Cv.colors.on, maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(row.desc, style = Cv.type.caption, color = Cv.colors.sub, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        if (row.action != null) RowAction(row.action, onClick, enabled = !row.busy, description = row.label)
    }
}

/** 확인 판의 스위치. 켠 컴퓨터만 기억한다. 글이 커도 까닭이 잘리지 않게 줄을 나눈다. */
@Composable
private fun KeepRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.bleed(12.dp).fillMaxWidth().tap(RowShape, { onChange(!on) }, role = Role.Switch, source = source).semantics { stateDescription = if (on) "켜짐" else "꺼짐" }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(KEEP, style = Cv.type.item, color = Cv.colors.on)
            Text(KEEP_NOTE, style = Cv.type.caption, color = Cv.colors.sub)
        }
        CvSwitch(on, onChange = onChange)
    }
}

/** 막대의 글. 빛이 글의 바닥까지 오므로 둘 다 본문 색으로 적는다. 누르면 자세히. */
@Composable
private fun BarText(look: PlateLook, sizes: PlateSizes, onClick: () -> Unit) {
    val c = Cv.colors
    val lines = if (sizes.big) 2 else 1
    Box(
        Modifier.fillMaxSize().padding(start = 8.dp, end = sizes.barButtonDp + 16.dp, top = 4.dp, bottom = 4.dp)
            .tap(PanelShape, onClick, label = "자세히").padding(start = 60.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(look.words.title, style = Cv.type.strong, color = c.on, maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(look.words.who, style = Cv.type.caption, color = c.on, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 취소 · 닫기 · 주소 보내기. 판의 어느 단계에서나 왼쪽 같은 자리. 막대에는 없다. */
@Composable
private fun LeftButton(look: PlateLook, sizes: PlateSizes, onClick: () -> Unit) = Foot(sizes, live = false, end = false) {
    SecondaryButton(look.words.left, onClick, Modifier.fillMaxSize(), alternatives = listOf(look.words.left))
}

/** 할 일 하나. 판에서는 오른쪽 절반, 막대에서는 「연결 끊기」만 한 폭. 누를 수 없을 때와, 기다리면 되는 단계(찾는 중 · 막대)에서는 옅은 면. */
@Composable
private fun RightButton(look: PlateLook, sizes: PlateSizes, live: Boolean, onClick: () -> Unit) {
    val c = Cv.colors
    val ready = look.words.ready
    val ink = ready && !live && look.stage != LinkStage.Find
    Foot(sizes, live, end = true) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(if (ink) c.on else c.fill).tap(CircleShape, onClick, ready, onInk = ink), contentAlignment = Alignment.Center) {
            Text(
                look.words.right, Modifier.padding(horizontal = 20.dp), style = if (ink) Cv.type.strong else Cv.type.item, color = if (ink) c.inv else if (ready) c.on else c.sub,
                maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 판의 아래 두 자리. 막대([live])에서는 오른쪽 하나뿐이고 폭과 여백이 다르다. */
@Composable
private fun Foot(sizes: PlateSizes, live: Boolean, end: Boolean, content: @Composable () -> Unit) = Layout({ Box { content() } }, Modifier.fillMaxSize()) { ms, cons ->
    val pad = (if (live) 8.dp else 24.dp).toPx()
    val w = (if (live) sizes.barButtonW else (cons.maxWidth - 56.dp.toPx()) / 2).coerceAtLeast(0f)
    val h = if (live) sizes.barButtonH else sizes.buttonH
    val bottom = if (live) (sizes.barH - sizes.barButtonH) / 2 else 24.dp.toPx()
    val p = ms.first().measure(Constraints.fixed(w.roundToInt(), h.roundToInt()))
    layout(cons.maxWidth, cons.maxHeight) { p.place((if (end) cons.maxWidth - pad - w else pad).roundToInt(), (cons.maxHeight - bottom - h).roundToInt()) }
}
