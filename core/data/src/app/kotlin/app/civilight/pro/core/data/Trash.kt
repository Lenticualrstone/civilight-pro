package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.BlockSpot
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.TRASH_DAYS
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.model.TrashLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

/**
 * 휴지통 화면의 한 줄. 되살릴 내용은 파일에만 있다.
 * 숨긴 프로젝트의 것도 들어 있으니 화면이 [projectId]와 설정의 `hiddenProjects`로 거른다(통째로 지운 프로젝트도 [projectId]가 그 id).
 */
data class TrashEntry(
    /** [ProjectRepository.restore] · [ProjectRepository.purge]에 넘기는 id. */
    val id: String,
    /** [TrashKind] */
    val kind: String,
    /** 문서 · 장 · 프로젝트 제목. 블록은 글의 앞부분(한 줄). */
    val title: String,
    /** 있던 자리: 블록 = 장 제목, 문서 = 종류 이름, 나머지는 「원고」 「메모」 「관계도」 「프로젝트」. */
    val place: String,
    val deletedAt: Long,
    /** 어느 프로젝트의 것인지. null = 메모(프로젝트 밖). */
    val projectId: String?,
    val projectTitle: String,
    /** 블록이면 대사 · 지침 · 장면. 아니면 null. */
    val blockType: BlockType? = null,
) {
    /** 영구 삭제까지 남은 날. 지운 날은 [TRASH_DAYS], 0이면 다음에 앱을 켤 때 지워진다. */
    fun daysLeft(now: Long): Int = (TRASH_DAYS - (now - deletedAt).coerceAtLeast(0) / DAY).coerceAtLeast(0).toInt()

    private companion object { const val DAY = 24L * 60 * 60 * 1000 }
}

/** 되살리면 어디로 돌아가는지(확인 창의 설명). [ProjectRepository.restore]가 그대로 한다. */
sealed interface RestorePlan {
    /** 원래 자리로. [place] = [TrashEntry.place](장 이름이 바뀌었으면 지금 이름). */
    data class Original(val place: String) : RestorePlan
    /** 속한 장도 휴지통에 있다 — 함께 되살린다. */
    data class WithParent(val chapterTitle: String) : RestorePlan
    /** 원래 자리의 앞뒤 블록이 모두 없다 — 그 장의 맨 끝으로. */
    data class AppendTo(val chapterTitle: String) : RestorePlan
    /** 속한 장이 아예 없다 — 같은 이름의 새 장을 만들어 그 안으로. */
    data object NewParent : RestorePlan
}

/** 되살린 것이 있는 곳(「열기」). 메모 · 노드 노트의 [projectId]는 [ProjectRepository.NOTES_ID]. */
data class RestoreTarget(
    val projectId: String,
    val chapterId: String? = null,
    val blockId: String? = null,
    val pageId: String? = null,
    val mapId: String? = null,
)

/** 지운 것의 원래 id(문서 · 장 · 맵 · 블록). */
internal val TrashItem.target: String get() = page?.id ?: chapter?.id ?: map?.id ?: blocks.firstOrNull()?.id ?: id

/**
 * 모든 저장소의 휴지통 목록과, 아직 파일에 적지 못한 항목의 내용.
 * 지우면 여기에 먼저 넣고([put]) 화면에 바로 보인다. 원본에서 빼는 파일 일은 그 앞에 [settle]을 불러, 휴지통에 적힌 뒤에만 뺀다.
 * 화면과 [Io] 줄 양쪽에서 부른다. 파일 일은 [Io] 줄에서만 한다.
 */
internal class TrashBin {
    /** 목록의 한 줄과, 내용을 읽지 않고도 알아야 하는 것. */
    class Kept(
        val entry: TrashEntry,
        val storeId: String,
        /** 지운 것의 원래 id(문서 · 장 · 맵 · 블록). */
        val target: String,
        val spot: BlockSpot? = null,
        val images: Set<String> = emptySet(),
        /** 문서를 지우며 다른 곳에서 뗀 것. 같은 곳에서 또 떼거나 이을 때 자리를 센다. */
        val links: TrashLinks? = null,
    ) {
        fun titled(projectTitle: String) = if (entry.projectTitle == projectTitle) this else Kept(entry.copy(projectTitle = projectTitle), storeId, target, spot, images, links)
    }

