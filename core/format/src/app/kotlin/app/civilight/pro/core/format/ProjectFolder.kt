package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.LostLine
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.UnreadKind
import app.civilight.pro.core.model.UnreadPart
import app.civilight.pro.core.model.WikiPage
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * `.cvlt`과 같은 계층을 푼 작업 폴더. 항목 하나 = 파일 하나, 저장은 임시 파일 → 교체.
 *
 * 읽지 못한 것은 버리지 않는다([unread]).
 * - 읽지 못한 파일과 글자가 깨진 채 읽힌 파일은 원본을 `.unread/<원래 경로>`에 한 번 복사해 둔다(같은 내용이면 다시 만들지 않음).
 *   복사하지 못했으면 그 파일을 덮거나 지우는 일을 모두 거절한다.
 * - 원고의 읽지 못한 줄은 다음 저장에도 그 자리에 원문 그대로 다시 쓴다.
 * - 읽지 못한 위키 문서 파일은 지우거나 덮지 않는다.
 * - 이 앱이 모르는 칸은 다시 쓸 때 그대로 붙인다([UnknownKeys]).
 *
 * 읽기 · 쓰기는 한 줄에서 차례로 부른다(스레드 안전하지 않음).
 */
class ProjectFolder(
    val root: File,
    /** 읽지 못한 원본을 `.unread/`에 남길지. 남의 폴더를 읽기만 할 때(사본으로 열기) 끈다. */
    private val keepOriginals: Boolean = true,
) {

    private val unknown = UnknownKeys()

    fun exists() = projectFile.exists()

    // ── 프로젝트 ─────────────────────────────────────────
    private val projectFile get() = File(root, Layout.PROJECT)

    /** 읽을 때 기본 분류 「사건」이 없으면 더한다([ProjectMigration]). 저장은 다음에 고칠 때. */
    fun readProject(): ProjectMeta {
        // 다른 물건([setAside])이 적었을 수 있다 — 저장소를 다시 읽을 때 함께 새로 본다.
        replacedRead = null
        val bytes = projectFile.readBytes()
        keepIfTorn(Layout.PROJECT, bytes)
        val text = bytes.decodeToString()
        // 읽지 못하는 까닭을 부르는 쪽이 가리도록 그대로 던진다.
        return ProjectMigration.migrate(unknown.decode(ProjectMeta.serializer(), text) { Layout.PROJECT } ?: CvltJson.decodeFromString(ProjectMeta.serializer(), text))
    }

    fun writeProject(meta: ProjectMeta) {
        root.mkdirs()
        requireKept(Layout.PROJECT)
        atomicWrite(projectFile, unknown.encode(ProjectMeta.serializer(), meta, Layout.PROJECT))
    }

    /** `project.json`에서 [changes] 칸만 바꾼다. 앱이 모르는 칸(새 형식)은 그대로 둔다. */
    fun patchProject(changes: Map<String, JsonElement>) {
        val bytes = projectFile.readBytes()
        keepIfTorn(Layout.PROJECT, bytes)
        requireKept(Layout.PROJECT)
        val old = CvltJson.parseToJsonElement(bytes.decodeToString()) as? JsonObject ?: throw IOException("project.json을 읽을 수 없음")
        atomicWrite(projectFile, JsonObject(old + changes).toString())
    }

    /** 깨진 `project.json`의 원본을 `.unread/`에 남기고 [meta]로 새로 쓴다(메모 저장소처럼 이름표만 든 것에만). */
    fun replaceBrokenProject(meta: ProjectMeta) {
        if (!keep(Layout.PROJECT)) throw IOException("원본을 따로 보관하지 못함: ${Layout.PROJECT}")
        writeProject(meta)
    }

    /** `project.json`이 깨졌어도 제목이 남아 있으면 그것. */
    fun looseTitle(): String? = runCatching { Salvage.string(projectFile.readText(), "title") }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /** 점으로 시작하지 않는 파일이 하나라도 있는지(빈 폴더만 남은 것은 프로젝트가 아니다). */
    fun hasContent(): Boolean = root.walkTopDown().onEnter { it == root || !it.name.startsWith(".") }.any { it.isFile && !it.name.startsWith(".") }

    // ── 읽지 못한 것 ─────────────────────────────────────
    /** 읽지 못한 원고 줄 하나. 앞 블록 id로 자리를 기억하고, 그 블록이 없어지면 번째 자리로. */
    private class Raw(val line: ByteArray, val after: String?, val at: Int, val id: String?, val type: String?)

    /** 장 id → 읽지 못한 줄. 열쇠가 있으면 그 장의 블록 파일을 읽어 본 것이다(없으면 빈 목록). */
    private val raws = LinkedHashMap<String, List<Raw>>()
    private val chapterTitles = HashMap<String, String>()
    private var chapterIds = emptyList<String>()
    private var chapterParts = emptyList<UnreadPart>()
    /** 파일 경로 → 읽지 못한 문서. */
    private val pageParts = LinkedHashMap<String, UnreadPart>()
    private val mapParts = LinkedHashMap<String, List<UnreadPart>>()
    /** 원본을 아직 따로 두지 못한 파일. 덮거나 지우기 전에 다시 해 보고, 안 되면 하지 않는다([requireKept]). */
    private val unkept = HashSet<String>()

    /** 지금까지 읽은 것 가운데 읽지 못한 부분: 장 → 원고 줄 → 문서 → 관계도 → 웹의 글을 덮은 것([keepReplaced]). 읽을 때마다 새로 맞춘다. */
    val unread: List<UnreadPart>
        get() = chapterParts + raws.entries.sortedBy { chapterIds.indexOf(it.key) }.flatMap { (id, list) -> blockParts(id, list) } +
            pageParts.values + mapParts.values.flatten() + replaced.map { UnreadPart(it.kind, it.title, REPLACED, it.path) }

    /** 이어진 줄끼리 한 부분으로. */
    private fun blockParts(chapterId: String, list: List<Raw>): List<UnreadPart> {
        val runs = ArrayList<MutableList<Raw>>()
        for (r in list.sortedBy { it.at }) {
            val run = runs.lastOrNull()
            if (run != null && run.last().at + 1 == r.at) run += r else runs += mutableListOf(r)
        }
        return runs.map { run ->
            val name = when (run.map { it.type }.distinct().singleOrNull()) {
                "dialogue" -> "대사"
                "direction" -> "지침"
                "scene" -> "장면"
                else -> "블록"
            }
            UnreadPart(
                UnreadKind.Block, chapterTitles[chapterId] ?: UNTITLED_CHAPTER, "$name ${run.size}개 · ${run.first().at + 1}번째 자리",
                "${Layout.blocks(chapterId)}#${run.first().at + 1}",
            )
        }
    }

    /**
     * [rel]의 지금 내용을 `.unread/`에 남긴다. 이미 같은 것([same])이 있으면 그대로, 다르면 옆에 번호를 붙여 하나 더.
     * 남겼으면(이미 있었으면) true.
     */
    private fun keep(rel: String, same: ((ByteArray) -> Boolean)? = null): Boolean {
        if (!keepOriginals) return true
        val ok = runCatching { copyAside(rel, read(rel), same) }.isSuccess
        if (ok) unkept -= rel else unkept += rel
        return ok
    }

    private fun copyAside(rel: String, now: ByteArray, same: ((ByteArray) -> Boolean)? = null) {
        val dot = rel.lastIndexOf('.').takeIf { it > rel.lastIndexOf('/') } ?: rel.length
        var n = 1
        while (true) {
            val copy = Layout.UNREAD + "/" + if (n == 1) rel else rel.substring(0, dot) + "~$n" + rel.substring(dot)
            if (!isFile(copy)) return atomicWrite(File(root, copy), now)
            val old = read(copy)
            if (same?.invoke(old) ?: old.contentEquals(now)) return
            n++
        }
    }

    /** 읽은 [bytes]에 깨진 글자가 있으면 원본을 따로 둔다 — 다시 쓰면 그 글자를 잃는다. */
    private fun keepIfTorn(rel: String, bytes: ByteArray) { if (hasBrokenLetters(bytes)) keep(rel) else unkept -= rel }

    /** 덮거나 지우기 전에: 원본을 아직 따로 두지 못했으면 한 번 더 해 보고, 안 되면 던진다. */
    private fun requireKept(rel: String) {
        if (rel in unkept && isFile(rel) && !keep(rel)) throw IOException("원본을 따로 보관하지 못함: $rel")
    }

    // ── 다른 곳(웹)에서 고친 것 ────────────────────────────
    /** [key]의 파일들. [key]: 파일 경로, `pages/<id>`(분류를 모르는 문서), `maps/<id>`, 폴더. */
    private fun filesOf(key: String): List<String> {
        val name = key.substringAfterLast('/')
        return when {
            isFile(key) -> listOf(key)
            key == "${Layout.PAGES}/$name" -> list(Layout.PAGES).map { "${Layout.PAGES}/$it/$name.json" }
            key == "${Layout.MAPS}/$name" -> listOf(Layout.canvas(name), Layout.sidecar(name))
            else -> list(key).filter { !it.startsWith(".") }.map { "$key/$it" }
        }.filter { isFile(it) }
    }

    /** [key]의 파일들이 지금 어떤지 나타내는 글 — 앞의 것과 다르면 그 사이 누가 고쳤다. 파일이 없으면 빈 글. */
    fun fingerprint(key: String): String = filesOf(key).joinToString("\n") { rel -> read(rel).let { "$rel ${it.size} ${it.contentHashCode()}" } }

    /** `.unread/`로 밀려난 웹의 글. [path] = 파일 경로 + `#web`. */
    @Serializable
    private class Replaced(val kind: UnreadKind, val title: String, val path: String, val at: Long)

    private var replacedRead: List<Replaced>? = null
    /** 읽지 못하면 없는 것으로 친다 — 글 자체는 `.unread/`에 그대로 있다. */
    private val replaced: List<Replaced>
        get() = replacedRead ?: runCatching { read(REPLACED_LIST) }.getOrNull()?.let { decode(ListSerializer(Replaced.serializer()), it.decodeToString()) }.orEmpty()
            .filter { System.currentTimeMillis() - it.at < REPLACED_DAYS * 24L * 60 * 60 * 1000 }.also { replacedRead = it }

    /**
     * 저장하지 못한 휴대폰 글로 [key]의 파일을 덮기 전에, 그 사이 웹이 고친 지금 내용을 `.unread/`에 남긴다. 남기지 못하면 던진다.
     * [title]이 있으면 무엇을 덮었는지도 적어 [REPLACED_DAYS]일 동안 [unread]에 보인다. 자리는 장 · 문서 · 맵마다 하나.
     */
    fun keepReplaced(key: String, title: String?, at: Long) {
        val files = filesOf(key)
        if (!files.all { keep(it) }) throw IOException("원본을 따로 보관하지 못함: $key")
        val first = files.firstOrNull()
        if (title != null && first != null && keepOriginals) tell(first, title, at)
    }

    /**
     * 웹이 늦게 보낸 글([bytes])을 제자리 [rel]에 쓰지 않고 `.unread/`에만 두고 [unread]에 보인다 — 그 사이 휴대폰에서 고쳐 휴대폰 글이 남는다.
     * 적지 못하면 던진다.
     */
    fun setAside(rel: String, bytes: ByteArray, at: Long) {
        copyAside(rel, bytes)
        val text = bytes.decodeToString()
        val title = when (rel.substringBefore('/')) {
            Layout.PAGES -> (decode(WikiPage.serializer(), text)?.title ?: Salvage.string(text, "title"))?.takeIf { it.isNotBlank() } ?: "제목을 알 수 없는 페이지"
            Layout.SCENARIOS -> writtenChapter(rel.split('/')[1])?.title ?: decode(Chapter.serializer(), text)?.title ?: UNTITLED_CHAPTER
            Layout.MAPS -> decode(MapSidecar.serializer(), text)?.title?.takeIf { it.isNotBlank() } ?: "관계도"
            Layout.PROJECT -> "프로젝트 정보"
            else -> return
        }
        tell(rel, title, at)
    }

    private fun tell(first: String, title: String, at: Long) {
        replacedRead = null
        val kind = when (first.substringBefore('/')) { Layout.SCENARIOS -> UnreadKind.Chapter; Layout.MAPS -> UnreadKind.Map; else -> UnreadKind.Page }
        val path = (if (kind == UnreadKind.Chapter) Layout.blocks(first.split('/')[1]) else first) + "#web"
        val next = replaced.filter { it.path != path } + Replaced(kind, title, path, at)
        atomicWrite(File(root, REPLACED_LIST), CvltJson.encodeToString(ListSerializer(Replaced.serializer()), next))
        replacedRead = next
    }

    /**
     * 「원본 파일 내보내기」에 담을 것(보일 이름 → 파일): 따로 둔 원본 전부 + 아직 따로 두지 못한 것 + 읽지 못한 장의 폴더.
     */
    fun unreadOriginals(): Map<String, File> {
        val out = LinkedHashMap<String, File>()
        val kept = File(root, Layout.UNREAD)
        kept.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.sorted()
            .forEach { out[it.relativeTo(kept).invariantSeparatorsPath] = it }
        fun add(rel: String) { if (rel !in out && isFile(rel)) out[rel] = File(root, rel) }
        for (p in chapterParts) p.path.substringBeforeLast('/').let { dir -> list(dir).filter { !it.startsWith(".") }.forEach { add("$dir/$it") } }
        // 웹의 글을 덮은 것은 따로 둔 사본이 원본이다 — 제자리에 있는 것은 휴대폰의 글.
        for (p in unread) if (!p.path.endsWith("#web")) add(p.path.substringBefore('#').removePrefix("${Layout.UNREAD}/"))
        unkept.sorted().forEach(::add)
        return out
    }

    // ── 위키 문서 ────────────────────────────────────────
    fun readPages(): List<WikiPage> {
        val found = LinkedHashMap<String, UnreadPart>()
        val pages = LinkedHashMap<String, WikiPage>()
        val from = HashMap<String, String>()
        for (rel in walk(Layout.PAGES)) {
            val page = (if (rel.endsWith(".json")) readPage(rel, found) else null) ?: continue
            // 분류를 옮기다 꺼지면 같은 문서가 두 곳에 남는다 — 나중에 고친 것만.
            val twin = pages[page.id]
            if (twin == null || twin.updatedAt <= page.updatedAt) { pages[page.id] = page; from[page.id] = rel }
            // 옛 것을 나중에 읽었으면 남는 것을 한 번 더 읽는다 — 기억한 모르는 칸([unknown])이 남는 것의 것이 되게.
            else from[page.id]?.let { readPage(it, found) }
        }
        pageParts.clear()
        pageParts.putAll(found)
        // 형식 1 문서(섹션 · 제목 링크)는 읽을 때 블록 · id 링크로 옮긴다. 저장은 다음에 고칠 때.
        return PageMigration.migrate(pages.values.toList())
    }

    /** 문서 하나만 찾아 읽는다(목록의 한 줄을 그리려고 문서를 모두 읽지 않게). 고쳐서 다시 쓸 것이면 [readPages]로 — 옛 형식을 옮기지 않는다. */
    fun findPage(id: String): WikiPage? {
        if (!Ids.isSafe(id)) return null
        return list(Layout.PAGES).map { Layout.page(it, id) }.filter(::isFile)
            .mapNotNull { rel -> runCatching { read(rel) }.getOrNull()?.let { decode(WikiPage.serializer(), it.decodeToString()) } }.maxByOrNull { it.updatedAt }
    }

    /** 이 분류의 문서 id들. 읽지 않고 파일 이름만 본다. */
    fun pageIds(kind: String): List<String> = list("${Layout.PAGES}/$kind").filter { it.endsWith(".json") && !it.startsWith(".") }.map { it.removeSuffix(".json") }

    /** 문서 파일 하나. 읽지 못하면 원본을 따로 두고 [lost]에 적은 뒤 null. */
    private fun readPage(rel: String, lost: MutableMap<String, UnreadPart>): WikiPage? {
        val text = runCatching { read(rel) }.getOrNull()
        // 목록을 만든 뒤 지워진 파일(웹이 지우는 중)은 못 읽은 것이 아니다.
        if (text == null && !isFile(rel)) return null
        val page = text?.let { b -> unknown.decode(WikiPage.serializer(), b.decodeToString()) { "${Layout.PAGES}/${it.id}" } }
        if (page != null) return page.also { keepIfTorn(rel, text) }
        keep(rel)
        lost[rel] = UnreadPart(
            UnreadKind.Page, text?.let { Salvage.string(it.decodeToString(), "title") }?.takeIf { it.isNotBlank() } ?: "제목을 알 수 없는 페이지",
            "페이지 전체", rel,
        )
        return null
    }

    /** 이 문서의 파일이 이미 있으면 거기 적힌 고친 때. 없거나 읽지 못하면 null(읽지 못한 것은 [writePage]가 비켜 둔다). */
    fun pageUpdatedAt(page: WikiPage): Long? = Layout.page(page.kind, page.id).let { if (isFile(it)) readPage(it, pageParts)?.updatedAt else null }

    /**
     * 읽지 못한 문서가 이 그림([image] = `media/…`)을 쓰는지 원문에서 찾는다: 제자리에 있는 것과 `.unread/`에 둔 것 모두.
     * 원문이 그림 이름에서 끊겼거나 원문을 읽지 못하면 쓰는 것으로 본다. 문서를 읽은 뒤에([readPages]) 부른다.
     */
    fun unreadMentions(image: String): Boolean {
        val files = pageParts.keys.map { File(root, it) }.filter { it.isFile } + File(root, "${Layout.UNREAD}/${Layout.PAGES}").walkTopDown().filter { it.isFile }
        return files.any { f ->
            val text = runCatching { f.readBytes() }.getOrNull()?.decodeToString()?.replace("\\/", "/")?.trimEnd('\u0000') ?: return@any true
            image in text || text.lastIndexOf("${Layout.MEDIA}/").let { it >= 0 && image.startsWith(text.substring(it)) }
        }
    }

    fun writePage(input: WikiPage) {
        // 형식 2: 본문은 blocks만. 아직 옮기지 않은 문서가 들어와도 섹션을 블록으로 바꿔 쓴다.
        val page = PageMigration.toBlocks(input).copy(sections = emptyList())
        require(Ids.isSafe(page.id) && Ids.isSafe(page.kind)) { "잘못된 id" }
        val rel = Layout.page(page.kind, page.id)
        if (rel in pageParts) stepAside(rel) else requireKept(rel)
        atomicWrite(File(root, rel), unknown.encode(WikiPage.serializer(), page, "${Layout.PAGES}/${page.id}"))
        // 분류가 바뀌었으면 이전 파일을 지운다(새 파일을 쓴 뒤에). 읽지 못한 파일은 두고 간다.
        for (dir in list(Layout.PAGES)) {
            val old = Layout.page(dir, page.id)
            if (dir != page.kind && old !in pageParts && isFile(old)) { requireKept(old); remove(old) }
        }
    }

    /** 읽지 못한 문서 파일이 새 문서의 자리를 차지하고 있으면 이름만 바꿔 비켜 둔다. */
    private fun stepAside(rel: String) {
        val part = pageParts[rel] ?: return
        if (isFile(rel)) {
            var n = 1
            var to: String
            do { to = rel.removeSuffix(".json") + "~unread$n.json"; n++ } while (File(root, to).exists())
            Files.move(File(root, rel).toPath(), File(root, to).toPath())
            pageParts[to] = part.copy(path = to)
            if (unkept.remove(rel)) unkept += to
        }
        pageParts -= rel
    }

    /** 문서 파일을 지운다(분류를 옮기다 남은 옛 파일까지). 읽지 못한 파일은 지우지 않는다. */
    fun deletePage(page: WikiPage) {
        require(Ids.isSafe(page.id))
        list(Layout.PAGES).map { Layout.page(it, page.id) }.filter { it !in pageParts && isFile(it) }.forEach { requireKept(it); remove(it) }
    }

    // ── 원고 ────────────────────────────────────────────
    fun readChapters(): List<Chapter> {
        val parts = ArrayList<UnreadPart>()
        val dirs = list(Layout.SCENARIOS).filter { !it.startsWith(".") && File(root, "${Layout.SCENARIOS}/$it").isDirectory }.sorted()
        val chapters = dirs.mapNotNull { d ->
            val rel = Layout.chapter(d)
            val bytes = if (isFile(rel)) runCatching { read(rel) }.getOrNull() else null
            val chapter = bytes?.let { b -> unknown.decode(Chapter.serializer(), b.decodeToString()) { Layout.chapter(it.id) } }
            if (chapter != null) return@mapNotNull chapter.also { keepIfTorn(rel, bytes) }
            // 장 정보가 없거나 깨졌다. 남은 원고가 없는 빈 폴더는 장이 아니다.
            val lines = runCatching { if (isFile(Layout.blocks(d))) lines(read(Layout.blocks(d))).size else 0 }.getOrDefault(0)
            if (!isFile(rel) && lines == 0) return@mapNotNull null
            if (isFile(rel)) keep(rel)
            parts += UnreadPart(
                UnreadKind.Chapter, bytes?.let { Salvage.string(it.decodeToString(), "title") }?.takeIf { it.isNotBlank() } ?: UNTITLED_CHAPTER,
                "장 전체 · 블록 ${lines}개", if (isFile(rel)) rel else Layout.blocks(d),
            )
            null
        }.sortedBy { it.index }
        chapterParts = parts
        chapterIds = chapters.map { it.id }
        raws.keys.retainAll(chapterIds.toSet())
        chapters.forEach { chapterTitles[it.id] = it.title }
        return chapters
    }

    /**
     * 이 id의 장 폴더에 파일이 있는지. 목록([readChapters])에 없는 장인데 있으면 장 정보만 깨졌거나 다른 곳에서 쓴 것이다 —
     * 같은 id로 장을 쓰면 그 원고를 덮는다.
     */
    fun hasChapterFiles(id: String): Boolean = Ids.isSafe(id) && "${Layout.SCENARIOS}/$id".let { dir -> list(dir).any { !it.startsWith(".") && isFile("$dir/$it") } }

    /** 파일에 지금 적힌 장 정보. 없거나 읽지 못하면 null. */
    fun writtenChapter(id: String): Chapter? =
        if (Ids.isSafe(id) && isFile(Layout.chapter(id))) runCatching { read(Layout.chapter(id)) }.getOrNull()?.let { decode(Chapter.serializer(), it.decodeToString()) } else null

    fun writeChapter(chapter: Chapter) {
        require(Ids.isSafe(chapter.id))
        requireKept(Layout.chapter(chapter.id))
        chapterTitles[chapter.id] = chapter.title
        // 읽지 못한 줄도 제 차례를 지키게(그 줄을 아는 앱이 다시 열었을 때).
        val lost = raws[chapter.id].orEmpty().filter { it.id != null && it.id !in chapter.order }
        val order = if (lost.isEmpty()) chapter.order else weave(chapter.order, lost) { it }.map { it.item ?: it.raw!!.id!! }
        atomicWrite(File(root, Layout.chapter(chapter.id)), unknown.encode(Chapter.serializer(), chapter.copy(order = order), Layout.chapter(chapter.id)))
    }

    fun deleteChapter(id: String) {
        require(Ids.isSafe(id))
        val blocks = Layout.blocks(id)
        requireKept(Layout.chapter(id))
        requireKept(blocks)
        // 휴지통에는 못 읽은 줄도 글로 담긴다 — 글자까지 깨진 줄은 원본이 따로 있어야 한다.
        val torn = raws[id].orEmpty().map { it.line }.filter(::hasBrokenLetters)
        if (torn.isNotEmpty() && isFile(blocks) && !keepLines(blocks, torn)) { unkept -= blocks; throw IOException("원본을 따로 보관하지 못함: $blocks") }
        val dir = File(root, "${Layout.SCENARIOS}/$id")
        if (dir.exists() && !dir.deleteRecursively()) throw IOException("삭제 안 됨: ${Layout.SCENARIOS}/$id")
        raws -= id
        if (written?.chapterId == id) written = null
    }

    /**
     * 블록을 [Chapter.order] 순서로. 순서에 없는 블록은 시각 순으로 뒤에 붙인다. 파일이 없거나 비었으면 빈 목록.
     * 읽지 못한 줄은 기억해 두었다가 [writeBlocks]가 다시 쓴다. 파일 자체를 읽지 못하면 [IOException].
     */
    fun readBlocks(chapter: Chapter): List<Block> {
        chapterTitles[chapter.id] = chapter.title
        val all = scan(chapter.id)
        val inOrder = chapter.order.toCollection(LinkedHashSet())
        val ordered = inOrder.mapNotNull { all[it] }
        val rest = all.values.filter { it.id !in inOrder }.sortedBy { it.ts }
        return ordered + rest
    }

    /** 블록 파일의 [need] 줄들을 따로 남긴다. 이미 둔 사본에 모두 들어 있으면 그대로. */
    private fun keepLines(rel: String, need: List<ByteArray>): Boolean =
        keep(rel) { copy -> lines(copy).let { old -> need.all { n -> old.any { it.contentEquals(n) } } } }

    /** 블록 파일을 읽어 블록을 돌려주고, 읽지 못한 줄을 [raws]에 맞춘다. */
    private fun scan(chapterId: String): Map<String, Block> {
        if (written?.chapterId == chapterId) written = null
        val rel = Layout.blocks(chapterId)
        val all = LinkedHashMap<String, Block>()
        val lost = ArrayList<Raw>()
        val broken = ArrayList<ByteArray>()
        val seen = HashMap<String, ByteArray>()
        if (isFile(rel)) {
            var last: String? = null
            for ((at, line) in lines(read(rel)).withIndex()) {
                val text = line.decodeToString()
                val b = unknown.decode(Block.serializer(), text) { blockKey(chapterId, it.id) }
                if (b == null) {
                    lost += Raw(line, last, at, Salvage.string(text, "id"), Salvage.string(text, "type"))
                } else {
                    if (hasBrokenLetters(line)) broken += line
                    // 같은 id의 줄이 앞에 있었다(손으로 만든 파일): 뒤의 것이 남고, 앞의 줄은 다시 쓰면 없어지므로 원본을 남긴다.
                    seen.put(b.id, line)?.let { if (!it.contentEquals(line)) broken += it }
                    all[b.id] = b
                    last = b.id
                }
            }
        }
        val need = lost.map { it.line } + broken
        if (need.isNotEmpty()) keepLines(rel, need)
        // 못 읽은 줄은 이 파일에 그대로 다시 쓰므로, 사본을 두지 못했어도 저장을 막지 않는다. 글자가 깨진 채 읽힌 줄 · 같은 id에 밀린 줄은 다시 쓰면 잃는다.
        if (broken.isEmpty()) unkept -= rel
        // 웹이 그 줄을 모르고 버렸으면 기억해 둔 것을 다음 저장에 되살린다. 같은 id가 있으면 고쳐 쓴 것이므로 버린다.
        val ids = all.keys + lost.mapNotNull { it.id }
        val dropped = raws[chapterId].orEmpty().filter { old -> (old.id == null || old.id !in ids) && lost.none { it.line.contentEquals(old.line) } }
        raws[chapterId] = lost + dropped
        return all
    }

    /** 마지막에 쓴 장의 줄들: 블록 id → 쓴 블록과 그 줄의 바이트. 글자 하나 고칠 때마다 장 전체를 다시 바꾸지 않게. */
    private class Written(val chapterId: String, val lines: Map<String, Pair<Block, ByteArray>>)

    private var written: Written? = null

    /** 앞에 쓴 것과 같은 물건인 블록은 그때의 바이트를 그대로 쓴다. 파일은 늘 통째로 새로 쓴다. */
    fun writeBlocks(chapterId: String, blocks: List<Block>) {
        require(Ids.isSafe(chapterId))
        // 이 폴더로 아직 읽지 않은 파일이면 읽지 못할 줄이 있는지 먼저 본다.
        if (chapterId !in raws) scan(chapterId)
        requireKept(Layout.blocks(chapterId))
        val slots = weave(blocks, raws.getValue(chapterId)) { it.id }
        val before = written?.takeIf { it.chapterId == chapterId }?.lines.orEmpty()
        val now = HashMap<String, Pair<Block, ByteArray>>(blocks.size * 2)
        val out = java.io.ByteArrayOutputStream()
        for (s in slots) {
            out.write(s.raw?.line ?: s.item!!.let { b ->
                (before[b.id]?.takeIf { it.first === b } ?: (b to unknown.encode(Block.serializer(), b, blockKey(chapterId, b.id)).encodeToByteArray())).also { now[b.id] = it }.second
            })
            out.write('\n'.code)
        }
        if (slots.isEmpty()) out.write('\n'.code)
        written = null
        atomicWrite(File(root, Layout.blocks(chapterId)), out.toByteArray())
        written = Written(chapterId, now)
        // 자리가 옮겨졌을 수 있으니 쓴 차례로 다시 기억한다.
        var last: String? = null
        raws[chapterId] = slots.mapIndexedNotNull { i, s ->
            if (s.raw == null) { last = s.item!!.id; null } else Raw(s.raw.line, last, i, s.raw.id, s.raw.type)
        }
    }

    /** 이 장에서 읽지 못한 줄(장을 휴지통으로 옮길 때 함께 담는다). 블록 파일을 읽은 뒤에 부른다. */
    fun lostLines(chapterId: String): List<LostLine> = raws[chapterId].orEmpty().map { LostLine(it.line.decodeToString(), it.after, it.at) }

    /** 휴지통에서 되살린 장의 읽지 못한 줄: 다음 [writeChapter] · [writeBlocks]가 제자리에 쓴다. 그 장의 파일을 이미 읽었으면 그쪽이 맞다. */
    fun restoreLostLines(chapterId: String, lines: List<LostLine>) {
        if (chapterId in raws || lines.isEmpty()) return
        raws[chapterId] = lines.map { Raw(it.text.encodeToByteArray(), it.after, it.at, Salvage.string(it.text, "id"), Salvage.string(it.text, "type")) }
    }

    private class Slot<T>(val item: T?, val raw: Raw?)

    /** [items] 사이에 읽지 못한 줄을 제자리에 끼운다: 앞 블록 바로 뒤, 앞 블록이 없어졌으면 원래 번째 자리. */
    private fun <T> weave(items: List<T>, lost: List<Raw>, id: (T) -> String): List<Slot<T>> {
        val ids = items.mapTo(HashSet()) { id(it) }
        val out = ArrayList<Slot<T>>(items.size + lost.size)
        lost.forEach { if (it.after == null) out += Slot(null, it) }
        val next = lost.filter { it.after != null && it.after in ids }.groupBy { it.after }
        for (x in items) {
            out += Slot(x, null)
            next[id(x)]?.forEach { out += Slot(null, it) }
        }
        lost.filter { it.after != null && it.after !in ids }.sortedBy { it.at }.forEach { out.add(it.at.coerceIn(0, out.size), Slot(null, it)) }
        return out
    }

    // ── 노드 맵 ─────────────────────────────────────────
    /** 읽지 못하면 빈 맵(원본은 `.unread/`에). 덮어쓴 뒤에도 원본이 남아 있는 동안은 [unread]에 보인다. */
    fun readMap(id: String = Layout.MAIN_MAP): NodeMap {
        val c = Layout.canvas(id)
        val s = Layout.sidecar(id)
        fun bytes(rel: String): ByteArray? = runCatching { read(rel) }.getOrNull()
        fun <T> part(from: ByteArray?, serializer: KSerializer<T>): T? = from?.let { decode(serializer, it.decodeToString()) }
        val now = listOf(c, s).associateWith(::bytes)
        val canvas = now[c]?.let { b -> unknown.decode(CanvasDoc.serializer(), b.decodeToString()) { c } }
        val side = now[s]?.let { b -> unknown.decode(MapSidecar.serializer(), b.decodeToString()) { s } }
        // 카드와 옆 파일은 짝이라 하나만 못 읽었거나 글자가 깨졌어도 둘 다 남긴다.
        val torn = canvas == null && isFile(c) || side == null && isFile(s) || now.values.any { it != null && hasBrokenLetters(it) }
        for (rel in listOf(c, s)) if (torn && isFile(rel)) keep(rel) else unkept -= rel
        val title = side?.title?.takeIf { it.isNotBlank() } ?: if (id == Layout.MAIN_MAP) "관계도" else "제목 없는 관계도"
        /** 지금 못 읽었거나, 못 읽은 채 새로 써서 원본이 따로 둔 것에만 남아 있으면 그 경로. */
        fun <T> lost(rel: String, read: T?, serializer: KSerializer<T>): String? {
            val kept = "${Layout.UNREAD}/$rel"
            return if (read == null && isFile(rel)) rel else if (isFile(kept) && part(bytes(kept), serializer) == null) kept else null
        }
        val lostCanvas = lost(c, canvas, CanvasDoc.serializer())
        val lostSide = lost(s, side, MapSidecar.serializer())
        val parts = listOfNotNull(
            lostCanvas?.let { UnreadPart(UnreadKind.Map, title, "카드와 선", it) },
            lostSide?.let { UnreadPart(UnreadKind.Map, title, "카드에 연결된 페이지", it) },
        )
        if (parts.isEmpty()) mapParts -= id else mapParts[id] = parts
        return NodeMap(id, canvas ?: CanvasDoc(), side ?: MapSidecar())
    }

    /** 맵 파일 id 전부(`maps/<id>.canvas`). */
    fun listMapIds(): List<String> =
        list(Layout.MAPS).filter { it.endsWith(".canvas") && isFile("${Layout.MAPS}/$it") }
            .map { it.removeSuffix(".canvas") }.filter { Ids.isSafe(it) }

    fun deleteMap(id: String) {
        require(Ids.isSafe(id))
        requireKept(Layout.canvas(id))
        requireKept(Layout.sidecar(id))
        remove(Layout.canvas(id))
        remove(Layout.sidecar(id))
        mapParts -= id
    }

    fun writeMap(map: NodeMap) {
        require(Ids.isSafe(map.id))
        requireKept(Layout.canvas(map.id))
        requireKept(Layout.sidecar(map.id))
        atomicWrite(File(root, Layout.canvas(map.id)), unknown.encode(CanvasDoc.serializer(), map.canvas, Layout.canvas(map.id)))
        atomicWrite(File(root, Layout.sidecar(map.id)), unknown.encode(MapSidecar.serializer(), map.sidecar, Layout.sidecar(map.id)))
    }

    // ── 휴지통 ───────────────────────────────────────────
    /** 이 때([at]) 뒤에도 누가 프로젝트를 고쳤는지. 정보 파일이 깨졌으면 그 파일의 시각으로 본다. */
    fun editedAfter(at: Long): Boolean = (runCatching { readProject().updatedAt }.getOrNull() ?: projectFile.lastModified()) > at

    /** 휴지통 항목 id 전부(읽지 못하는 것도). */
    fun listTrashIds(): List<String> =
        list(Layout.TRASH).filter { it.endsWith(".json") && !it.startsWith(".") && isFile("${Layout.TRASH}/$it") }.map { it.removeSuffix(".json") }

    /** 휴지통 항목 하나. 없거나, 읽지 못하거나, 이 앱이 되살릴 수 없는 것이면 null(파일은 그대로 둔다). */
    fun readTrash(id: String): TrashItem? =
        runCatching { read(Layout.trash(id)) }.getOrNull()?.let { decode(TrashItem.serializer(), it.decodeToString()) }
            ?.takeIf { it.id == id && Ids.isSafe(id) && it.restorable }

    fun writeTrash(item: TrashItem) {
        require(Ids.isSafe(item.id))
        atomicWrite(File(root, Layout.trash(item.id)), CvltJson.encodeToString(TrashItem.serializer(), item))
    }

    fun deleteTrash(id: String) {
        require(Ids.isSafe(id))
        remove(Layout.trash(id))
    }

    /** 프로젝트가 통째로 휴지통에 있으면 지운 때. 표시가 있는데 읽지 못하면 그 파일의 시각. */
    fun trashedAt(): Long? {
        if (!isFile(Layout.TRASHED)) return null
        return runCatching { read(Layout.TRASHED) }.getOrNull()?.let { decode(Trashed.serializer(), it.decodeToString()) }?.at
            ?: File(root, Layout.TRASHED).lastModified()
    }

    /** 통째로 휴지통에 넣거나(지운 때) 꺼낸다(null). 다른 파일은 건드리지 않는다. */
    fun setTrashedAt(at: Long?) {
        if (at == null) remove(Layout.TRASHED)
        else atomicWrite(File(root, Layout.TRASHED), CvltJson.encodeToString(Trashed.serializer(), Trashed(at)))
    }

    @Serializable
    private class Trashed(val at: Long)

    // ── 파일 ────────────────────────────────────────────
    private fun isFile(rel: String) = File(root, rel).isFile

    private fun read(rel: String): ByteArray = File(root, rel).readBytes()

    /** 폴더 바로 아래 이름들. 폴더가 없으면 빈 목록, 있는데 읽지 못하면 [IOException](비었다고 여겨 덮지 않게). */
    private fun list(rel: String): List<String> {
        val dir = File(root, rel)
        if (!dir.isDirectory) return emptyList()
        return dir.list()?.sorted() ?: throw IOException("폴더를 읽을 수 없음: $rel")
    }

    /** 폴더 아래 모든 파일(점으로 시작하는 것은 빼고). */
    private fun walk(rel: String): List<String> = list(rel).filter { !it.startsWith(".") }.flatMap { name ->
        val p = "$rel/$name"
        if (isFile(p)) listOf(p) else walk(p)
    }

    private fun remove(rel: String) {
        val f = File(root, rel)
        if (f.exists() && !f.delete()) throw IOException("삭제 안 됨: $rel")
    }

    companion object {
        private const val UNTITLED_CHAPTER = "제목을 알 수 없는 장"
        /** [unknown]에서 블록의 열쇠. 다른 장으로 옮겨도 따라가게 장은 적지 않는다. 앱이 짓지 않은 id는 장마다 되풀이될 수 있어 장까지 본다. */
        private fun blockKey(chapterId: String, id: String) = if (Ids.isMade(id)) "block/$id" else "block/$chapterId/$id"

        /** 웹의 글을 덮은 것([keepReplaced])의 목록 파일과 보일 말, 보이는 날수. */
        private const val REPLACED_LIST = "${Layout.UNREAD}/.replaced.json"
        private const val REPLACED = "웹에서 고친 글 · 휴대폰 글로 바뀜"
        const val REPLACED_DAYS = 30

        private fun <T> decode(serializer: KSerializer<T>, text: String): T? = runCatching { CvltJson.decodeFromString(serializer, text) }.getOrNull()

        /** 글자가 깨진 채 읽혔는지(UTF-8이 아닌 바이트가 대체 글자로 바뀜). */
        private fun hasBrokenLetters(bytes: ByteArray): Boolean = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.isFailure

        /** 줄마다 원문 바이트 그대로. 빈 줄과, 전원이 꺼지며 0으로 채워진 줄은 뺀다. */
        private fun lines(bytes: ByteArray): List<ByteArray> {
            val out = ArrayList<ByteArray>()
            var from = 0
            while (from < bytes.size) {
                var to = from
                var blank = true
                while (to < bytes.size && bytes[to] != '\n'.code.toByte()) {
                    val b = bytes[to].toInt()
                    if (b != 0 && b != ' '.code && b != '\t'.code && b != '\r'.code) blank = false
                    to++
                }
                if (!blank) out += bytes.copyOfRange(from, to)
                from = to + 1
            }
            return out
        }

        fun atomicWrite(target: File, text: String) = atomicWrite(target, text.encodeToByteArray())

        /**
         * 임시 파일에 쓰고 디스크에 내린 뒤 바꿔 넣는다. 중간에 꺼져도 원본이나 새것 가운데 하나는 온전히 남는다.
         * 실패하면 임시 파일을 지우고 던진다 — 원본은 건드리지 않는다.
         * 임시 이름은 웹 연결이 쓰는 것(`.이름.tmp`)과 다르다: 저쪽은 다른 줄에서 써서, 이름이 같으면 두 글이 한 파일에 섞일 수 있다.
         */
        fun atomicWrite(target: File, bytes: ByteArray) {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, ".${target.name}.new.tmp")
            try {
                FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (t: Throwable) {
                tmp.delete()
                throw t
            }
        }
    }
}

