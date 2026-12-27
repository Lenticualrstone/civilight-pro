package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.ProjectMeta
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/** 정보 파일이 깨진 프로젝트에서 읽히는 장 · 문서 · 맵 · 그림만 모아 새 프로젝트로 만든다. 원래 폴더는 읽기만 한다. */
object ProjectRescue {

    /** [from]에서 읽히는 것을 빈 폴더 [to]에 [id] 프로젝트로 쓴다. */
    fun copy(from: File, to: File, id: String, now: Long): ProjectMeta {
        val src = ProjectFolder(from, keepOriginals = false)
        val dst = ProjectFolder(to)

        val chapters = src.readChapters().toMutableList()
        // 장 정보만 깨진 장: 원고가 남아 있으면 새 장 정보를 붙여 살린다(뒤에, 폴더 이름 순).
        val known = chapters.mapTo(HashSet()) { it.id }
        val dirs = File(from, Layout.SCENARIOS).listFiles().orEmpty().filter { it.isDirectory && Ids.isSafe(it.name) && it.name !in known }.sortedBy { it.name }
        for (d in dirs) {
            val text = runCatching { File(d, Layout.SCENARIO_JSON).readText() }.getOrDefault("")
            val index = (chapters.maxOfOrNull { it.index } ?: -1) + 1
            chapters += Chapter(d.name, Salvage.string(text, "title")?.takeIf { it.isNotBlank() } ?: "제목을 알 수 없는 장", updatedAt = now, index = index)
        }
        val kept = chapters.mapNotNull { c ->
            if (!Ids.isSafe(c.id)) return@mapNotNull null
            val blocks = runCatching { src.readBlocks(c) }.getOrDefault(emptyList())
            if (blocks.isEmpty() && c.id !in known) return@mapNotNull null
            val chapter = c.copy(order = blocks.map { it.id })
            dst.writeChapter(chapter)
            dst.writeBlocks(chapter.id, blocks)
            chapter
        }

        val pages = src.readPages().filter { Ids.isSafe(it.id) && Ids.isSafe(it.kind) }
        pages.forEach(dst::writePage)

        for (mapId in src.listMapIds()) {
            val map = src.readMap(mapId)
            if (src.unread.none { it.path == Layout.canvas(mapId) }) dst.writeMap(map)
        }

        File(from, Layout.MEDIA).listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.forEach { f ->
            runCatching { f.copyTo(File(to, "${Layout.MEDIA}/${f.name}"), overwrite = true) }
        }

        val meta = meta(src, id, now).let { m ->
            // 사용자가 만든 분류 이름을 잃었어도 그 문서들이 보이게 분류를 만들어 준다.
            val missing = pages.map { it.kind }.distinct().filter { k -> m.categories.none { it.id == k } }
            m.copy(
                categories = m.categories + missing.mapIndexed { i, k -> Category(k, if (missing.size == 1) "이름을 알 수 없는 분류" else "이름을 알 수 없는 분류 ${i + 1}") },
                lastChapterId = m.lastChapterId?.takeIf { l -> kept.any { it.id == l } } ?: kept.firstOrNull { !it.archived }?.id,
            )
        }
        dst.writeProject(meta)
        return meta
    }

    /** 깨진 `project.json`에서 읽히는 칸만. 제목조차 없으면 「제목 없는 프로젝트」. */
    private fun meta(src: ProjectFolder, id: String, now: Long): ProjectMeta {
        val text = runCatching { File(src.root, Layout.PROJECT).readText() }.getOrDefault("")
        val base = mapOf("id" to JsonPrimitive(id), "title" to JsonPrimitive(""), "createdAt" to JsonPrimitive(now), "updatedAt" to JsonPrimitive(now))
        val read = Salvage.byField(ProjectMeta.serializer(), Salvage.obj(text) ?: JsonObject(emptyMap()), base)!!.value
        val title = read.title.ifBlank { src.looseTitle().orEmpty() }.ifBlank { "제목 없는 프로젝트" }
        return ProjectMigration.migrate(read).copy(id = id, title = "$title (사본)", archived = false, openedAt = now)
    }
}
