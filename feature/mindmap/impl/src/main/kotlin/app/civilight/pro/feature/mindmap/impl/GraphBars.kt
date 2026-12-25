package app.civilight.pro.feature.mindmap.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.FloatAction
import app.civilight.pro.core.designsystem.FloatBar
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.rememberCvPresence
import kotlin.math.roundToInt

/** 막대와 판의 끝 사이. */
internal const val BAR_GAP = 16
/** 막대의 높이. */
internal const val BAR_H = 56

/** 고른 카드의 막대에서 하는 일. */
internal class CardActs(val open: (CardInfo) -> Unit, val page: (CardInfo) -> Unit)

/**
 * 고른 카드의 「열기 · 연결 · 더 보기」. 접은 화면은 판의 왼쪽 아래에 머물고, 펼친 화면([follow])은 카드 곁을 따라다닌다.
 * 다른 카드로 옮겨 갈 때 화면을 가로지르지 않는다 — 앞의 것에서 꺼지고 새 것에서 켜진다.
 */
@Composable
internal fun BoxScope.CardBar(g: Graph, follow: Boolean, acts: CardActs) {
    val card = g.card
    // 고칠 수 없으면 글 카드와 빈자리에는 할 일이 없으므로 막대도 없다.
    val want = card?.takeIf { !g.linking && g.writing == null && !g.kept.list && (g.canEdit || it.page != null || it.chapterId != null) }
    var last by remember { mutableStateOf(want) }
    val same = want != null && last?.let { it.id == want.id || !follow && it.kind == want.kind } == true
    if (same && last != want) last = want
    val node = g.state.node(want?.id)
    // 판 밖으로 나간 카드에는 막대도 없다.
    val seen by remember(node, follow) { derivedStateOf { node != null && !node.held && (!follow || node.now().overlaps(g.view.seen(), 0f)) } }
    val p = rememberCvPresence(same && seen, tween(CvMotion.IN), tween(CvMotion.OUT))
    LaunchedEffect(want, p.present) { if (want != null && !p.present) last = want }
    val shown = last ?: return
    if (!p.present) return
    val still = Cv.reducedMotion
    val at = g.state.node(shown.id)
    Box(
        Modifier.then(
            if (!follow || at == null) Modifier.align(Alignment.BottomStart).padding(BAR_GAP.dp)
            else Modifier.layout { m, c ->
                val bar = m.measure(Constraints(maxWidth = c.maxWidth))
                layout(c.maxWidth, c.maxHeight) {
                    val k = g.view.zoom * density; val gap = BAR_GAP.dp.roundToPx(); val off = 20.dp.toPx()
                    val x = (g.view.screenX(at.x) - bar.width / 2).roundToInt().coerceIn(gap, (c.maxWidth - bar.width - gap).coerceAtLeast(gap))
                    val y = g.view.screenY(at.y); val above = (y - at.hh * k - off - bar.height).roundToInt(); val below = (y + at.hh * k + off).roundToInt()
                    val low = y > c.maxHeight / 2f && below + bar.height + gap <= c.maxHeight || above < gap
                    bar.place(x, (if (low) below else above).coerceIn(gap, (c.maxHeight - bar.height - gap).coerceAtLeast(gap)))
                }
            },
        ).graphicsLayer { alpha = p.progress.coerceIn(0f, 1f); if (!still) translationY = 8.dp.toPx() * (1 - p.progress) },
    ) {
        FloatBar {
            val edit = g.canEdit
            when (shown.kind) {
                CardInfo.Kind.Lost -> if (edit) FloatAction("빼기", Ic.Close, { g.askRemove() })
                CardInfo.Kind.Text -> if (edit) { FloatAction("편집", Ic.Pen, { g.editText() }); FloatAction("연결", Ic.Link, { g.startLink() }) }
                else -> { FloatAction("열기", Ic.Full, { acts.open(shown) }); if (edit) FloatAction("연결", Ic.Link, { g.startLink() }) }
            }
            val more = buildList {
                if (shown.kind == CardInfo.Kind.Page && !g.isNote) add(MenuItem("전체 페이지로 이동", Ic.Right) { acts.page(shown) })
                if (edit && shown.kind != CardInfo.Kind.Lost) {
                    add(MenuItem("글 카드 붙이기", Ic.Text) { g.addText(link = shown.id) })
                    add(if (shown.isText) MenuItem("글 카드 삭제", Ic.Trash, danger = true) { g.askRemove() } else MenuItem("${g.word}에서 빼기", Ic.Close) { g.askRemove() })
                }
            }
            if (more.isNotEmpty()) Box {
                var open by remember { mutableStateOf(false) }
                IconBtn(Ic.More, "더 보기", { open = true })
                CvMenu(open, { open = false }, more)
            }
        }
    }
}

/** 고른 선의 이름표 아래에 뜨는 메뉴. */
@Composable
internal fun LineMenu(g: Graph) {
    val e = g.state.line(g.kept.line)
    var last by remember { mutableStateOf(e) }
    if (e != null) last = e
    val l = last ?: return
    val open = e != null && !g.kept.renaming && g.canEdit && !g.kept.list
    Box(Modifier.label(g, l) { 240f to 64f }) {
        CvMenu(open, { if (!g.kept.renaming) g.back() }, listOf(
            MenuItem("이름 변경", Ic.Pen) { g.startRename(l.line.id) },
            // 「서로」인 선에는 바꿀 방향이 없다.
            MenuItem("방향 전환", Ic.Swap, enabled = !l.line.mutual) { g.flip(l.line.id) },
            MenuItem("연결 끊기", Ic.Close, danger = true) { g.askCut(l.line.id) },
        ), title = "관계 메뉴")
    }
}

