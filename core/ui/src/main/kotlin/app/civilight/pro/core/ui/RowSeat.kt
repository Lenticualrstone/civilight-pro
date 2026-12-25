package app.civilight.pro.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import kotlin.math.max

/**
 * 새 사건 시트가 타임라인의 줄이 되는 이어짐(시안 anim-Event): 시트의 면이 줄로 오므라들고 이름과 연도가 제 칸에 앉는다.
 * 쓰는 법: 받는 화면이 [on]을 켜고, 줄에 [seatRow] · 이름에 [seatName] · 연도에 [seatYear]를 단다. 다 앉으면 [landed].
 * 펼친 화면(대화상자)과 동작 줄이기에서는 아무 일도 하지 않는다 — 줄이 제자리에 나타난다.
 */
@Stable
class RowSeat {
    var on = false
    var landed: (id: String) -> Unit = {}
    /** 시트가 날아가고 있는 줄. 그동안 줄은 비어 있다. */
    internal var id by mutableStateOf<String?>(null)
    val busy: Boolean get() = id != null
    /** 날아가는 면이 떠 있는지(앉은 뒤 옅어지는 동안까지). */
    internal var flying by mutableStateOf(false)
    /** 날아가는 면이 정말 그려졌는지. 그전에 시트를 감추면 한 장면이 빈다. */
    internal var drawn by mutableStateOf(false)
    /** 떠난 횟수. 앉는 중에 또 하나를 만들면 새로 떠난다. */
    internal var trip by mutableIntStateOf(0)
    internal var name = ""; internal var year = ""
    internal var sheet: LayoutCoordinates? = null; internal var nameAt: LayoutCoordinates? = null; internal var yearAt: LayoutCoordinates? = null
    internal var row: LayoutCoordinates? = null; internal var rowName: LayoutCoordinates? = null; internal var rowYear: LayoutCoordinates? = null
    internal val at = Animatable(0f); internal val shade = Animatable(1f)
    private var from = Rect.Zero; internal var fromName = Offset.Zero; internal var fromYear = Offset.Zero
    private var to = Rect.Zero; private var toName = Offset.Zero; private var toYear = Offset.Zero

    /** 시트가 있던 자리를 적어 두고 [id]의 줄로 떠난다. [half] = 입력란 높이의 반, [inset] = 입력란 안의 글이 시작하는 곳(px). */
    internal fun leave(id: String, name: String, year: String, half: Float, inset: Float) {
        val s = sheet?.takeIf { on && it.isAttached } ?: return
        fun text(c: LayoutCoordinates?) = c?.takeIf { it.isAttached }?.positionInWindow()?.plus(Offset(inset, half))
        from = s.box(); fromName = text(nameAt) ?: return; fromYear = text(yearAt) ?: return
        row = null; rowName = null; rowYear = null
        this.name = name; this.year = year
        this.id = id; flying = true; trip++
    }

    /** 줄은 목록이 넘어가거나 이웃이 비켜나는 동안에도 움직이므로 그릴 때마다 본다. 사라졌으면 마지막 자리. */
    internal fun plate(): Rect { row?.takeIf { it.isAttached }?.let { to = it.box() }; return if (to.isEmpty) from else lerp(from, to, at.value) }
    internal fun nameSpot(): Offset { rowName?.takeIf { it.isAttached }?.let { toName = it.middle() }; return lerp(fromName, if (toName == Offset.Zero) fromName else toName, at.value) }
    internal fun yearSpot(): Offset { rowYear?.takeIf { it.isAttached }?.let { toYear = it.middle() }; return lerp(fromYear, if (toYear == Offset.Zero) fromYear else toYear, at.value) }

    internal suspend fun fly() {
        val mine = trip
        // 중간에 끊겨도 줄이 빈 채로 남지 않게.
        try { land() } finally { if (mine == trip) { id = null; flying = false; drawn = false } }
    }