    /** 아직 파일에 적지 못한 항목. [whole]이 아니면 장의 원고를 아직 다 읽지 못한 것이라 적지 않는다. */
    private class Pending(val kept: Kept, val item: TrashItem, val whole: Boolean)

    private val lock = Any()
    private val kept = LinkedHashMap<String, Kept>()
    private val pending = LinkedHashMap<String, Pending>()
    /** 되살려서 목록에서는 뺐지만 파일은 아직 남은 것. */
    private val leaving = HashSet<String>()
    /** 읽지 못한 휴지통 항목이 있는 저장소 — 무슨 그림을 쓰는지 모르니 그림을 지우지 않는다. */
    private val murky = HashSet<String>()

    private val _entries = MutableStateFlow<List<TrashEntry>>(emptyList())
    /** 새것부터. */
    val entries: StateFlow<List<TrashEntry>> = _entries.asStateFlow()

    /** [lock]을 잠근 채로 부른다. */
    private fun publish() { _entries.value = kept.values.map { it.entry }.asReversed().sortedByDescending { it.deletedAt } }

    private fun change(block: () -> Unit) = synchronized(lock) { block(); publish() }

    fun find(id: String): Kept? = synchronized(lock) { kept[id] }
    fun all(): List<Kept> = synchronized(lock) { kept.values.toList() }
    fun of(storeId: String): List<Kept> = synchronized(lock) { kept.values.filter { it.storeId == storeId } }

    /** 프로젝트가 통째로 휴지통에 있는지. */
    fun isTrashed(projectId: String): Boolean = synchronized(lock) { kept[projectId]?.entry?.kind == TrashKind.Project }

    /** 이 저장소에서 지운 문서들이 뗀 것. [except] 항목은 빼고. */
    fun links(storeId: String, except: String? = null): List<TrashLinks> = of(storeId).filter { it.entry.id != except }.mapNotNull { it.links }

    /** 이 저장소에서 지운 [target](문서 · 장 · 맵 id) 가운데 가장 나중 것. */
    fun ofTarget(storeId: String, target: String): Kept? = of(storeId).filter { it.target == target }.maxByOrNull { it.entry.deletedAt }

    /** 되살리면 이 그림을 쓰게 될 것이 있는지. 알 수 없으면 true. */
    fun usesImage(storeId: String, path: String): Boolean = synchronized(lock) { storeId in murky || kept.values.any { it.storeId == storeId && path in it.images } }

    // ── 넣기 ────────────────────────────────────────────
    private var lastStamp = 0L

    /** 지운 때. 같은 순간에 여럿을 지워도 하나씩 늘려, 다시 켠 뒤에도 지운 차례대로 보이게 한다. */
    fun stamp(now: Long): Long = synchronized(lock) {
        lastStamp = if (now <= lastStamp && lastStamp - now < 1000) lastStamp + 1 else now
        lastStamp
    }

    fun put(storeId: String, projectTitle: String, item: TrashItem, whole: Boolean = true) = change {
        val k = kept(storeId, projectTitle, item)
        pending[item.id] = Pending(k, item, whole)
        // 통째로 휴지통에 있는 프로젝트의 것은 따로 보이지 않는다(되살리면 보인다).
        if (kept[storeId] == null) kept[item.id] = k
    }

    /** 아직 적지 못한 항목의 내용을 바꾼다. 그 사이 되살렸거나 영구 삭제했으면 아무것도 하지 않는다. */
    fun amend(id: String, whole: Boolean? = null, edit: (TrashItem) -> TrashItem) = change {
        val p = pending[id] ?: return@change
        val item = edit(p.item)
        val k = kept(p.kept.storeId, p.kept.entry.projectTitle, item)
        pending[id] = Pending(k, item, whole ?: p.whole)
        if (id in kept) kept[id] = k
    }

    /** 넣지 않기로 했다(원본을 지우지 못함). */
    fun forget(id: String) = change { pending -= id; kept -= id }

    /** [Io] 줄에서. 아직 적지 못한 항목 가운데 [which]인 것을 파일에 적는다. 적지 못하면 던진다. */
    fun settle(storeId: String, folder: ProjectFolder, which: (TrashItem) -> Boolean) {
        val todo = synchronized(lock) { pending.values.filter { it.whole && it.kept.storeId == storeId && which(it.item) } }
        for (p in todo) {
            folder.writeTrash(p.item)
            synchronized(lock) { if (pending[p.item.id] === p) pending -= p.item.id }
        }
    }

