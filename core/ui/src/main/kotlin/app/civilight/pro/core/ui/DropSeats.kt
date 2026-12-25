package app.civilight.pro.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.effects.light.landingLight

/**
 * 끌어 온 것을 놓을 수 있는 자리(펼친 화면의 사이드바 줄). 줄은 [Modifier.dropSeat]로 제 자리를 적어 두고,
 * 끄는 쪽([Carry])이 손가락 아래의 자리를 [hover]로 밝히고 놓은 순간 [land]로 빛을 켠다. 좌표는 창 기준 px.
 */
@Stable
class DropSeats {
    private val spots = HashMap<Any, LayoutCoordinates>()
    /** 손가락 아래의, 놓을 수 있는 자리. */
    var over by mutableStateOf<Any?>(null)
        private set
    /** 들고 있는 동안 놓을 수 있다고 옅게 밝혀 두는 자리들. */
    var faint by mutableStateOf<Set<Any>>(emptySet())
    internal class Land(val count: Int, val from: Offset?, val power: Float)
    internal val lands = mutableStateMapOf<Any, Land>()

    /** 지금 보이는 만큼의 자리. 스크롤로 가려졌거나 접혀 있으면 null. */
    fun rect(key: Any): Rect? = spots[key]?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.width > 0f && it.height > 0f }

    /** 받을 수 있는 자리들([takes]) 가운데 지금 보이는 것. */
    fun open(takes: (Any) -> Boolean): Map<Any, Rect> = spots.keys.filter(takes).mapNotNull { k -> rect(k)?.let { k to it } }.toMap()

    fun hover(key: Any?) { over = key }

    /** 놓였다: 줄의 테두리를 한 바퀴 도는 빛. [at] = 닿은 곳(창 기준). */
    fun land(key: Any, at: Offset? = null, power: Float = 1f) {
        val o = rect(key)?.topLeft
        lands[key] = Land((lands[key]?.count ?: 0) + 1, if (at != null && o != null) at - o else null, power)
    }

    internal fun place(key: Any, at: LayoutCoordinates) { spots[key] = at }
    internal fun forget(key: Any, at: LayoutCoordinates?) { if (spots[key] === at) spots.remove(key); if (over == key) over = null }
}

val LocalDropSeats = staticCompositionLocalOf { DropSeats() }

/** 원고의 장 한 줄. 프로젝트마다 사이드바가 따로라 장의 id면 된다. */
fun chapterSeat(chapterId: String): Any = "chapter:$chapterId"

/** 끌어 온 것을 받을 수 있는 줄. 위에 있으면 면과 안쪽 테두리가 밝아지고, 놓이면 테두리에 빛이 돈다. 줄의 크기는 그대로다. */
@Composable
fun Modifier.dropSeat(key: Any): Modifier {
    val seats = LocalDropSeats.current
    val me = remember(key) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(seats, key) { onDispose { seats.forget(key, me[0]) } }
    val on by remember(seats, key) { derivedStateOf { if (seats.over == key) 1f else if (key in seats.faint) 0.3f else 0f } }
    val lit by animateFloatAsState(on, CvMotion.quick<Float>().orSnap(), label = "놓을 자리")
    val land = seats.lands[key]
    val face = Cv.colors.pick
    val edge = Cv.colors.accent
    return onPlaced { me[0] = it; seats.place(key, it) }.drawBehind {
        val a = lit.coerceIn(0f, 1f)
        if (a == 0f) return@drawBehind
        val r = CornerRadius(16.dp.toPx()); val w = 2.dp.toPx()
        drawRoundRect(face, cornerRadius = r, alpha = a)
        drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r.x - w / 2), Stroke(w), a)
    // 줄이 맞붙어 있어 빛은 2 안쪽을 돈다.
    }.landingLight(land?.count ?: 0, RoundedCornerShape(16.dp), land?.from, DpSize((-2).dp, (-2).dp), land?.power ?: 1f)
}
