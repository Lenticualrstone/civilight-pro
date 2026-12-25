package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.BlockType
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 블록의 글씨. */
@Composable
internal fun BlockType.style(): TextStyle = when (this) { BlockType.Dialogue -> Cv.type.body; BlockType.Direction -> Cv.type.direction; BlockType.Scene -> Cv.type.scene }

/** 끝난 자리까지 아직 남은 만큼. 자리가 도중에 또 바뀌어도 보이던 데서 이어진다. */
private class Slip(private val scope: CoroutineScope) {
    var now by mutableFloatStateOf(0f); private set
    private var speed = 0f
    private var job: Job? = null
    /** 재는 자리에서 부르므로 남은 몫은 기다리지 않고 바로 적는다 — 한 장면이라도 새 자리에서 번쩍이지 않게. */
    fun go(from: Float, spec: FiniteAnimationSpec<Float>, wait: Long = 0, keep: Boolean = true) {
        if (from == 0f && now == 0f) return
        job?.cancel()
        now = from
        val v = if (wait > 0 || !keep) 0f else speed
        job = scope.launch { if (wait > 0) delay(wait); animate(from, 0f, v, spec) { x, s -> now = x; speed = s }; speed = 0f }
    }
}

/** 블록의 표(말풍선 · 세로줄 · 가로줄)와 글이 놓인 자리, 그리고 새 자리로 옮겨 가는 중인 것. 좌표는 몸의 왼쪽 위 기준 px. */
@Stable
internal class BodyMotion(scope: CoroutineScope) {
    /** 앉을 자리. */
    var mark by mutableStateOf(Rect.Zero); private set
    var ink by mutableStateOf(Rect.Zero); private set
    /** 얼굴이 있는가(이어진 대사 · 지침 · 장면에는 없다). */
    var head = false; private set
    var spot: LayoutCoordinates? = null

    private var type: BlockType? = null
    private var line = 0f
    private val x = Slip(scope); private val y = Slip(scope); private val w = Slip(scope); private val h = Slip(scope)
    private val tx = Slip(scope); private val ty = Slip(scope); private val zoom = Slip(scope)

    /** 지금 보이는 표. */
    val shown: Rect get() = mark.let { m -> Rect(Offset(m.left + x.now, m.top + y.now), Size((m.width + w.now).coerceAtLeast(0f), (m.height + h.now).coerceAtLeast(0f))) }
    val textX: Float get() = tx.now
    val textY: Float get() = ty.now
    val textZoom: Float get() = 1f + zoom.now

    /** 재는 자리에서 부른다: 같은 장면 안에서 앞 모습의 자리를 이어받아야 번쩍이지 않는다. */
    fun sit(type: BlockType, head: Boolean, mark: Rect, ink: Rect, line: Float, calm: Boolean) = Snapshot.withoutReadObservation {
        val was = this.type
        val turned = was != null && was != type
        if (!calm && was != null && (turned || head != this.head)) {
            val s = shown; val base = CvMotion.normal(0.5f)
            tx.go(this.ink.left + tx.now - ink.left, base); ty.go(this.ink.top + ty.now - ink.top, base)
            if (turned) {
                zoom.go(textZoom * this.line / line - 1f, CvMotion.normal(0.001f), keep = false)
                val m = turnOf(was, type)
                fun spec(slow: Boolean, fast: Boolean) = if (fast) CvMotion.quick(0.5f) else if (slow) CvMotion.slow(0.5f) else base
                x.go(s.left - mark.left, base, m.wait); y.go(s.top - mark.top, base, m.wait)
                w.go(s.width - mark.width, spec(m.slow, m.wideFirst), if (m.wideFirst) 0 else m.wait)
                h.go(s.height - mark.height, spec(m.slow, m.tallFirst || m.quickTall), if (m.tallFirst) 0 else m.wait)
            } else { x.go(s.left - mark.left, base); y.go(s.top - mark.top, base) }
        }
        this.type = type; this.head = head; this.mark = mark; this.ink = ink; this.line = line
    }

    /** 얼굴이 앉는 자리(창 기준). 얼굴이 없는 블록이면 null. */
    fun face(size: Float): Rect? = if (head) window(Rect(0f, 0f, size, size)) else null

    /** 몸의 왼쪽 위(창 기준). */
    fun corner(): Offset? = spot?.takeIf { it.isAttached }?.localToWindow(Offset.Zero)
    fun window(r: Rect): Rect? = spot?.takeIf { it.isAttached }?.let { Rect(it.localToWindow(r.topLeft), it.localToWindow(r.bottomRight)) }
}

/**
 * 종류가 바뀔 때 표가 옮겨 가는 차례. 말풍선은 느리게 좁아져 줄이 되고, 줄에서 말풍선은 높이부터 부푼다.
 * 줄에서 줄로 갈 때는 먼저 짧아진 뒤([wait]) 옮겨 가며 뻗는다 — 도중에 큰 네모로 보이지 않게.
 */
