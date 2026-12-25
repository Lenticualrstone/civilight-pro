package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import app.civilight.pro.core.data.ProjectStore

/**
 * 관계도를 고치는 한 길. 늘 저장소의 지금 값에서 시작하고, 바뀐 것이 없으면 쓰지 않는다. 고친 것은 되돌릴 수 있게 쌓아 둔다.
 * [mapId]가 있으면 메모 관계도(선은 그냥 선, 위키 관계와 상관없음).
 */
@Stable
internal class GraphDesk(private val store: ProjectStore, val mapId: String?) {
    /** 되돌릴 한 걸음. */
    class Step internal constructor(internal val before: Board, internal val after: Board)

    private val steps = mutableStateListOf<Step>()
    val canUndo get() = steps.isNotEmpty()

    fun board() = Board(
        (if (mapId != null) store.maps.value[mapId] else store.map.value) ?: if (mapId != null) blankMap(mapId) else blankMap(),
        if (mapId != null) null else store.pages.value.associate { it.id to it.relations },
    )

    /** 고친다. 저장하지 못했거나 바뀐 것이 없으면 null. */
    fun edit(change: (Board) -> Board): Step? {
        val before = board()
        return if (quiet(change)) mark(before) else null
    }

    /** 되돌리기에 쌓지 않고 고친다(쓰는 중의 글 · 위키에 맞추기). 끝나면 [mark]로 한 걸음을 남긴다. */
    fun quiet(change: (Board) -> Board): Boolean {
        // 그 사이 지워진 메모 관계도를 되살리지 않는다.
        if (store.readOnly || mapId != null && store.maps.value[mapId] == null) return false
        val now = board()
        val next = change(now)
        if (next == now) return false
        next.relations?.forEach { (id, list) -> if (list != now.relations?.get(id)) store.page(id)?.let { store.updatePage(it.copy(relations = list)) } }
        return next.map == now.map || store.updateMap(next.map)
    }

    fun mark(before: Board): Step? {
        val s = Step(before, board())
        if (s.before == s.after) return null
        steps += s
        if (steps.size > KEEP) steps.removeAt(0)
        return s
    }

    /** [step](없으면 마지막 것)을 물린다. */
    fun undo(step: Step? = steps.lastOrNull()): Boolean {
        val s = step ?: return false
        steps -= s
        return quiet { it.reverted(s.before, s.after) }
    }

    /** 위키에서 바뀐 관계를 선에 맞춘다. */
    fun follow() { quiet { it.synced() } }

    private companion object { const val KEEP = 50 }
}