/**
 * 관계 이름을 그 자리에서 고친다. 이름표가 0.2초 동안 입력란(200 × 48)으로 커졌다가, 끝나면 다시 이름표로 줄어든다.
 * 완료 키와 바깥 누름은 저장, 뒤로 · Esc는 그만두기([Graph.back]).
 */
@Composable
internal fun NameField(g: Graph) {
    val now = g.state.line(g.kept.line)?.takeIf { g.kept.renaming && !g.kept.list }
    val still = Cv.reducedMotion; val c = Cv.colors
    // 입력란이 앉은 선. 줄어드는 동안에도 남는다.
    var at by remember { mutableStateOf(now) }
    val open = remember { Animatable(0f) }
    LaunchedEffect(now) {
        val spec = tween<Float>(if (still) 0 else NAME_MS)
        if (now != null) { if (at !== now) { at = now; open.snapTo(0f) }; g.state.hush(now.line.id); open.animateTo(1f, spec) }
        else if (at != null) { open.animateTo(0f, spec); at = null; g.state.hush(null) }
    }
    DisposableEffect(g) { onDispose { g.state.hush(null) } }
    val e = at ?: return
    val on = now === e
    val focus = remember { FocusRequester() }; val overlay = LocalOverlay.current
    var v by remember(e, on) { mutableStateOf(if (on) TextFieldValue(g.kept.label, TextRange(0, g.kept.label.length)) else TextFieldValue(g.called)) }
    LaunchedEffect(e, on) { if (on) focus.take(overlay) }
    // 이름표는 판의 배율을 따르고 입력란은 늘 같은 크기다. 그 사이를 잇는다.
    val q = open.value; val z = remember(e, on) { g.view.zoom }
    fun mix(a: Float, b: Float) = a * z + (b - a * z) * q
    val density = LocalDensity.current
    // 글자를 크게 쓰는 기기에서는 칸도 그만큼 높다.
    val tall = maxOf(48f, with(density) { Cv.type.input.lineHeight.toDp().value } + 8f)
    BasicTextField(
        v, { v = it; g.kept.label = it.text },
        Modifier.label(g, e) { mix(if (e.nameW > 0f) e.nameW else 48f, 200f) to mix(e.nameH, tall) }
            .graphicsLayer { alpha = if (e.nameW > 0f) 1f else q }
            .focusRequester(focus).onPreviewKeyEvent { k -> (k.type == KeyEventType.KeyDown && k.key == Key.Escape).also { if (it) g.back() } }
            .then(if (on) Modifier.semantics { contentDescription = "관계 이름" } else Modifier.clearAndSetSemantics {}),
        enabled = on, singleLine = true, cursorBrush = SolidColor(c.accent),
        textStyle = Cv.type.input.copy(fontSize = mix(13f, 17f).sp, color = c.on, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { g.endRename() }),
    ) { inner ->
        Box(
            Modifier.fillMaxSize().background(lerp(c.side, c.bg, q), CircleShape).border(2.dp, c.accent.copy(alpha = q), CircleShape).padding(horizontal = mix(6f, 16f).dp),
            Alignment.Center, propagateMinConstraints = true,
        ) { Box(Modifier.fillMaxWidth().wrapContentHeight(), propagateMinConstraints = true) { inner() } }
    }
}

private const val NAME_MS = 200

/** 선의 이름표 자리에 [size](dp)로. 판을 벗어나지 않는다. */
private fun Modifier.label(g: Graph, e: LineNode, size: () -> Pair<Float, Float>) = layout { m, c ->
    val (w, h) = size()
    val pw = w.dp.roundToPx().coerceAtMost(c.maxWidth); val ph = h.dp.roundToPx()
    val p = m.measure(Constraints.fixed(pw, ph))
    layout(p.width, p.height) {
        g.state.frame
        val q = e.shape()
        val x = g.view.screenX(q.x(e.at)); val y = g.view.screenY(q.y(e.at)); val gap = 8.dp.roundToPx()
        p.place((x - p.width / 2).roundToInt().coerceIn(gap, (g.view.w.toInt() - p.width - gap).coerceAtLeast(gap)), (y - p.height / 2).roundToInt())
    }
}

/** 잇는 동안의 안내. 막대가 있던 자리에 뜬다. */
@Composable
internal fun BoxScope.LinkHint(g: Graph) {
    val p = rememberCvPresence(g.linking && g.kept.to == null && !g.kept.list, tween(CvMotion.IN), tween(CvMotion.OUT))
    if (!p.present) return
    val still = Cv.reducedMotion
    Box(Modifier.align(Alignment.BottomStart).padding(BAR_GAP.dp).graphicsLayer { alpha = p.progress.coerceIn(0f, 1f); if (!still) translationY = 8.dp.toPx() * (1 - p.progress) }) {
        FloatBar {
            Text("연결할 카드 누르기", Modifier.padding(start = 16.dp, end = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Cv.type.plain, color = Cv.colors.on)
            QuietButton("취소", g::leaveLink, strong = true)
        }
    }
}

/** 판과 같은 크기로 겹친 자리. 빈 곳의 손가락은 아래의 판으로 간다. */
@Composable
internal fun PlateOver(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(modifier.fillMaxSize(), content = content)

