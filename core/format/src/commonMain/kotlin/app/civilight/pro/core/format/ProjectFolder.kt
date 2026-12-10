package app.civilight.pro.core.format

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.CanvasDoc
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.MapSidecar
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import kotlinx.serialization.json.Json

/**
 * `.cvlt`과 같은 계층을 푼 작업 폴더. 항목 하나 = 파일 하나, 저장은 임시 파일 → 교체([Vfs.writeAtomic]).
 * 안드로이드는 디스크 폴더(`ProjectFolder(File)`, jvm), 웹은 메모리([MemoryVfs]).
 */
class ProjectFolder(val fs: Vfs) {

    fun exists() = fs.isFile(Layout.PROJECT)

    // ── 프로젝트 ─────────────────────────────────────────
    /** 읽을 때 기본 분류 「사건」이 없으면 더한다([ProjectMigration]). 저장은 다음에 고칠 때. */
    fun readProject(): ProjectMeta = ProjectMigration.migrate(CvltJson.decodeFromString(ProjectMeta.serializer(), fs.readText(Layout.PROJECT)))

    fun writeProject(meta: ProjectMeta) {
        fs.writeAtomic(Layout.PROJECT, CvltJson.encodeToString(ProjectMeta.serializer(), meta))
    }

    // ── 위키 문서 ────────────────────────────────────────
    fun readPages(): List<WikiPage> {
        if (!fs.isDir(Layout.PAGES)) return emptyList()
        val pages = fs.walkFiles(Layout.PAGES).filter { it.endsWith(".json") }.mapNotNull { f ->
            runCatching { CvltJson.decodeFromString(WikiPage.serializer(), fs.readText(f)) }.getOrNull()
        }
        // 형식 1 문서(섹션 · 제목 링크)는 읽을 때 블록 · id 링크로 옮긴다. 저장은 다음에 고칠 때.
        return PageMigration.migrate(pages)
    }

    fun writePage(input: WikiPage) {
        // 형식 2: 본문은 blocks만. 아직 옮기지 않은 문서가 들어와도 섹션을 블록으로 바꿔 쓴다.
        val page = PageMigration.toBlocks(input).copy(sections = emptyList())
        require(Ids.isSafe(page.id) && Ids.isSafe(page.kind)) { "잘못된 id" }
        // 분류가 바뀌었으면 이전 파일을 지운다.
        fs.list(Layout.PAGES).forEach { dir ->
            val old = "${Layout.PAGES}/$dir/${page.id}.json"
            if (dir != page.kind && fs.isFile(old)) fs.delete(old)
        }
        fs.writeAtomic(Layout.page(page.kind, page.id), CvltJson.encodeToString(WikiPage.serializer(), page))
    }

    fun deletePage(page: WikiPage) {
        fs.delete(Layout.page(page.kind, page.id))
    }

    // ── 원고 ────────────────────────────────────────────
    fun readChapters(): List<Chapter> {
        if (!fs.isDir(Layout.SCENARIOS)) return emptyList()
        return fs.list(Layout.SCENARIOS).filter { fs.isDir("${Layout.SCENARIOS}/$it") }.mapNotNull { d ->
            val f = "${Layout.SCENARIOS}/$d/${Layout.SCENARIO_JSON}"
            if (!fs.isFile(f)) null else runCatching { CvltJson.decodeFromString(Chapter.serializer(), fs.readText(f)) }.getOrNull()
        }.sortedBy { it.index }
    }

    fun writeChapter(chapter: Chapter) {
        require(Ids.isSafe(chapter.id))
        fs.writeAtomic(Layout.chapter(chapter.id), CvltJson.encodeToString(Chapter.serializer(), chapter))
    }

    fun deleteChapter(id: String) {
        require(Ids.isSafe(id))
        fs.deleteRecursively("${Layout.SCENARIOS}/$id")
    }

    /** 블록을 [Chapter.order] 순서로. 순서에 없는 블록은 시각 순으로 뒤에 붙인다. */
    fun readBlocks(chapter: Chapter): List<Block> {
        val f = Layout.blocks(chapter.id)
        if (!fs.isFile(f)) return emptyList()
        val all = fs.readText(f).lines().filter { it.isNotBlank() }.mapNotNull {
            runCatching { CvltJson.decodeFromString(Block.serializer(), it) }.getOrNull()
        }.associateBy { it.id }
        val ordered = chapter.order.mapNotNull { all[it] }
        val rest = all.values.filter { it.id !in chapter.order }.sortedBy { it.ts }
        return ordered + rest
    }

    fun writeBlocks(chapterId: String, blocks: List<Block>) {
        require(Ids.isSafe(chapterId))
        val text = blocks.joinToString("\n") { CvltJson.encodeToString(Block.serializer(), it) } + "\n"
        fs.writeAtomic(Layout.blocks(chapterId), text)
    }

    // ── 노드 맵 ─────────────────────────────────────────
    fun readMap(id: String = Layout.MAIN_MAP): NodeMap {
        val c = Layout.canvas(id)
        val s = Layout.sidecar(id)
        val canvas = if (fs.isFile(c)) runCatching { CvltJson.decodeFromString(CanvasDoc.serializer(), fs.readText(c)) }.getOrNull() else null
        val side = if (fs.isFile(s)) runCatching { CvltJson.decodeFromString(MapSidecar.serializer(), fs.readText(s)) }.getOrNull() else null
        return NodeMap(id, canvas ?: CanvasDoc(), side ?: MapSidecar())
    }

    /** 맵 파일 id 전부(`maps/<id>.canvas`). */
    fun listMapIds(): List<String> =
        fs.list(Layout.MAPS).filter { it.endsWith(".canvas") && fs.isFile("${Layout.MAPS}/$it") }
            .map { it.removeSuffix(".canvas") }.filter { Ids.isSafe(it) }

    fun deleteMap(id: String) {
        require(Ids.isSafe(id))
        fs.delete(Layout.canvas(id))
        fs.delete(Layout.sidecar(id))
    }

    fun writeMap(map: NodeMap) {
        require(Ids.isSafe(map.id))
        fs.writeAtomic(Layout.canvas(map.id), CvltJson.encodeToString(CanvasDoc.serializer(), map.canvas))
        fs.writeAtomic(Layout.sidecar(map.id), CvltJson.encodeToString(MapSidecar.serializer(), map.sidecar))
    }

    companion object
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