object Layout {
    const val MIMETYPE = "mimetype"
    const val MANIFEST = "manifest.json"
    const val PROJECT = "project.json"
    const val PAGES = "pages"
    const val SCENARIOS = "scenarios"
    const val MAPS = "maps"
    const val MEDIA = "media"
    const val SCENARIO_JSON = "scenario.json"
    const val MAIN_MAP = "main"

    /** 읽지 못한 원본을 두는 곳. 기기에만 있고 내보내기 · 웹 연결에는 들어가지 않는다. */
    const val UNREAD = ".unread"

    /** 휴지통. 웹 연결로는 오가지만(웹을 거쳐도 남게) `.cvlt`에는 들어가지 않는다. */
    const val TRASH = "trash"
    /** 프로젝트가 통째로 휴지통에 있다는 표시: `{"at": 지운 때}`. */
    const val TRASHED = "trashed.json"

    fun trash(id: String) = "$TRASH/$id.json"
    fun page(kind: String, id: String) = "$PAGES/$kind/$id.json"
    fun chapter(id: String) = "$SCENARIOS/$id/$SCENARIO_JSON"
    fun blocks(id: String) = "$SCENARIOS/$id/blocks.jsonl"
    fun canvas(id: String) = "$MAPS/$id.canvas"
    fun sidecar(id: String) = "$MAPS/$id.cvlt.json"
}

/** 파일 형식 JSON 설정: 모르는 필드는 무시(앞 버전 호환), 기본값도 쓴다. */
val CvltJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
    explicitNulls = false
}
