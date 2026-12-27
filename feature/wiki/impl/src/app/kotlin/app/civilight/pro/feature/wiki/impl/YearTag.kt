package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Carrying
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Reorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 끄는 사건의 연도. 끄는 동안 손가락 옆에 떠서 놓일 자리의 연도를 알리고, 놓으면 바로 사라진다.
 * 자리는 그리기 단계에서만 읽고, 화면은 연도가 바뀔 때에만 다시 짠다. 줄을 옮기는 일은 [Reorder]가 한다.
 */
@Stable
internal class YearTag(private val scope: CoroutineScope, private val list: LazyListState) : Carrying {
    /** 끄는 사건. 놓은 뒤에도 저장된 연도가 줄의 글로 돌아올 때까지 남는다. */
    var id by mutableStateOf<String?>(null); private set
    var year by mutableStateOf<Int?>(null); private set
    /** 손에 들려 있는 동안. 그동안 줄의 연도 칸은 비워 둔다. */
    var held by mutableStateOf(false); private set
    /** 놓일 자리의 연도. [laid] = 목록에 지금 놓인 줄 번호, [part] = 그 자리 안에서의 높이. */
    var look: (id: String, laid: Int, part: Float) -> Int? = { _, _, _ -> null }
    var haptic: HapticFeedback? = null

    internal var finger by mutableStateOf(Offset.Zero); private set
    internal var stage: LayoutCoordinates? = null
    internal val rows = HashMap<String, LayoutCoordinates>()
    private var job: Job? = null

    override fun begin(key: Any, at: Offset) {
        finger = at; held = true
        id = key as String; year = look(key, -1, 0.5f)
        // 손가락이 멈춰 있어도 목록이 저절로 넘어가면 높이가 달라지므로 끄는 동안 장면마다 본다.
        job?.cancel(); job = scope.launch { while (true) { withFrameNanos { }; read() } }
    }
    override fun follow(at: Offset, by: Offset): Boolean { finger = at; return false }
    override fun release(velocity: Offset?): Boolean {
        if (velocity != null) read()
        held = false
        job?.cancel(); job = scope.launch { withFrameNanos { }; withFrameNanos { }; id = null }
        return false
    }

    /** 놓은 뒤 줄에 적힐 연도. */
    fun home(to: Int?) { year = to }

    private fun read() {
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
    return t
}

/** 손가락 위에 뜬 연도. [text] = 연도를 적는 법. */
@Composable
internal fun YearTagView(tag: YearTag, text: (id: String, year: Int?) -> String) {
    val id = tag.id?.takeIf { tag.held } ?: return
    val c = Cv.colors
    Box(
        Modifier.clearAndSetSemantics {}.graphicsLayer {
            val s = tag.stage?.takeIf { it.isAttached }
            if (s == null) { alpha = 0f; return@graphicsLayer }
            val hand = s.windowToLocal(tag.finger)
            val edge = 8.dp.toPx()
            translationX = (hand.x - size.width / 2).coerceIn(edge, (s.size.width - size.width - edge).coerceAtLeast(edge))
            translationY = hand.y - 44.dp.toPx() - size.height
        }.background(c.on, CircleShape).heightIn(min = 32.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text(id, tag.year), style = Cv.type.plain, color = c.inv, maxLines = 1, softWrap = false) }
}
