package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.MenuPlace
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Tones
import kotlinx.coroutines.launch

/** 프로젝트 홈의 즐겨찾기: 손으로 옮긴 차례([order])대로, 아직 옮기지 않은 것은 그 뒤에 이름순으로. */
internal fun starPages(pages: List<WikiPage>, order: List<String>): List<WikiPage> {
    val at = order.withIndex().associate { (i, id) -> id to i }
    return pages.filter { it.favorite && !it.archived }.sortedWith(compareBy<WikiPage> { at[it.id] ?: Int.MAX_VALUE }.thenBy { it.title })
}

/** [id]를 [to] 자리로 옮긴 차례. 바뀌지 않으면 null. */
internal fun movedTo(ids: List<String>, id: String, to: Int): List<String>? {
    val from = ids.indexOf(id)
    if (from < 0 || to !in ids.indices || to == from) return null
    return ids.toMutableList().apply { add(to, removeAt(from)) }
}

/** 새 차례를 적을 때, 지금 보이지 않는 것(즐겨찾기를 끈 페이지 · 다른 기기의 것)이 차지하던 자리는 뒤에 남긴다. */
internal fun keptOrder(shown: List<String>, old: List<String>): List<String> = shown + old.filter { it !in shown }

/** 옮긴 차례([moving])를 손에서 놓아도 되는지: 저장된 차례([now])가 같아졌거나, 그 사이 즐겨찾기가 늘고 줄어 더는 맞지 않는다. */
internal fun caughtUp(moving: List<String>, now: List<String>): Boolean = moving == now || moving.toSet() != now.toSet()

/** 옮기는 동안의 차례와 저장. 놓을 때마다 저장하고 알림에서 되돌린다. */
@Stable
internal class StarOrder(private val app: AppContainer, private val store: ProjectStore, private val notice: CvNotice) {
    private var moving by mutableStateOf<List<String>?>(null)
    val lights = mutableStateMapOf<String, Int>()
    private var saved: List<WikiPage> = emptyList()
    private var dropped: Any? = null

    /** 화면에 보일 차례. [now] = 저장된 차례. 저장이 끝나 같아지면 손에서 놓는다. */
    fun shown(now: List<WikiPage>): List<WikiPage> {
        saved = now
        val ids = moving ?: return now
        val by = now.associateBy { it.id }
        return ids.mapNotNull { by[it] }.takeIf { it.size == now.size } ?: now
    }
    fun follow(now: List<WikiPage>) { if (moving?.let { m -> caughtUp(m, now.map { it.id }) } == true) moving = null }

    private fun ids(): List<String> = shown(saved).map { it.id }
    fun over(from: Any, to: Any): Boolean {
        val a = starId(from) ?: return false
        val ids = ids()
        return movedTo(ids, a, ids.indexOf(starId(to)))?.let { moving = it; true } ?: false
    }
    fun drop(key: Any) { if (save()) dropped = key }
    /** 놓지 않고 손짓을 빼앗겼다: 원래 자리로. */
    fun cancel() { moving = null }
    fun landed(key: Any?) { if (key != null && key == dropped) { dropped = null; starId(key)?.let(::light) } }
    fun step(id: String, by: Int) {
        val ids = ids()
        moving = movedTo(ids, id, ids.indexOf(id) + by) ?: return
        if (save()) light(id)
    }

    private fun light(id: String) { lights[id] = (lights[id] ?: 0) + 1 }
    private fun save(): Boolean {
        if (moving == null) return false
        val next = ids()
        if (next == saved.map { it.id } || store.readOnly) { moving = null; return false }
        val old = store.meta.value?.starOrder.orEmpty()
        app.scope.launch {
            if (store.setStarOrder(keptOrder(next, old))) notice.show("순서 변경됨", "되돌리기") { app.scope.launch { store.setStarOrder(old) } }
            else { moving = null; notice.show(if (app.webEdit.active.value != null) WEB_LOCKED else READ_ONLY) }
        }
        return true
    }
}

internal fun starKey(id: String): String = "star-$id"
private fun starId(key: Any): String? = (key as? String)?.takeIf { it.startsWith("star-") }?.removePrefix("star-")

/** 즐겨찾기 한 줄: 누르면 열고, 꾹 누르면 메뉴, 꾹 누른 채 끌면 메뉴를 접고 옮긴다. [arrive] = 화면이 들어올 때의 올라옴. */
@Composable
internal fun LazyItemScope.StarRow(
    p: WikiPage, kind: String, line: Boolean, order: StarOrder, reorder: Reorder, store: ProjectStore, tones: Tones, arrive: Modifier, move: Boolean, menu: () -> List<MenuItem>, onOpen: () -> Unit,
) {
    val key = starKey(p.id)
    val held = reorder.moving(key)
    val name = p.title.ifBlank { "제목 없음" }
    val face = Cv.colors.menu
    var up by remember { mutableStateOf(false) }
    Box(arrive.page().then(reorderItem(reorder, key, RowShape)).landingLight(order.lights[p.id] ?: 0, RowShape, pad = DpSize(12.dp, 0.dp))) {
        CvRow(
            name,
            Modifier.reorderHandle(reorder, key, hold = true, enabled = move, onHold = { up = true }, onPull = { up = false }, onStep = { order.step(p.id, it) })
                .drawBehind { if (held) { val x = 12.dp.toPx(); drawRoundRect(face, Offset(-x, 0f), Size(size.width + x * 2, size.height), CornerRadius(16.dp.toPx())) } },
            onClick = onOpen, lead = { PageMark(p, store, tones, size = 32.dp) }, trail = kind, line = line && !held,
            onLongClick = if (move) null else ({ up = true }), longLabel = "메뉴",
        )
        CvMenu(up, { up = false }, menu(), MenuPlace.Block, name)
    }
}

@Composable
internal fun rememberStarOrder(app: AppContainer, store: ProjectStore, notice: CvNotice, now: List<WikiPage>): StarOrder {
    val o = remember(store) { StarOrder(app, store, notice) }
    LaunchedEffect(now) { o.follow(now) }
    return o
}

/** 옮기는 두 줄의 메뉴. 목록의 끝에서는 누를 수 없다. */
internal fun stepItems(at: Int, count: Int, back: String = "위로 이동", on: String = "아래로 이동", step: (Int) -> Unit): List<MenuItem> = listOf(
    MenuItem(back, Ic.Up, enabled = at > 0) { step(-1) }, MenuItem(on, Ic.Down, enabled = at < count - 1) { step(1) },
)
