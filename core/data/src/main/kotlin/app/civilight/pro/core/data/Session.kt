package app.civilight.pro.core.data

import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.BlockType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException

/** 쓰던 글 하나: 아직 원고나 메모에 넣지 않은 것, 또는 블록을 고치던 것. */
@Serializable
data class Draft(
    val text: String,
    val type: BlockType? = null,
    /** 고른 화자(인물 문서 id). */
    val speaker: String? = null,
    /** 편집 중이던 블록 id. null = 새 글. */
    val editing: String? = null,
    /** 이 블록 바로 아래에 끼워 넣을 참이었다. null = 맨 끝. */
    val after: String? = null,
    val cursor: Int = 0,
)

/** 보던 자리: 맨 위에 보이던 줄([itemId])과 거기서 어긋난 만큼([offset], 음수일 수 있다). */
@Serializable
data class ScrollMark(val itemId: String, val offset: Int = 0)

/** 관계도에서 보던 자리와 배율. 좌표의 뜻은 화면이 정한다. */
@Serializable
data class MapView(val x: Float, val y: Float, val zoom: Float)

/** 최근에 연 것. [kind] = "page" | "chapter", [at] = 연 때. */
@Serializable
data class RecentRef(val kind: String, val id: String, val at: Long)

/**
 * 이어 쓰기: 쓰던 글 · 보던 화면과 자리. `files/session.json` 하나에 두고, 기기에만 있다(웹 연결 · 내보내기에 들어가지 않는다).
 * 만들 때 바로 읽는다 — 첫 화면이 쓰던 글을 되살리기 전에 빈 것으로 덮지 않게. 바꾸면 [SAVE_DELAY] 동안 모아 쓴다([flush] = 지금 바로).
 *
 * 열쇠는 화면이 정한다: 장 id, `"notes"`, 또는 그 안에 id가 든 글(`"wiki:prj_…"`). 숨긴 프로젝트의 것도 들어 있으니
 * 여러 프로젝트의 것을 함께 보일 때는 화면이 거른다.
 */
class SessionStore internal constructor(filesDir: File, private val scope: CoroutineScope) {
    private val file = File(filesDir, "session.json")

    /** 아래 칸은 모두 이것을 잠그고 만진다(화면과 [Io] 줄 양쪽에서 부른다). */
    private val lock = Any()
    private var where: String? = null
    private val drafts = LinkedHashMap<String, Draft>()
    private val scrolls = LinkedHashMap<String, ScrollMark>()
    private val maps = LinkedHashMap<String, MapView>()
    private val recents = LinkedHashMap<String, List<RecentRef>>()
    /** 아직 파일에 없는 것이 있는지. */
    private var unsaved = false
    private var timer = false

    /** 파일에서 읽은 그대로. 켠 뒤에 바뀐 것은 치우지 않게 견준다([keepOnly]). */
    private val old: Saved = read()

    init {
        where = old.place
        drafts += old.drafts
        scrolls += old.scrolls
        maps += old.maps
        recents += old.recents
    }

    /** 보던 화면. 껍데기가 화면 목록을 글로 바꿔 둔다. */
    var place: String?
        get() = synchronized(lock) { where }
        set(value) = change { if (where == value) false else { where = value; true } }

    fun draft(key: String): Draft? = synchronized(lock) { drafts[key] }

    /** 쓰던 글을 둔다(null = 치움). 글자를 칠 때마다 불러도 된다. */
    fun setDraft(key: String, draft: Draft?) = change { drafts.keep(key, draft) }

    fun scroll(key: String): ScrollMark? = synchronized(lock) { scrolls[key] }

    /** 보던 자리를 둔다(null = 처음 자리). */
    fun setScroll(key: String, mark: ScrollMark?) = change {
        scrolls.keep(key, mark).also { while (scrolls.size > MAX_SCROLLS) scrolls -= scrolls.keys.first() }
    }

    /**
     * 장 [chapterId]의 블록 [blockId]가 다른 장으로 갔다. 「이 블록 아래에 끼우기」와 보던 자리가 그 블록을 가리키면 앞([before])이나 뒤([after]) 블록으로 맞춘다.
     * 쓰던 글은 그대로 두고, 받는 장의 쓰던 글도 건드리지 않는다. 그 블록을 편집하던 글은 화면이 다시 열 때 새 글로 돌려준다([Draft.editing]).
     */
    internal fun blockMoved(chapterId: String, blockId: String, before: String?, after: String?) = change {
        var any = false
        // 화면이 장 id 뒤에 덧붙인 열쇠(편집하는 동안 옆에 둔 새 글)도 같은 장의 것이다.
        for ((key, d) in drafts.entries.toList().map { it.key to it.value }) {
            if (d.after != blockId || !key.startsWith(chapterId) || key.getOrNull(chapterId.length)?.isLetterOrDigit() == true) continue
            drafts[key] = d.copy(after = before)
            any = true
        }
        if (scrolls[chapterId]?.itemId == blockId) any = scrolls.keep(chapterId, (after ?: before)?.let(::ScrollMark)) || any
        any
    }

    fun mapView(projectId: String): MapView? = synchronized(lock) { maps[projectId] }

    /** 숫자가 아닌 값(셈이 어긋난 화면)은 받지 않는다. */
    fun setMapView(projectId: String, view: MapView?) {
        if (view == null || view.x.isFinite() && view.y.isFinite() && view.zoom.isFinite()) change { maps.keep(projectId, view) }
    }

