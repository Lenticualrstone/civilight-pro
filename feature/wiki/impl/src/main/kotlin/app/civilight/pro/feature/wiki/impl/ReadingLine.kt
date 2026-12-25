package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlin.math.abs

/** 목록에 보이는 한 줄: 이름과 자리(px, 목록의 위 여백 아래부터). */
internal class Line(val key: String, val top: Int, val size: Int)

/**
 * 폭이 바뀐 뒤에도 같은 높이에 둘 줄. 쓰는 중인 블록([hold])이 보이면 그것, 아니면 [eye] 높이에 가장 가까운 것.
 * 새 차례([keys])에 없는 줄(옆으로 옮겨 간 속성)은 뺀다.
 */
internal fun readingLine(seen: List<Line>, keys: List<String>, hold: String?, eye: Float): Line? {
    val left = seen.filter { it.key in keys }
    return left.firstOrNull { it.key == hold } ?: left.minByOrNull { abs(it.top + it.size / 2f - eye) }
}

/**
 * 접고 펴거나 사이드 보기가 열려 줄바꿈이 달라져도 읽던 줄을 있던 높이에 둔다(원고와 같은 규칙: 화면의 42% 높이).
 * 맨 위를 보고 있었으면 맨 위 그대로. 높이만 바뀔 때(키보드)는 손대지 않는다 — 커서는 [CursorBand]가 지킨다.
 */
@Stable
internal class ReadingLine(private val list: LazyListState) {
    /** 지금 짜는 화면의 차례. */
    var keys: List<String> = emptyList()
    /** 쓰는 중인 블록. */
    var hold: String? = null
    private var width = -1
    private var height = -1

    fun resized(w: Int, h: Int) = Snapshot.withoutReadObservation {
        val turned = width >= 0 && w != width
        val was = height
        width = w
        height = h
        if (!turned || !list.canScrollBackward) return@withoutReadObservation
        val info = list.layoutInfo
        val seen = info.visibleItemsInfo.mapNotNull { i -> (i.key as? String)?.let { Line(it, i.offset, i.size) } }
        val line = readingLine(seen, keys, hold, was * 0.42f - info.beforeContentPadding) ?: return@withoutReadObservation
        list.requestScrollToItem(keys.indexOf(line.key), -line.top)
    }
}

internal fun Modifier.keeps(line: ReadingLine): Modifier = layout { m, c ->
    if (c.hasBoundedHeight) line.resized(c.maxWidth, c.maxHeight)
    val p = m.measure(c)
    layout(p.width, p.height) { p.place(0, 0) }
}
