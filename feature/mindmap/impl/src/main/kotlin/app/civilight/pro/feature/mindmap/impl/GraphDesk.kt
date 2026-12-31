package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import app.civilight.pro.core.data.ProjectStore

/** 관계도가 적히는 곳. 저장소와 사이를 두어, 시험에서도 화면과 같은 길을 밟는다. */
internal interface Shelf {
    /** 메모 관계도(선은 그냥 선, 위키 관계와 상관없음). */
    val note: Boolean
    /** 고칠 수 없음: 읽기 전용 · 웹 편집 중 · 그 사이 지워진 메모 관계도. */
    val shut: Boolean
    fun read(): Board
    /** 적지 못했으면 false. */
    fun write(old: Board, new: Board): Boolean
}

/** 프로젝트의 관계도, [mapId]가 있으면 메모 관계도. */
internal class StoreShelf(private val store: ProjectStore, private val mapId: String?) : Shelf {
    override val note get() = mapId != null
    override val shut get() = store.readOnly || mapId != null && store.maps.value[mapId] == null
    override fun read() = Board(
        (if (mapId != null) store.maps.value[mapId] else store.map.value) ?: if (mapId != null) blankMap(mapId) else blankMap(),
        if (mapId != null) null else store.pages.value.associate { it.id to it.relations },
    )
    override fun write(old: Board, new: Board): Boolean {
        new.relations?.forEach { (id, list) -> if (list != old.relations?.get(id)) store.page(id)?.let { store.updatePage(it.copy(relations = list)) } }
        return new.map == old.map || store.updateMap(new.map)
    }
}

/** 관계도를 고치는 한 길. 늘 저장소의 지금 값에서 시작하고, 바뀐 것이 없으면 쓰지 않는다. 고친 것은 되돌릴 수 있게 쌓아 둔다. */
@Stable
internal class GraphDesk(private val shelf: Shelf) {
    /** 되돌릴 한 걸음. */
    class Step internal constructor(internal val before: Board, internal val after: Board)

    private val steps = mutableStateListOf<Step>()
    val canUndo get() = steps.isNotEmpty()
    val isNote get() = shelf.note

    fun board() = shelf.read()

    /** 고친다. 저장하지 못했거나 바뀐 것이 없으면 null. */
    fun edit(change: (Board) -> Board): Step? {
        val before = board()
        return if (quiet(change)) mark(before) else null
    }

    private var streak: Triple<Step, Any, Long>? = null

    /** [edit]와 같되, 같은 [key]로 잇달아 고친 것은 한 걸음으로 묶는다(화살표로 조금씩 옮기기). */
    fun nudge(key: Any, now: Long = System.currentTimeMillis(), change: (Board) -> Board): Step? {
        val before = board()
        if (!quiet(change)) return null
        val last = streak?.takeIf { it.first === steps.lastOrNull() && it.second == key && now - it.third < STREAK && it.first.after == before }?.first
        if (last != null) steps -= last
        return mark(last?.before ?: before).also { s -> streak = s?.let { Triple(it, key, now) } }
    }

    /** 되돌리기에 쌓지 않고 고친다(쓰는 중의 글 · 위키에 맞추기). 끝나면 [mark]로 한 걸음을 남긴다. */
    fun quiet(change: (Board) -> Board): Boolean {
        if (shelf.shut) return false
        val now = board()
        val next = change(now)
        return next != now && shelf.write(now, next)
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
        // 고칠 수 없는 동안 누른 되돌리기는 잃지 않고 남겨 둔다.
        if (shelf.shut) return false
        steps -= s
        return quiet { it.reverted(s.before, s.after) }
    }

    /** 위키에서 바뀐 관계를 선에 맞춘다. */
    fun follow() { quiet { it.synced() } }

    private companion object { const val KEEP = 50; const val STREAK = 1000L }
}