internal data class Turn(val slow: Boolean = false, val quickTall: Boolean = false, val wideFirst: Boolean = false, val tallFirst: Boolean = false, val wait: Long = 0)

internal fun turnOf(from: BlockType, to: BlockType): Turn = when {
    from == BlockType.Dialogue -> Turn(slow = true)
    to == BlockType.Dialogue -> Turn(quickTall = true)
    to == BlockType.Scene -> Turn(tallFirst = true, wait = 70)
    else -> Turn(wideFirst = true, wait = 110)
}

/** 표의 모양. 말풍선일 때 왼쪽 위만 4, 나머지는 20. 가는 줄이 되면 저절로 반원이 된다. */
internal fun markOutline(r: Rect, bubble: Boolean, density: Density): RoundRect = with(density) {
    val most = minOf(r.width, r.height) / 2
    val big = CornerRadius((if (bubble) 20.dp.toPx() else 1.dp.toPx()).coerceAtMost(most))
    RoundRect(r, if (bubble) CornerRadius(4.dp.toPx().coerceAtMost(most)) else big, big, big, big)
}

/** 테두리 빛이 타는 모양: 대사는 말풍선, 나머지는 글. */
private class LightShape(private val m: BodyMotion, private val bubble: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (bubble) Outline.Rounded(markOutline(m.mark, true, density))
        else Outline.Rounded(RoundRect(Rect(m.ink.left, m.ink.top, size.width, m.ink.bottom), CornerRadius(with(density) { 12.dp.toPx() })))
}

/** 색 하나가 지금 보이는 색에서 이어 바뀐다. 그릴 때만 읽으므로 바뀌는 동안에도 글을 다시 재지 않는다. */
@Stable
private class Hue(c: Color) {
    var from = c; var to = c
    var turn = 0
    var at by mutableFloatStateOf(1f)
    val now: Color get() = lerp(from, to, at)
}

@Composable
private fun hue(c: Color, ms: Int): Hue {
    val calm = Cv.reducedMotion
    val h = remember { Hue(c) }
    if (h.to != c) { if (calm) { h.to = c; h.at = 1f } else { h.from = h.now; h.to = c; h.at = 0f; h.turn++ } }
    if (h.turn > 0) LaunchedEffect(h, h.turn) { animate(h.at, 1f, animationSpec = tween(ms)) { v, _ -> h.at = v } }
    return h
}

@Composable
internal fun rememberBodyMotion(): BodyMotion { val scope = rememberCoroutineScope(); return remember { BodyMotion(scope) } }

/**
 * 블록의 몸: 얼굴 · 이름 · 표 · 글. 세 종류가 같은 레이아웃 하나라서, 종류나 화자를 바꾸면 표와 글과 색이 있던 자리에서 이어진다.
 * [coming] = 입력란에서 글이 날아오는 중([SendFlight]): 글은 닿을 때까지 비워 두고 얼굴과 줄이 먼저 나타난다.
 * [oldFace] = 고른 얼굴이 날아오는 중([FaceFlight]): 닿을 때까지 앞 얼굴로 있는다.
 */
