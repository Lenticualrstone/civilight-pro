package app.civilight.pro.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvFlyer
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.iconSize

/**
 * 빈 화면의 주 버튼(「새 인물」)이 시트의 「만들기」가 되는 이어짐(시안 anim-First). 취소하면 있던 자리로 돌아온다.
 * 쓰는 법: 빈 화면의 버튼에 [risesFrom], 시트의 버튼에 [risesInto], 시트를 여닫는 곳에 [RisingButton].
 * 빈 화면이 아닌 데서 연 시트 · 펼친 화면(대화상자) · 동작 줄이기에서는 아무 일도 하지 않는다.
 */
@Stable
class ButtonRise {
    internal var from: LayoutCoordinates? = null
    internal var into: LayoutCoordinates? = null
    internal var word = ""
    /** 날고 있는 동안에는 두 버튼 대신 그림 하나만 보인다. */
    internal var flying by mutableStateOf(false)
    /** 빈 화면의 자리를 떠나 시트에 가 있다. */
    internal var away by mutableStateOf(false)
    internal var size = IntSize.Zero
    /** 0 = 빈 화면의 자리, 1 = 시트의 자리. */
    internal val at = Animatable(0f)
    internal var made = false
    private var start = Offset.Zero
    private var end: Offset? = null

    /** 만들었다: 시트가 닫혀도 빈 화면으로 돌아가지 않는다. */
    fun done() { made = true }

    internal fun place(): Offset {
        from?.takeIf { it.isAttached }?.let { start = it.positionInWindow() }
        // 시트가 먼저 사라져도 돌아오던 길이 튀지 않게 마지막 자리를 기억한다.
        into?.takeIf { it.isAttached }?.let { end = it.positionInWindow() }
        return lerp(start, end ?: return start, at.value)
    }
}

/** 빈 화면의 버튼에. [word] = 버튼의 글(앞에 더하기 그림이 있는 버튼). */
fun Modifier.risesFrom(rise: ButtonRise, word: String): Modifier =
    onPlaced { rise.from = it; rise.word = word }.graphicsLayer { alpha = if (rise.flying || rise.away) 0f else 1f }

/** 시트의 버튼에. */
fun Modifier.risesInto(rise: ButtonRise?): Modifier =
    if (rise == null) this else onPlaced { rise.into = it }.graphicsLayer { alpha = if (rise.flying) 0f else 1f }

/** [open] = 시트가 열려 있는지, [word] · [enabled] = 시트의 버튼. */
@Composable
fun RisingButton(rise: ButtonRise, open: Boolean, word: String, enabled: Boolean) {
    val still = Cv.frame.wide || Cv.reducedMotion
    LaunchedEffect(open) {
        val seat = rise.from?.takeIf { it.isAttached }
        if (open) {
            rise.made = false
            if (seat == null || still) return@LaunchedEffect
            rise.size = seat.size
            rise.flying = true; rise.away = true
            // 시트의 버튼이 놓이기 전에는 갈 곳을 모른다. 몇 장면 기다렸다 떠난다.
            for (i in 0 until 6) { if (rise.into?.isAttached == true) break; withFrameNanos {} }
            rise.at.animateTo(1f, CvMotion.slow(0.001f))
            rise.flying = false
        } else if (rise.away) {
            if (!rise.made && seat != null && !still) { rise.flying = true; rise.at.animateTo(0f, CvMotion.normal(0.001f)) }
            rise.at.snapTo(0f)
            rise.flying = false; rise.away = false
        }
    }
    if (!rise.flying) return
    val c = Cv.colors
    val style = Cv.type.strong
    val pale = if (enabled) 1f else 0.38f
    CvFlyer {
        val (w, h) = with(LocalDensity.current) { rise.size.width.toDp() to rise.size.height.toDp() }
        Box(
            Modifier.graphicsLayer {
                val p = rise.place()
                translationX = p.x; translationY = p.y
                alpha = (1f - (1f - pale) * rise.at.value).coerceIn(0f, 1f)
                shape = CircleShape; clip = true
            }.size(w, h).background(c.on),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.graphicsLayer { alpha = (1f - 2f * rise.at.value).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ic.Plus, null, Modifier.size(iconSize()), tint = c.inv)
                Text(rise.word, style = style, color = c.inv, maxLines = 1)
            }
            Text(word, Modifier.graphicsLayer { alpha = (2f * rise.at.value - 1f).coerceIn(0f, 1f) }, style = style, color = c.inv, maxLines = 1)
        }
    }
}
