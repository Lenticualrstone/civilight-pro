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
import java.io.File
import java.io.IOException

/** `.cvlt`과 같은 계층을 푼 작업 폴더. 항목 하나 = 파일 하나, 저장은 임시 파일 → 교체. */
class ProjectFolder(val root: File) {

    fun exists() = projectFile.exists()

    // ── 프로젝트 ─────────────────────────────────────────
    private val projectFile get() = File(root, Layout.PROJECT)

    /** 읽을 때 기본 분류 「사건」이 없으면 더한다([ProjectMigration]). 저장은 다음에 고칠 때. */
    fun readProject(): ProjectMeta = ProjectMigration.migrate(CvltJson.decodeFromString(ProjectMeta.serializer(), projectFile.readText()))

    fun writeProject(meta: ProjectMeta) {
        root.mkdirs()
        atomicWrite(projectFile, CvltJson.encodeToString(ProjectMeta.serializer(), meta))
    }

    // ── 위키 문서 ────────────────────────────────────────
    fun readPages(): List<WikiPage> {
        val dir = File(root, Layout.PAGES)
        if (!dir.isDirectory) return emptyList()
        val pages = dir.walkTopDown().filter { it.isFile && it.extension == "json" }.mapNotNull { f ->
            runCatching { CvltJson.decodeFromString(WikiPage.serializer(), f.readText()) }.getOrNull()
        }.toList()
        // 형식 1 문서(섹션 · 제목 링크)는 읽을 때 블록 · id 링크로 옮긴다. 저장은 다음에 고칠 때.
        return PageMigration.migrate(pages)
    }

    fun writePage(input: WikiPage) {
        // 형식 2: 본문은 blocks만. 아직 옮기지 않은 문서가 들어와도 섹션을 블록으로 바꿔 쓴다.
        val page = PageMigration.toBlocks(input).copy(sections = emptyList())
        require(Ids.isSafe(page.id) && Ids.isSafe(page.kind)) { "잘못된 id" }
        // 분류가 바뀌었으면 이전 파일을 지운다.
        File(root, Layout.PAGES).listFiles()?.forEach { dir ->
            val old = File(dir, "${page.id}.json")
            if (dir.name != page.kind && old.exists()) old.delete()
        }
        atomicWrite(File(root, Layout.page(page.kind, page.id)), CvltJson.encodeToString(WikiPage.serializer(), page))
    }

    fun deletePage(page: WikiPage) {
        File(root, Layout.page(page.kind, page.id)).delete()
    }

    // ── 원고 ────────────────────────────────────────────
    fun readChapters(): List<Chapter> {
        val dir = File(root, Layout.SCENARIOS)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()?.filter { it.isDirectory }?.mapNotNull { d ->
            val f = File(d, Layout.SCENARIO_JSON)
            if (!f.exists()) null else runCatching { CvltJson.decodeFromString(Chapter.serializer(), f.readText()) }.getOrNull()
        }.orEmpty().sortedBy { it.index }
    }

    fun writeChapter(chapter: Chapter) {
        require(Ids.isSafe(chapter.id))
        atomicWrite(File(root, Layout.chapter(chapter.id)), CvltJson.encodeToString(Chapter.serializer(), chapter))
    }

    fun deleteChapter(id: String) {
        require(Ids.isSafe(id))
        File(root, "${Layout.SCENARIOS}/$id").deleteRecursively()
    }

    /** 블록을 [Chapter.order] 순서로. 순서에 없는 블록은 시각 순으로 뒤에 붙인다. */
    fun readBlocks(chapter: Chapter): List<Block> {
        val f = File(root, Layout.blocks(chapter.id))
        if (!f.exists()) return emptyList()
        val all = f.readLines().filter { it.isNotBlank() }.mapNotNull {
            runCatching { CvltJson.decodeFromString(Block.serializer(), it) }.getOrNull()
        }.associateBy { it.id }
        val ordered = chapter.order.mapNotNull { all[it] }
        val rest = all.values.filter { it.id !in chapter.order }.sortedBy { it.ts }
        return ordered + rest
    }

    fun writeBlocks(chapterId: String, blocks: List<Block>) {
        require(Ids.isSafe(chapterId))
        val text = blocks.joinToString("\n") { CvltJson.encodeToString(Block.serializer(), it) } + "\n"
        atomicWrite(File(root, Layout.blocks(chapterId)), text)
    }

    // ── 노드 맵 ─────────────────────────────────────────
    fun readMap(id: String = Layout.MAIN_MAP): NodeMap {
        val c = File(root, Layout.canvas(id))
        val s = File(root, Layout.sidecar(id))
        val canvas = if (c.exists()) runCatching { CvltJson.decodeFromString(CanvasDoc.serializer(), c.readText()) }.getOrNull() else null
        val side = if (s.exists()) runCatching { CvltJson.decodeFromString(MapSidecar.serializer(), s.readText()) }.getOrNull() else null
        return NodeMap(id, canvas ?: CanvasDoc(), side ?: MapSidecar())
    }

    /** 맵 파일 id 전부(`maps/<id>.canvas`). */
    fun listMapIds(): List<String> =
        File(root, Layout.MAPS).listFiles()?.filter { it.isFile && it.name.endsWith(".canvas") }
            ?.map { it.name.removeSuffix(".canvas") }?.filter { Ids.isSafe(it) }.orEmpty()

    fun deleteMap(id: String) {
        require(Ids.isSafe(id))
        File(root, Layout.canvas(id)).delete()
        File(root, Layout.sidecar(id)).delete()
    }

    fun writeMap(map: NodeMap) {
        require(Ids.isSafe(map.id))
        atomicWrite(File(root, Layout.canvas(map.id)), CvltJson.encodeToString(CanvasDoc.serializer(), map.canvas))
        atomicWrite(File(root, Layout.sidecar(map.id)), CvltJson.encodeToString(MapSidecar.serializer(), map.sidecar))
    }

    companion object {
        /** 임시 파일에 쓴 뒤 바꿔 넣는다. 중간에 꺼져도 원본은 남는다. */
        fun atomicWrite(target: File, text: String) {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, ".${target.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                // 일부 파일 시스템은 덮어쓰기 rename을 거부한다.
                target.delete()
                if (!tmp.renameTo(target)) throw IOException("저장 실패: ${target.name}")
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