    /** 이 프로젝트에서 최근에 연 것, 새것부터 [MAX_RECENTS]개까지. 그 사이 지운 것은 화면이 거른다. */
    fun recent(projectId: String): List<RecentRef> = synchronized(lock) { recents[projectId] }.orEmpty()

    /** [kind] = "page" | "chapter". */
    fun touchRecent(projectId: String, kind: String, id: String) = change {
        val rest = recents[projectId].orEmpty().filter { it.kind != kind || it.id != id }
        recents[projectId] = (listOf(RecentRef(kind, id, System.currentTimeMillis())) + rest).take(MAX_RECENTS)
        true
    }

    /** 최근에 연 것을 모두 잊는다(찾기의 「지우기」). */
    fun clearRecent(projectId: String) = change { recents.remove(projectId) != null }

    /** 바뀌었으면 맨 뒤에 넣고 true. */
    private fun <T> LinkedHashMap<String, T>.keep(key: String, value: T?): Boolean {
        if (this[key] == value) return false
        remove(key)
        if (value != null) this[key] = value
        return true
    }

    // ── 파일 ────────────────────────────────────────────
    /** 읽은 것 · 쓸 것의 모양. */
    @Serializable
    private class Saved(
        val place: String? = null,
        val drafts: Map<String, Draft> = emptyMap(),
        val scrolls: Map<String, ScrollMark> = emptyMap(),
        val maps: Map<String, MapView> = emptyMap(),
        val recents: Map<String, List<RecentRef>> = emptyMap(),
    )

    /** 하나하나 따로 읽는다 — 모르는 값이 하나 섞였다고 쓰던 글을 모두 잃지 않게. */
    private fun read(): Saved {
        val text = if (file.isFile) runCatching { file.readText() }.getOrNull() else null
        if (text == null) return Saved()
        val all = runCatching { SessionJson.parseToJsonElement(text).jsonObject }.getOrNull()
        if (all == null) {
            // 깨진 파일은 덮기 전에 따로 남긴다(쓰던 글이 들어 있을 수 있다).
            runCatching { ProjectFolder.atomicWrite(File(file.parentFile, "${file.name}.unread"), text) }
            return Saved()
        }
        fun <T> part(name: String, serializer: KSerializer<T>): Map<String, T> = (all[name] as? JsonObject).orEmpty().entries
            .mapNotNull { (key, v) -> runCatching { key to SessionJson.decodeFromJsonElement(serializer, v) }.getOrNull() }.toMap()
        return Saved(
            runCatching { all["place"]?.jsonPrimitive?.contentOrNull }.getOrNull(),
            part("drafts", Draft.serializer()), part("scrolls", ScrollMark.serializer()), part("maps", MapView.serializer()),
            part("recents", ListSerializer(RecentRef.serializer())),
        )
    }

    private fun change(edit: () -> Boolean) {
        synchronized(lock) {
            if (!edit()) return
            unsaved = true
            if (timer) return
            timer = true
        }
        scope.launch(Io) {
            delay(SAVE_DELAY)
            synchronized(lock) { timer = false }
            save()
        }
    }

    /** [Io] 줄에서. 쓰지 못했으면 다음에 바꾸거나 [flush]할 때 다시 쓴다. */
    private fun save() {
        val now = synchronized(lock) {
            if (!unsaved) return
            unsaved = false
            Saved(where, drafts.toMap(), scrolls.toMap(), maps.toMap(), recents.toMap())
        }
        try {
            ProjectFolder.atomicWrite(file, SessionJson.encodeToString(Saved.serializer(), now))
        } catch (_: IOException) {
            synchronized(lock) { unsaved = true }
        }
    }

    /** 모아 둔 것을 지금 쓴다(앱이 뒤로 갈 때). 다 쓰면 돌아온다. */
    suspend fun flush() = withContext(Io) { save() }

    // ── 치우기 ──────────────────────────────────────────
    /** 앱을 켤 때 한 번: 기기에 더는 없는 프로젝트 · 장의 것을 치운다. */
    internal suspend fun tidy(projects: ProjectRepository) {
        projects.loaded.first { it }
        withContext(Io) { projects.livingIds()?.let(::keepOnly) }
    }

    /** 열쇠에 든 id가 [living]에 없으면 치운다. 켠 뒤에 새로 둔 것은 건드리지 않는다(막 만든 장은 아직 디스크에 없을 수 있다). */
    private fun keepOnly(living: Set<String>) = change {
        // 화면이 id 뒤에 무엇을 붙였을 수 있다 — 앞부분이라도 있는 것이면 남긴다.
        fun gone(id: String) = id.indices.none { id.substring(0, it + 1) in living }
        fun <T> LinkedHashMap<String, T>.dropGone(before: Map<String, T>) =
            entries.removeAll { (key, v) -> v === before[key] && IdInKey.findAll(key).any { gone(it.groupValues[1]) } }
        // 하나라도 바뀌었으면 쓴다(앞에서 멈추지 않게 따로 부른다).
        listOf(drafts.dropGone(old.drafts), scrolls.dropGone(old.scrolls), maps.dropGone(old.maps), recents.dropGone(old.recents)).any { it }
    }

    private companion object {
        const val SAVE_DELAY = 300L
        const val MAX_RECENTS = 12
        const val MAX_SCROLLS = 400
        /** [app.civilight.pro.core.model.Ids]가 만드는 모양: 프로젝트 · 장 · 문서 · 메모 · 관계도. */
        val IdInKey = Regex("(?:^|[^a-z0-9_-])((?:prj|ch|pg|nt|map)_[a-z0-9_-]+)")
        val SessionJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    }
}