@Composable
internal fun BlockBody(
    line: Line, who: Speaker, links: Links, modifier: Modifier = Modifier, motion: BodyMotion = rememberBodyMotion(), light: Int = 0,
    coming: Boolean = false, oldFace: Boolean = false, oneLine: Boolean = false, onFace: (() -> Unit)? = null,
) {
    val c = Cv.colors
    val calm = Cv.reducedMotion
    val b = line.block
    val talk = b.type == BlockType.Dialogue
    val style = b.type.style()
    val bubble = hue(who.tone.container, 260)
    val rule = hue(if (b.type == BlockType.Scene) c.on else c.edge, 200)
    val color = hue(if (b.type == BlockType.Direction) c.sub else c.on, 200)
    // 얼굴과 이름은 말풍선이 되고 나서(150), 또는 글이 닿을 무렵(170) 나타난다. 사라질 때는 바로.
    val seen = remember { Animatable(if (line.head && !coming) 1f else 0f) }
    val was = remember { arrayOf(b.type) }
    LaunchedEffect(line.head) {
        val turned = was[0] != b.type
        was[0] = b.type
        if (calm) seen.snapTo(if (line.head) 1f else 0f)
        else if (line.head) { if (seen.value < 1f) { delay(if (coming) 170 else if (turned) 150 else 0); seen.animateTo(1f, CvMotion.normal(0.001f)) } } else seen.animateTo(0f, tween(CvMotion.OUT))
    }
    LaunchedEffect(b.type) { was[0] = b.type }
    val stroke = remember { Animatable(if (coming) 0f else 1f) }
    LaunchedEffect(coming, talk) { if (!coming) stroke.snapTo(1f) else if (!talk) { delay(110); stroke.animateTo(1f, CvMotion.quick(0.001f)) } }
    val shape = remember(motion, talk) { LightShape(motion, talk) }
    val fading by remember { derivedStateOf { seen.value > 0f } }

    Layout(
        content = {
            if (line.head || fading) {
                val face = remember { arrayOf(who) }
                if (!oldFace) face[0] = who
                Box((if (onFace == null || !line.head) Modifier else Modifier.tap(CircleShape, onFace, label = "화자 변경").semantics { contentDescription = "화자 ${who.name}" }).layoutId("얼굴")) { SpeakerFace(face[0]) }
                NameLabel(who, Modifier.layoutId("이름"))
            }
            BlockText(b.text, links, style, { color.now }, Modifier.layoutId("글"), oneLine)
        },
        modifier = modifier.onPlaced { motion.spot = it }.landingLight(light, shape, pad = if (talk) DpSize.Zero else DpSize(12.dp, 6.dp)).drawBehind {
            // 말풍선은 날아온 면이 닿는 그 장면에 이어받는다.
            val a = if (talk) (if (coming) 0f else 1f) else stroke.value
            if (a == 0f) return@drawBehind
            val r = motion.shown
            // 가는 줄은 줄의 색, 두꺼워지면 말풍선의 색.
            val thick = ((minOf(r.width, r.height) - 2.dp.toPx()) / 4.dp.toPx()).coerceIn(0f, 1f)
            drawOutline(Outline.Rounded(markOutline(r, thick > 0f, this)), lerp(rule.now, bubble.now, thick), alpha = a)
        },
    ) { ms, cons ->
        val free = Constraints(maxWidth = cons.maxWidth)
        val face = ms.firstOrNull { it.layoutId == "얼굴" }?.measure(free)
        val left = (if (b.type == BlockType.Scene) 0.dp else 48.dp).roundToPx()
        val name = ms.firstOrNull { it.layoutId == "이름" }?.measure(Constraints(maxWidth = (cons.maxWidth - 48.dp.roundToPx()).coerceAtLeast(0)))
        val padX = (if (talk) 16.dp else 0.dp).roundToPx()
        val text = ms.first { it.layoutId == "글" }.measure(Constraints(maxWidth = (cons.maxWidth - left - padX * 2).coerceAtLeast(0)))
        val top = if (line.head) (name?.height ?: 0) + 4.dp.roundToPx() else 0
        val textY = when (b.type) { BlockType.Dialogue -> top + 8.dp.roundToPx(); BlockType.Direction -> 0; BlockType.Scene -> 12.dp.roundToPx() }
        val tall = when (b.type) {
            BlockType.Dialogue -> maxOf(if (line.head) 36.dp.roundToPx() else 0, textY + text.height + 8.dp.roundToPx())
            else -> textY + text.height
        }
        val ink = Rect(Offset((left + padX).toFloat(), textY.toFloat()), Size(text.width.toFloat(), text.height.toFloat()))
        val mark = when (b.type) {
            BlockType.Dialogue -> Rect(left.toFloat(), top.toFloat(), ink.right + padX, textY + text.height + 8.dp.toPx())
            BlockType.Direction -> Rect(17.dp.toPx(), 0f, 19.dp.toPx(), tall.toFloat())
            BlockType.Scene -> Rect(0f, 0f, cons.maxWidth.toFloat(), 1.dp.toPx().coerceAtLeast(1f))
        }
        motion.sit(b.type, line.head, mark, ink, style.lineHeight.toPx(), calm)
        layout(cons.maxWidth, tall) {
            face?.placeWithLayer(0, 0) { val s = seen.value; alpha = s.coerceIn(0f, 1f); val z = if (calm) 1f else 0.8f + 0.2f * s; scaleX = z; scaleY = z }
            name?.placeWithLayer(48.dp.roundToPx(), 0) { alpha = seen.value.coerceIn(0f, 1f) }
            text.placeWithLayer(ink.left.roundToInt(), ink.top.roundToInt()) {
                alpha = if (coming) 0f else 1f
                translationX = motion.textX; translationY = motion.textY
                transformOrigin = TransformOrigin(0f, 0f); scaleX = motion.textZoom; scaleY = scaleX
            }
        }
    }
}

/** 말풍선 위의 이름. 화자가 바뀌면 앞 이름이 옅어진 뒤(70) 새 이름이 나타나고, 색은 그 자리에서 이어진다. */
@Composable
private fun NameLabel(who: Speaker, modifier: Modifier) {
    val calm = Cv.reducedMotion
    var shown by remember { mutableStateOf(who.name) }
    val ink = remember { Animatable(1f) }
    val color = hue(who.tone.name, 200)
    LaunchedEffect(who.name) {
        if (shown == who.name) { ink.animateTo(1f, tween(CvMotion.OUT)); return@LaunchedEffect }
        if (!calm) ink.animateTo(0f, tween(70))
        shown = who.name
        if (calm) ink.snapTo(1f) else ink.animateTo(1f, CvMotion.normal(0.001f))
    }
    BasicText(
        shown, modifier.clearAndSetSemantics {}, Cv.type.caption.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1, overflow = TextOverflow.Ellipsis, color = { color.now.copy(alpha = color.now.alpha * ink.value.coerceIn(0f, 1f)) },
    )
}
