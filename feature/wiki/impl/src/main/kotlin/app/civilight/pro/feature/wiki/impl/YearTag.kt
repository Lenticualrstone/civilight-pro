package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.civilight.pro.core.designsystem.Carrying
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.Reorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 끄는 사건의 연도. 꾹 누르면 연도 글이 줄의 칸에서 손가락 옆으로 나와 높이를 따라 바뀌고, 놓으면 제 칸으로 돌아간다(시안 anim-Time).
 * 자리는 그리기 단계에서만 읽고, 화면은 연도가 바뀔 때에만 다시 짠다. 줄을 옮기는 일은 [Reorder]가 한다.
 */
@Stable
internal class YearTag(private val scope: CoroutineScope, private val list: LazyListState) : Carrying {
    /** 연도 글이 줄에서 나와 있는 사건. 그동안 줄의 칸은 비워 둔다. */
    var id by mutableStateOf<String?>(null); private set
    var year by mutableStateOf<Int?>(null); private set
    /** 놓일 자리의 연도. [laid] = 목록에 지금 놓인 줄 번호, [part] = 그 자리 안에서의 높이. */
    var look: (id: String, laid: Int, part: Float) -> Int? = { _, _, _ -> null }
    var onBegin: () -> Unit = {}
    var haptic: HapticFeedback? = null
    var reduced = false

    /** 0 = 줄의 칸, 1 = 손가락 옆. */
    internal val out = Animatable(0f)
    internal var frame by mutableLongStateOf(0L); private set
    internal var finger = Offset.Zero; private set
    internal var stage: LayoutCoordinates? = null
    internal val rows = HashMap<String, LayoutCoordinates>()
    internal val cells = HashMap<String, LayoutCoordinates>()
    private var held = false
    private var loop: Job? = null
    private var move: Job? = null

    override fun begin(key: Any, at: Offset) {
        val same = id == key
        held = true; finger = at
        onBegin()
        id = key as String; year = look(key, -1, 0.5f)
        move?.cancel(); move = scope.launch { if (!same) out.snapTo(0f); go(1f) }
        loop?.cancel(); loop = scope.launch { while (true) { frame = withFrameNanos { it }; if (held) follow() } }
    }
    override fun follow(at: Offset, by: Offset): Boolean { finger = at; return false }
    override fun release(velocity: Offset?): Boolean { if (velocity != null) follow(); held = false; return false }

    /** 손을 뗀 뒤: 연도 글이 [to]로 제 칸에 앉고, 줄까지 다 앉으면 줄의 글과 자리를 바꾼다. */
    fun home(to: Int?, r: Reorder) {
        val me = id ?: return
        year = to
        move?.cancel()
        move = scope.launch {
            go(0f)
            // 저장된 연도가 줄의 글로 돌아올 틈을 두고, 줄이 다 앉을 때까지 기다린다.
            withFrameNanos { }; withFrameNanos { }
            snapshotFlow { r.moving(me) }.first { !it }
            loop?.cancel(); id = null
        }
    }

    private suspend fun go(to: Float) { if (reduced) out.snapTo(to) else out.animateTo(to, CvMotion.normal(0.001f)) }

    /** 손가락이 멈춰 있어도 목록이 저절로 넘어가면 높이가 달라지므로 장면마다 본다. */
    private fun follow() {
        val me = id ?: return
        val slot = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == me } ?: return
        val s = stage?.takeIf { it.isAttached } ?: return
        val row = rows[me]?.takeIf { it.isAttached } ?: return
        val top = s.localPositionOf(row, Offset.Zero).y
        val n = look(me, slot.index, 0.5f + (top - (slot.offset - list.layoutInfo.viewportStartOffset)) / slot.size.coerceAtLeast(1))
        if (n != year) { year = n; haptic?.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
    }
}

@Composable
internal fun rememberYearTag(list: LazyListState): YearTag {
    val scope = rememberCoroutineScope()
    val t = remember(list) { YearTag(scope, list) }
    t.haptic = LocalHapticFeedback.current
    t.reduced = Cv.reducedMotion
    return t
}

/** 0–1을 [a]–[b] 구간에서 부드럽게. */
private fun ease(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** 떠 있는 연도 글. 먼저 줄 위로 올라선 뒤 옆으로 가서 사건의 이름을 가리지 않는다. [text] = 연도를 적는 법. */
@Composable
internal fun YearTagView(tag: YearTag, text: (id: String, year: Int?) -> String) {
    val id = tag.id ?: return
    val c = Cv.colors
    Box(
        Modifier.clearAndSetSemantics {}.graphicsLayer {
            tag.frame
            val s = tag.stage?.takeIf { it.isAttached }; val cell = tag.cells[id]?.takeIf { it.isAttached }
            if (s == null || cell == null) { alpha = 0f; return@graphicsLayer }
            val at = s.localPositionOf(cell, Offset(0f, cell.size.height / 2f))
            val hand = s.windowToLocal(tag.finger)
            val edge = 8.dp.toPx()
            val q = tag.out.value.coerceIn(0f, 1f)
            val x = (hand.x - size.width / 2).coerceIn(edge, (s.size.width - size.width - edge).coerceAtLeast(edge))
            translationX = lerp(at.x - 12.dp.toPx(), x, ease(0.35f, 1f, q))
            translationY = lerp(at.y - size.height / 2, hand.y - 44.dp.toPx() - size.height, ease(0f, 0.55f, q))
        }.drawBehind { drawRoundRect(c.on, cornerRadius = CornerRadius(size.height / 2), alpha = ease(0f, 0.3f, tag.out.value)) }
            .heightIn(min = 32.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(text(id, tag.year), style = Cv.type.plain, maxLines = 1, softWrap = false, color = { lerp(c.sub, c.inv, ease(0.4f, 0.6f, ease(0f, 0.3f, tag.out.value))) })
    }
}
