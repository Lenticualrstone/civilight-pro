package app.civilight.pro.core.effects.light

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/**
 * 스크롤의 손맛: 손가락에서 먼 블록일수록 살짝 늦게 따라오고(최대 7dp) 멈추면 제자리로 돌아온다(시안 light.js의 K.lag).
 * [rememberScrollTrail]로 하나 만들어 [ScrollLight]에 넘기고, 목록에 [trailed], 블록마다 [trails]를 단다. 자리만 그리기 단계에서 옮기므로 재구성이 없다.
 */
@Stable
class ScrollTrail internal constructor() {
    /** 늦는 만큼과 방향 -1–1. 0이면 모두 제자리. */
    internal var pull by mutableFloatStateOf(0f)
        private set
    private var speed = 0f
    internal var list: LayoutCoordinates? = null
    /** 손가락이 마지막으로 있던 높이(목록 안의 px). 댄 적이 없으면 가운데로 친다. */
    internal var finger = Float.NaN

    internal val moving: Boolean get() = pull != 0f

    /** 이번 장면의 빠르기([v], 초당 dp, 아래로 읽으면 +)를 [dt]초만큼 따라간다. */
    internal fun step(v: Float, dt: Float) {
        speed += (v - speed) * min(1f, dt * (if (abs(v) > abs(speed)) 16f else 7f))
        val p = (speed / FASTEST).coerceIn(-1f, 1f)
        pull = if (v == 0f && abs(p) < .007f) { speed = 0f; 0f } else p
    }

    internal fun rest() { speed = 0f; pull = 0f }

    /** 가운데가 [y](목록 안의 px)인 블록이 늦는 몫 -1–1. [span] = 목록의 높이. */
    internal fun share(y: Float, span: Float): Float {
        if (span <= 0f) return 0f
        val from = if (finger.isNaN()) span / 2 else finger
        return pull * min(1f, abs(y - from) / (span * .7f))
    }

    private companion object { const val FASTEST = 2600f }
}

@Composable
fun rememberScrollTrail(): ScrollTrail = remember { ScrollTrail() }

/** 목록에: 손가락의 자리를 본다. 가로채지 않는다. */
fun Modifier.trailed(trail: ScrollTrail): Modifier = onPlaced { trail.list = it }.pointerInput(trail) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed }?.let { trail.finger = it.position.y } }
}

/** 블록에: 늦게 따라온다. */
@Composable
fun Modifier.trails(trail: ScrollTrail): Modifier {
    val seat = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onPlaced { seat[0] = it }.graphicsLayer {
        if (!trail.moving) return@graphicsLayer
        val list = trail.list?.takeIf { it.isAttached } ?: return@graphicsLayer
        val at = seat[0]?.takeIf { it.isAttached } ?: return@graphicsLayer
        val y = list.localPositionOf(at).y + at.size.height / 2f
        translationY = 7.dp.toPx() * trail.share(y, list.size.height.toFloat())
    }
}
