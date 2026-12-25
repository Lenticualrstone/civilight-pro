package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ScrollMark
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.LocalCvGutter
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.OnFlush

/**
 * 목록과 상세. 넓으면 나란히(목록 300, 사이에 세로선), 좁으면 목록만.
 * 목록은 늘 같은 자리에서 부른다 — 접고 펴도 보던 자리와 열어 둔 메뉴가 남는다.
 */
@Composable
internal fun ListAndDetail(split: Boolean, selected: String?, detail: @Composable (id: String) -> Unit, list: @Composable () -> Unit) {
    val line = Cv.colors.line
    // 글자를 키운 기기에서는 목록도 조금 넓게.
    val width = (300 * LocalDensity.current.fontScale.coerceIn(1f, 1.2f)).dp
    val holder = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalCvGutter provides if (split) 32.dp else null) {
        Row(Modifier.fillMaxSize()) {
            Box(if (split) Modifier.width(width).fillMaxHeight() else Modifier.weight(1f).fillMaxHeight()) { list() }
            if (split) Box(Modifier.weight(1f).fillMaxHeight().drawWithContent { drawContent(); drawRect(line, size = Size(1.dp.toPx(), size.height)) }) {
                CompositionLocalProvider(LocalInPane provides true) {
                    CvSwap(selected, Modifier.fillMaxSize(), Alignment.TopStart) { id -> if (id != null) holder.SaveableStateProvider(id) { detail(id) } }
                }
            }
        }
    }
}

/** 펼쳐서 보던 페이지를 접어도 이어서 본다: 직접 고른 것이 있으면 그 페이지로 넘어간다. */
@Composable
internal fun CarryOver(split: Boolean, selected: String?, open: (String) -> Unit) {
    var was by rememberSaveable { mutableStateOf(split) }
    val go by rememberUpdatedState(open)
    val now by rememberUpdatedState(selected)
    LaunchedEffect(split) {
        val id = now
        if (was && !split && id != null) go(id)
        was = split
    }
}

/** 보던 자리. 화면을 떠났다 와도, 앱을 껐다 켜도 같은 줄에서 이어진다. [keys] = 목록에 놓인 차례대로의 key. */
@Composable
internal fun rememberKeptList(name: String, keys: List<String>): LazyListState {
    val session = LocalAppContainer.current.session
    val state = rememberSaveable(name, saver = LazyListState.Saver) {
        val mark = session.scroll(name)
        val at = mark?.let { keys.indexOf(it.itemId) } ?: -1
        if (mark == null || at < 0) LazyListState() else LazyListState(at, mark.offset)
    }
    val now by rememberUpdatedState(keys)
    OnFlush { now.getOrNull(state.firstVisibleItemIndex)?.let { session.setScroll(name, ScrollMark(it, state.firstVisibleItemScrollOffset)) } }
    return state
}

/** 막 만든 줄이 화면 밖이면 보이는 데까지 데려간다. */
@Composable
internal fun Reveal(list: LazyListState, keys: List<String>, id: String?, done: () -> Unit) = LaunchedEffect(id, keys) {
    if (id == null) return@LaunchedEffect
    val at = keys.indexOf(id)
    if (at < 0) return@LaunchedEffect
    // 새 줄이 목록에 놓인 뒤에 본다. 놓이기 전에는 보이는 줄도 화면 밖으로 읽힌다.
    withFrameNanos { }; withFrameNanos { }
    if (list.layoutInfo.visibleItemsInfo.none { it.key == id }) list.animateScrollToItem((at - 1).coerceAtLeast(0))
    done()
}
