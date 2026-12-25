package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import app.civilight.pro.core.data.ScrollMark
import kotlin.math.abs

/**
 * 목록의 자리 지키기. 키보드가 올라오거나 입력란이 늘어 목록이 낮아질 때:
 * 맨 아래를 보고 있었으면 맨 아래를, 편집 중인 블록([hold])이 있으면 그 블록을 놓치지 않는다. 위를 읽는 중이면 그대로 둔다.
 * 높이를 재는 바로 그때 자리를 정하므로 키보드와 한 몸으로 움직인다(한 박자 늦게 따라가지 않는다).
 */
@Stable
internal class Follow(val list: LazyListState) {
    /** 입력 막대 바로 위에 보이게 붙잡을 블록. */
    var hold: String? = null
    /** 처음 놓을 자리. 목록의 높이를 처음 잰 때 한 번 쓴다 — 가운데에 놓으려면 높이를 알아야 한다. */
    class Start(val index: Int, val offset: Int = 0, val middle: Boolean = false)
    var start: Start? = null
    /** 붙잡은 블록과 입력 막대 사이(px). */
    var margin = 0
    private var height = -1
    private var width = -1
    private var frame: Any? = null
    /** 창의 틀이 막 바뀜: 여백과 줄바꿈이 목록의 크기보다 먼저 바뀌어도, 맨 아래를 보고 있었으면 다 놓일 때까지 맨 아래에 둔다. */
    private var pinned = false

    val atEnd: Boolean get() = !list.canScrollForward
    val last: Int get() = (list.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)

    /** 화면을 짤 때마다, 놓기 전에 부른다. [now] = 창의 틀과 글자 크기. */
    fun turning(now: Any) {
        if (frame != null && frame != now) pinned = Snapshot.withoutReadObservation { atEnd }
        frame = now
    }
    fun settled() { pinned = false }

    internal fun resized(w: Int, h: Int) = Snapshot.withoutReadObservation {
        val was = height
        val turned = width >= 0 && w != width
        height = h
        width = w
        start?.let { s -> list.requestScrollToItem(s.index, if (s.middle) -(h * 0.3f).toInt() else s.offset); start = null; return@withoutReadObservation }
        if (list.isScrollInProgress) pinned = false
        if (was < 0 || h >= was && !turned && !pinned) return@withoutReadObservation
        val held = hold?.let(::info)
        // 폭이 바뀌면(접고 펴기 · 사이드 보기) 줄바꿈이 달라져 붙잡은 블록의 높이를 아직 모른다 — 놓인 뒤 [reveal]이 맞춘다.
        if (held != null) { if (!turned) under(held, h)?.let { list.requestScrollToItem(held.index, it) } }
        else if ((pinned || atEnd) && list.layoutInfo.totalItemsCount > 0) list.requestScrollToItem(last + 1)
        // 줄바꿈이 달라져도 읽던 곳(화면의 42% 높이에 있던 블록)은 있던 높이에 그대로.
        else if (turned && was > 0) reading(was)?.let { list.requestScrollToItem(it.index, -it.offset) }
    }

    private fun reading(h: Int): LazyListItemInfo? {
        val eye = h * 0.42f - list.layoutInfo.beforeContentPadding
        return list.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - eye) }
    }

    private fun info(key: String): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** 블록의 아래 끝이 높이 [h]의 창 밖이면, 창 안에 들어올 자리. */
    private fun under(i: LazyListItemInfo, h: Int): Int? {
        val end = h - list.layoutInfo.beforeContentPadding - margin
        return if (i.offset + i.size > end) i.size - end else null
    }

    /** 지금 맨 위에 보이는 블록과 그 자리. 맨 아래를 보고 있으면 null. */
    fun mark(isBlock: (String) -> Boolean): ScrollMark? {
        if (atEnd) return null
        val i = list.layoutInfo.visibleItemsInfo.firstOrNull { val k = it.key; k is String && isBlock(k) } ?: return null
        return ScrollMark(i.key as String, -i.offset)
    }

    /** 멀면 먼저 가까이로 건너뛴 뒤 이어서 움직인다(블록 천 개를 다 지나가지 않게). */
    suspend fun toEnd(calm: Boolean) = go(last, calm)
    suspend fun toTop(calm: Boolean) = go(0, calm)

    private suspend fun go(index: Int, calm: Boolean) {
        if (calm) { list.scrollToItem(index); return }
        val far = 12
        if (index - list.firstVisibleItemIndex > far * 2) list.scrollToItem(index - far) else if (list.firstVisibleItemIndex - index > far) list.scrollToItem(index + far)
        list.animateScrollToItem(index)
    }

    /** 블록이 안 보이거나 잘렸으면 보이는 데까지만 움직인다. */
    suspend fun reveal(index: Int, key: String, spec: FiniteAnimationSpec<Float>?) {
        val i = info(key)
        val top = list.layoutInfo.viewportStartOffset + list.layoutInfo.beforeContentPadding
        val end = list.layoutInfo.viewportEndOffset - margin
        val by = when {
            i == null -> { list.scrollToItem(index, -(list.layoutInfo.viewportSize.height / 3)); return }
            i.offset + i.size > end -> i.offset + i.size - end
            i.offset < top -> i.offset - top
            else -> return
        }
        if (spec == null) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset + by) else list.animateScrollBy(by.toFloat(), spec)
    }
}

internal fun Modifier.follow(f: Follow): Modifier = layout { m, c ->
    if (c.hasBoundedHeight) f.resized(c.maxWidth, c.maxHeight)
    val p = m.measure(c)
    layout(p.width, p.height) { p.place(0, 0) }
}