    private suspend fun land() {
        to = Rect.Zero; toName = Offset.Zero; toYear = Offset.Zero
        at.snapTo(0f); shade.snapTo(1f)
        // 저장소의 새 줄이 목록에 놓일 때까지. 끝내 보이지 않으면(다른 화면으로 떠남) 그 자리에서 옅어진다.
        // 장면의 수가 아니라 시간으로 센다: 120Hz에서는 목록이 먼 줄까지 넘어가기 전에 포기하게 된다.
        var start = 0L
        while (row?.isAttached != true) { val t = withFrameNanos { it }; if (start == 0L) start = t else if (t - start > WAIT) break }
        val there = row?.isAttached == true
        if (there) at.animateTo(1f, CvMotion.slow(0.001f))
        val done = id
        id = null
        // 줄이 늦게 보이면 빛은 목록이 그 줄에 닿았을 때 켠다.
        if (there && done != null) landed(done)
        shade.animateTo(0f, tween(120, easing = LinearEasing))
    }

    private fun LayoutCoordinates.box() = Rect(positionInWindow(), size.toSize())
    private fun LayoutCoordinates.middle() = positionInWindow() + Offset(0f, size.height / 2f)
}

/** 새 줄을 기다리는 시간(ns). */
private const val WAIT = 800_000_000L

/** 새 줄 전체에. 시트가 와서 앉을 때까지 비워 둔다. */
fun Modifier.seatRow(seat: RowSeat, id: String): Modifier = onPlaced { if (seat.id == id) seat.row = it }.graphicsLayer { alpha = if (seat.id == id) 0f else 1f }
/** 새 줄의 이름 글에. */
fun Modifier.seatName(seat: RowSeat, id: String): Modifier = onPlaced { if (seat.id == id) seat.rowName = it }
/** 새 줄의 연도 글에. */
fun Modifier.seatYear(seat: RowSeat, id: String): Modifier = onPlaced { if (seat.id == id) seat.rowYear = it }

private fun ease(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** 화면 위의 네모 하나로 잘라 그린다. 부품의 크기는 그대로라 장면마다 다시 재지 않는다. */
private class PlateShape(private val box: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Rounded(RoundRect(box, CornerRadius(radius)))
}

/** 날아가는 면과 글 둘. 시트를 여닫는 곳에 하나. */
@Composable
internal fun RowSeatFlight(seat: RowSeat) {
    if (!seat.flying) return
    LaunchedEffect(seat.trip) { seat.fly() }
    val c = Cv.colors
    CvFlyer {
        SideEffect { seat.drawn = true }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val q = seat.at.value
                val r = seat.plate()
                shape = PlateShape(r.copy(bottom = max(r.bottom, r.top + 8.dp.toPx())), lerp(28f, 16f, q.coerceIn(0f, 1f)).dp.toPx())
                clip = true
                shadowElevation = 12.dp.toPx() * ease(0f, 0.12f, q) * (1 - ease(0.85f, 1f, q))
                alpha = seat.shade.value
            }.drawBehind { val q = seat.at.value; drawRect(lerp(lerp(c.sheet, c.menu, ease(0f, 0.12f, q)), c.bg, ease(0.85f, 1f, q))) },
        ) {
            Word(seat, seat.year, Cv.type.plain, c.sub) { seat.yearSpot() }
            Word(seat, seat.name, Cv.type.item, c.on) { seat.nameSpot() }
        }
    }
}

/** 입력란의 글 크기에서 줄의 글 크기로. */
@Composable
private fun Word(seat: RowSeat, text: String, style: TextStyle, color: Color, spot: () -> Offset) {
    val big = Cv.type.input.fontSize.value / style.fontSize.value
    Text(
        text, Modifier.graphicsLayer {
            val p = spot()
            val s = lerp(big, 1f, seat.at.value)
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = s; scaleY = s
            translationX = p.x; translationY = p.y - size.height / 2
        },
        style = style, color = color, maxLines = 1, softWrap = false,
    )
}

/** 입력란 안의 글이 시작하는 곳과 높이의 반(px). 오류 글이 아래에 붙어도 입력란만 본다. */
@Composable
internal fun fieldSpot(): Offset = with(LocalDensity.current) { Offset(20.dp.toPx(), max(48.dp.toPx(), Cv.type.input.lineHeight.toPx() + 20.dp.toPx()) / 2) }