    /** [Io] 줄에서. 항목의 내용. 파일이 없어졌거나 읽지 못하면 null. */
    fun read(id: String, folder: ProjectFolder): TrashItem? = synchronized(lock) { pending[id] }?.item ?: folder.readTrash(id)

    /** 장의 원고가 다 담겼는지(파일에 적힌 것은 늘 그렇다). */
    fun isWhole(id: String): Boolean = synchronized(lock) { pending[id]?.whole != false }

    // ── 빼기 ────────────────────────────────────────────
    /** 되살렸다: 목록에서 바로 뺀다. 파일은 되살린 글이 적힌 뒤에 지우고 [left]를 부른다. */
    fun leave(id: String) = change { pending -= id; kept -= id; leaving += id }
    fun left(id: String) = synchronized(lock) { leaving -= id }

    /** [Io] 줄에서. 영구 삭제. 파일을 지우지 못했으면 목록에 둔 채 false. */
    fun erase(id: String, folder: ProjectFolder): Boolean {
        try { folder.deleteTrash(id) } catch (_: IOException) { return false }
        change { pending -= id; kept -= id }
        return true
    }

    /** 저장소 하나가 영영 없어졌다. */
    fun dropStore(storeId: String) = change {
        kept.values.removeAll { it.storeId == storeId }
        pending.values.removeAll { it.kept.storeId == storeId }
        murky -= storeId
    }

    // ── 읽기 ────────────────────────────────────────────
    /**
     * [Io] 줄에서. 이 저장소의 휴지통을 디스크와 맞춘다. 아직 적지 못한 것은 그대로 둔다.
     * 목록에 보이는 것은 한 번 적으면 바뀌지 않아, 새로 생긴 파일만 읽는다(웹이 저장할 때마다 부른다).
     */
    fun load(storeId: String, projectTitle: String, folder: ProjectFolder) {
        var blur = false
        val known = of(storeId).associateBy { it.entry.id }
        val read = runCatching { folder.listTrashIds() }.getOrElse { blur = true; emptyList() }.mapNotNull { id ->
            known[id]?.titled(projectTitle) ?: folder.readTrash(id)?.let { kept(storeId, projectTitle, it) }.also { if (it == null) blur = true }
        }
        change {
            kept.values.removeAll { it.storeId == storeId }
            read.filter { it.entry.id !in leaving }.forEach { kept[it.entry.id] = it }
            pending.values.filter { it.kept.storeId == storeId }.forEach { kept[it.item.id] = kept(storeId, projectTitle, it.item) }
            if (blur) murky += storeId else murky -= storeId
        }
    }

    /** 통째로 휴지통에 있는 프로젝트: 그 한 줄만 보인다. */
    fun loadTrashed(projectId: String, title: String, at: Long) = change {
        kept.values.removeAll { it.storeId == projectId }
        kept[projectId] = Kept(TrashEntry(projectId, TrashKind.Project, title, "프로젝트", at, projectId, title), projectId, projectId)
    }

    /** 통째로 되살렸다: 그 한 줄만 뺀다. 아직 적지 못한 항목은 그대로 두고, 안의 것은 [load]가 다시 보인다. */
    fun untrash(projectId: String) = change { kept -= projectId }

    /** 없어졌거나 열 수 없는 저장소의 것을 뺀다. */
    fun keepOnly(storeIds: Set<String>) = change { kept.values.removeAll { it.storeId !in storeIds } }

    /** 프로젝트 이름이 바뀌었다. */
    fun retitle(projectId: String, title: String) {
        synchronized(lock) {
            val old = kept.values.filter { it.storeId == projectId && it.entry.projectTitle != title }
            if (old.isEmpty()) return
            old.forEach { kept[it.entry.id] = it.titled(title) }
            publish()
        }
    }

    private fun kept(storeId: String, projectTitle: String, item: TrashItem) = Kept(
        TrashEntry(
            item.id, item.kind, item.title, item.place, item.deletedAt, storeId.takeIf { it != ProjectRepository.NOTES_ID }, projectTitle,
            blockType = item.blocks.singleOrNull()?.type.takeIf { item.kind == TrashKind.Block },
        ),
        storeId, target = item.target,
        spot = item.spot, images = item.images, links = item.links,
    )
}
