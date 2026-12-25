package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.launch

/** 화면에 놓인 블록들의 자리와, 그리로 날아가는 것 둘: 보낸 글([send])과 고른 얼굴([face]). */
@Stable
internal class Flights {
    /** 입력란의 글이 블록 [id]의 글이 되러 간다. [from] = 입력란(창 기준). */
    class Send(val id: String, val from: Rect)
    /** 메뉴에서 고른 얼굴이 블록 [id]의 얼굴이 되러 간다. [from] = 메뉴 줄의 얼굴(창 기준). */
    class Face(val id: String, val speaker: String?, val from: Rect)

    var send by mutableStateOf<Send?>(null)
    var face by mutableStateOf<Face?>(null)

    private val spots = HashMap<String, BodyMotion>()
    fun sit(id: String, m: BodyMotion) { spots[id] = m }
    fun leave(id: String, m: BodyMotion) { if (spots[id] === m) spots.remove(id) }
    fun of(id: String): BodyMotion? = spots[id]

    /** 입력란의 자리. */
    var field: LayoutCoordinates? = null
    fun fieldBox(): Rect? = field?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { !it.isEmpty }
}

/** 갈 곳이 화면에 놓이기를 이만큼(장면) 기다린다. 끝내 안 놓이면 날지 않고 제자리에서 나타난다. */
private const val PATIENCE = 12

@Composable
internal fun Flying(f: Flights, lines: List<Line>, cast: Cast, links: Links) {
    f.send?.let { s -> key(s) { SendFlying(s, f, lines.firstOrNull { it.block.id == s.id }, cast, links) } }
    f.face?.let { s -> key(s) { FaceFlying(s, f, cast) } }
}

/** 갈 곳과의 차이만 스프링으로 줄인다 — 목록이 따라 내려가 갈 곳이 움직여도 글이 제자리에 닿는다. 글은 한 번만 잰다. */
@Composable
private fun SendFlying(s: Flights.Send, f: Flights, line: Line?, cast: Cast, links: Links) {
    val left = remember { Animatable(1f) }
    val face = remember { Animatable(0f) }
    var goal by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(s) {
        try {
            launch { face.animateTo(1f, CvMotion.quick(0.01f)) }
            for (i in 0 until PATIENCE) { goal = f.of(s.id)?.let { it.window(it.ink) }?.takeIf { it.width > 0f }; if (goal != null) break; withFrameNanos { } }
            if (goal == null) return@LaunchedEffect
            left.animateTo(0f, CvMotion.normal(0.0005f))
        } finally { if (f.send === s) f.send = null }
    }
    val pad = with(LocalDensity.current) { Offset(20.dp.toPx(), 10.dp.toPx()) }
    // 갈 곳이 놓이기 전의 몇 장면은 입력란에 그대로 있는 것처럼 보인다.
    val to = goal ?: Rect(s.from.left + pad.x, s.from.top + pad.y, s.from.right - pad.x, s.from.bottom - pad.y)
    val b = line?.block ?: return
    val talk = b.type == BlockType.Dialogue
    val style = b.type.style()
    val c = Cv.colors
    val tone = if (talk) cast.of(b.speaker).tone.container else c.bg
    val ink = if (b.type == BlockType.Direction) c.sub else c.on
    val grow = Cv.type.input.lineHeight.value / style.lineHeight.value
    CvFlyer {
        val d = LocalDensity.current
        Box(
            Modifier.drawWithContent {
                val now = f.of(s.id)?.let { it.window(it.ink) } ?: to
                val p = if (goal == null) 1f else left.value
                val box = flightBox(s.from, now, p, 16.dp.toPx(), 8.dp.toPx())
                val at = flightText(s.from, now, p, pad.x, pad.y)
                val z = 1f + (grow - 1f) * p
                drawOutline(Outline.Rounded(sendShape(box, talk, p.coerceIn(0f, 1f), this)), tone, alpha = face.value.coerceIn(0f, 1f))
                withTransform({ translate(at.x, at.y); scale(z, z, Offset.Zero) }) { this@drawWithContent.drawContent() }
            },
        ) { BlockText(b.text, links, style, { ink }, Modifier.width(with(d) { to.width.toDp() } + 1.dp)) }
    }
}

/** 떠 가는 면: 입력란의 네모에서 시작해 글([ink]) 둘레의 면이 된다. [p] = 남은 몫 1 → 0. */
internal fun flightBox(field: Rect, ink: Rect, p: Float, padX: Float, padY: Float): Rect {
    val to = Rect(ink.left - padX, ink.top - padY, ink.right + padX, ink.bottom + padY)
    fun mix(a: Float, b: Float) = b + (a - b) * p
    val l = mix(field.left, to.left); val t = mix(field.top, to.top)
    return Rect(l, t, maxOf(l, mix(field.right, to.right)), maxOf(t, mix(field.bottom, to.bottom)))
}

/** 떠 가는 글의 왼쪽 위. 입력란에서는 글이 [insetX] · [insetY]만큼 안에 있다. */
internal fun flightText(field: Rect, ink: Rect, p: Float, insetX: Float, insetY: Float): Offset =
    Offset(ink.left + (field.left + insetX - ink.left) * p, ink.top + (field.top + insetY - ink.top) * p)

/** 입력란의 모서리(20)에서 말풍선의 모서리로. */
private fun sendShape(r: Rect, talk: Boolean, p: Float, d: Density): RoundRect = with(d) {
    val most = minOf(r.width, r.height) / 2
    val big = CornerRadius(20.dp.toPx().coerceAtMost(most))
    RoundRect(r, if (talk) CornerRadius((4.dp + 16.dp * p).toPx().coerceAtMost(most)) else big, big, big, big)
}

@Composable
private fun FaceFlying(s: Flights.Face, f: Flights, cast: Cast) {
    val left = remember { Animatable(1f) }
    val size = with(LocalDensity.current) { 36.dp.toPx() }
    LaunchedEffect(s) {
        try {
            withFrameNanos { }
            // 앞 대사와 이어져 얼굴이 빠진 블록에는 앉을 자리가 없다.
            if (f.of(s.id)?.face(size) != null) left.animateTo(0f, CvMotion.normal(0.001f))
        } finally { if (f.face === s) f.face = null }
    }
    val who = cast.of(s.speaker)
    CvFlyer {
        Box(
            Modifier.drawWithContent {
                val to = f.of(s.id)?.face(size)
                val p = left.value
                val at = (to?.center ?: s.from.center).let { it + (s.from.center - it) * p }
                val z = 1f + (s.from.width / size - 1f) * p
                withTransform({ translate(at.x - size / 2, at.y - size / 2); scale(z, z, Offset(size / 2, size / 2)) }) { this@drawWithContent.drawContent() }
            }.size(36.dp),
        ) { SpeakerFace(who) }
    }
}
