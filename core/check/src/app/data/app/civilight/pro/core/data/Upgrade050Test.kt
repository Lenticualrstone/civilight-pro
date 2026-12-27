package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.HomeOrder
import app.civilight.pro.core.model.LightColor
import app.civilight.pro.core.model.NodeInfo
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.model.Terminology
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.civilight.pro.core.check.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.File
import app.civilight.pro.core.check.assertContentEquals
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/**
 * 0.5.0.0을 쓰던 휴대폰을 1.0으로 올렸을 때 하나도 잃지 않는지: 열기 → 고치기 → 다시 열기.
 *
 * 자료(`resources/device050`)는 손으로 적은 것이 아니라 0.5.0.0(태그 v0.5.0.0-Claude)의 모델과 저장 코드
 * (`ProjectFolder` · `CvltJson` · `CvltArchive`)를 돌려 쓴 앱 안 폴더 그대로다. 그 앱에는 쓰던 글을 디스크에 남기는 일이 없었으므로 `session.json`도 없다.
 */
class Upgrade050Test {
    private val device = Device()
    private val sample = File(resource("/device050/settings.json")).parentFile!!
    private val lamp = "prj_mfk2x0a1lamp01"
    private val hidden = "prj_mfk2x0a2hide02"
    private val archived = "prj_mfk2x0a3arch03"
    private val star = "prj_mfk2x0a4star04"

    /** [strange] = 모든 파일의 모든 칸 묶음에 이 앱이 모르는 칸을 하나씩 더한다. */
    private fun install(strange: Boolean = false) {
        for (f in sample.walkTopDown().filter { it.isFile && it.extension != "cvlt" }) {
            val to = device.file(f.relativeTo(sample).path).apply { parentFile!!.mkdirs() }
            when {
                !strange || f.extension == "webp" || "themes" in f.path -> f.copyTo(to)
                f.extension == "jsonl" -> to.writeText(f.readLines().joinToString("\n", postfix = "\n") { if (it.isBlank()) it else salted(CvltJson.parseToJsonElement(it)).toString() })
                else -> to.writeText(salted(CvltJson.parseToJsonElement(f.readText())).toString())
            }
        }
    }

    private fun salted(e: JsonElement, name: String = ""): JsonElement = when {
        // 사이드카의 `nodes`는 칸 묶음이 아니라 노드 id로 찾는 표다.
        e is JsonObject && name == "nodes" -> JsonObject(e.mapValues { salted(it.value) })
        e is JsonObject -> JsonObject(e.mapValues { salted(it.value, it.key) } + ("x_next" to CvltJson.parseToJsonElement("""{"값":[1,"둘"]}""")))
        e is JsonArray -> JsonArray(e.map { salted(it) })
        else -> e
    }

    /** 옛 파일에는 있었는데 새 파일에서 없어졌거나 달라진 칸의 자리. 목록은 id로 짝을 찾는다. */
    private fun lost(old: JsonElement, now: JsonElement?, at: String = ""): List<String> = when {
        now == null -> if (old is JsonNull) emptyList() else listOf("$at 없음")
        old is JsonObject && now is JsonObject -> old.flatMap { (k, v) -> lost(v, now[k], "$at/$k") }
        old is JsonArray && now is JsonArray -> old.flatMapIndexed { i, v ->
            val id = (v as? JsonObject)?.get("id")
            lost(v, if (id == null) now.getOrNull(i) else now.firstOrNull { (it as? JsonObject)?.get("id") == id }, at)
        }
        else -> if (old == now) emptyList() else listOf(at)
    }

    /** 파일마다 [before]에서 잃거나 달라진 칸. 그림은 바이트로. */
    private fun lost(before: Map<String, String>, rel: String): Map<String, List<String>> = before.mapValues { (path, text) ->
        val f = device.file("$rel/$path")
        when {
            !f.isFile -> listOf("파일 없음")
            path.endsWith(".webp") -> if (f.readBytes().contentEquals(File(sample, "$rel/$path").readBytes())) emptyList() else listOf("그림")
            path.endsWith(".jsonl") -> text.lines().filter { it.isNotBlank() }.map(CvltJson::parseToJsonElement).let { lost(JsonArray(it), JsonArray(f.readLines().filter { l -> l.isNotBlank() }.map(CvltJson::parseToJsonElement))) }
            else -> lost(CvltJson.parseToJsonElement(text), CvltJson.parseToJsonElement(f.readText()))
        }
    }.filterValues { it.isNotEmpty() }

    private fun ProjectRepository.store(id: String) = open(id).also { runBlocking { it.awaitLoaded() } }
    private fun ProjectRepository.everything(): Map<String, Any?> = (listOf(lamp, hidden, archived, star, ProjectRepository.NOTES_ID)).associateWith { id ->
        store(id).run {
            chapters.value.forEach { blocks(it.id) }
            device.idle()
            listOf(meta.value, pages.value.sortedBy { it.id }, chapters.value, chapters.value.map { blocks(it.id).value }, map.value, maps.value)
        }
    }
    private fun settings() = SettingsRepository(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default)).also { device.idle() }

    // ── 열기만 ────────────────────────────────────────────
    @Test
    fun openingChangesNoFile() {
        install()
        val before = listOf("projects", "notes", "themes").associateWith(device::tree)
        val r = device.start()
        assertEquals(setOf(lamp, hidden, archived, star), r.projects.value.map { it.id }.toSet())
        assertEquals(emptyList(), r.damaged.value)
        assertEquals(emptyList(), r.trash.value)
        r.everything()
        runBlocking { r.searchAll("등") }
        device.idle()
        assertEquals(before, listOf("projects", "notes", "themes").associateWith(device::tree))
        for (id in listOf(lamp, hidden, archived, star, ProjectRepository.NOTES_ID)) r.store(id).run {
            assertFalse(readOnly, id); assertFalse(broken, id); assertEquals(emptyList(), unread.value, id)
        }
    }

    @Test
    fun everythingIsThere() {
        install()
        val r = device.start(); val s = r.store(lamp)
        val meta = s.meta.value!!
        assertEquals("유리등 항로" to "등대섬에서 시작하는 이야기", meta.title to meta.logline)
        assertTrue(meta.favorite && meta.showAccent)
        assertEquals("배", meta.categories.last().name)
        for (path in listOfNotNull(meta.cover?.image, meta.cover?.shelf, s.page("pg_mfk2x0a1hani01")!!.portrait?.image)) assertNotNull(s.imageFile(path))
        // 문서: 분류 · 각주 · 관계 · 대표색 · 그림 · 관계도 창.
        assertEquals(10, s.pages.value.size)
        val hani = s.page("pg_mfk2x0a1hani01")!!
        assertEquals(0xFF1F2A44, hani.shownAccent)
        assertEquals(listOf("1", "2"), hani.footnotes.map { it.id })
        assertEquals(listOf("소속", "망명"), hani.relations.map { it.label })
        assertEquals(listOf(PageBlock.Section, PageBlock.Paragraph, PageBlock.Section, PageBlock.Swatch, PageBlock.Swatch, PageBlock.Quote, PageBlock.Callout, PageBlock.Subsection, PageBlock.Paragraph, PageBlock.Image, PageBlock.Node), hani.blocks.map { it.type })
        assertTrue(hani.locked && hani.favorite)
        assertTrue(s.page("pg_mfk2x0a1gone10")!!.archived)
        // 타임라인: 같은 해 안의 차례.
        val events = s.pages.value.filter { it.kind == "event" }.sortedWith(compareBy({ it.time?.year }, { it.order }))
        assertEquals(listOf("소금 전쟁", "꺼진 등", "부두 봉쇄"), events.map { it.title })
        assertEquals(listOf(true, false, false) to "제국력 312년 봄", events.map { it.time!!.approx } to events.last().time!!.text)
        // 원고: 장 차례 · 보관한 장 · 화자 · 블록 차례.
        assertEquals(listOf("1장 · 첫 번째 등", "부두", "버린 서장"), s.chapters.value.map { it.title })
        assertEquals(listOf(false, false, true), s.chapters.value.map { it.archived })
        assertEquals(listOf("pg_mfk2x0a1hani01", "pg_mfk2x0a1gone10"), s.chapters.value.first().speakers)
        s.chapters.value.forEach { s.blocks(it.id) }; device.idle()
        assertEquals(listOf("#1 등대 · 밤", "불을 켜 줘.\n…어서.", "\"누구지?\"", "파도 소리. [[page:pg_mfk2x0a1isle03]]의 등이 꺼진다.", ""), s.blocks("ch_mfk2x0a1one001").value.map { it.text })
        assertEquals(listOf("#2 부두 · 새벽", "안개."), s.blocks("ch_mfk2x0a1two002").value.map { it.text })
        // 관계도.
        assertEquals(6 to 2, s.map.value!!.canvas.nodes.size to s.map.value!!.canvas.edges.size)
        assertEquals("ch_mfk2x0a1one001", s.map.value!!.sidecar.nodes["n_mfk2x0a1node03"]!!.chapterId)
        // 메모: 안 보낸 것 · 보낸 것 · 이름 붙인 관계도.
        val notes = r.store(ProjectRepository.NOTES_ID)
        assertEquals(setOf("부두에서 들은 말", "유리등"), notes.pages.value.map { it.title }.toSet())
        assertEquals(lamp to "pg_mfk2x0a1term05", notes.page("nt_mfk2x0a5sent02")!!.sentTo!!.let { it.projectId to it.pageId })
        assertNotNull(notes.imageFile(notes.page("nt_mfk2x0a5keep01")!!.blocks.first { it.type == PageBlock.Image }.image!!))
        assertEquals("꺼진 등 사건" to true, notes.maps.value["map_mfk2x0a5case1"]!!.sidecar.let { it.title to it.pinned })
    }

    // ── 고치고 다시 열기 ──────────────────────────────────
    /** 모든 종류의 파일을 하나씩 고친 뒤, 고친 칸 말고는 옛 파일의 모든 칸이 그대로인지. 모르는 칸이 섞였을 때도 똑같이. */
    @Test
    fun editingLosesNothing() {
        for (strange in listOf(false, true)) {
            device.files.listFiles()!!.forEach(File::deleteRecursively)
            install(strange)
            val before = listOf("projects/$lamp", "notes").associateWith(device::tree)
            val r = device.start()
            val s = r.store(lamp); val notes = r.store(ProjectRepository.NOTES_ID)
            assertTrue(runBlocking { r.rename(lamp, "유리등 항로 2") })
            s.addCategory("새 분류", "star")
            for (p in s.pages.value) assertTrue(s.updatePage(p.copy(subtitle = p.subtitle + " 고침")), p.title)
            for (c in s.chapters.value) {
                assertTrue(s.renameChapter(c.id, c.title + " 고침"))
                s.addBlock(c.id, BlockType.Direction, "새 줄")
            }
            val m = s.map.value!!
            assertTrue(s.updateMap(m.copy(
                canvas = m.canvas.copy(nodes = m.canvas.nodes.mapIndexed { i, n -> if (i == 0) n.copy(x = n.x + 10) else n } + CanvasNode("n_new", "text", 0, 0, 90, 40, text = "새 카드")),
                sidecar = m.sidecar.copy(nodes = m.sidecar.nodes + ("n_new" to NodeInfo())),
            )))
            for (p in notes.pages.value) assertTrue(notes.updatePage(p.copy(blocks = p.blocks + PageBlock("k_new", PageBlock.Paragraph, "덧붙임"))))
            assertTrue(notes.setMapMeta("map_mfk2x0a5case1", title = "꺼진 등"))
            device.idle()
            assertEquals(SaveState.Saved to SaveState.Saved, s.saveState.value to notes.saveState.value)

            val page = listOf("/subtitle", "/updatedAt")
            val chapter = listOf("/title", "/updatedAt")
            val changed = lost(before.getValue("projects/$lamp"), "projects/$lamp").toSortedMap()
            assertEquals(
                (s.pages.value.associate { "pages/${it.kind}/${it.id}.json" to page } + s.chapters.value.associate { "scenarios/${it.id}/scenario.json" to chapter } +
                    mapOf("project.json" to listOf("/title", "/updatedAt", "/lastChapterId"), "maps/main.canvas" to listOf("/nodes/x"))).toSortedMap(),
                changed, "모르는 칸 $strange",
            )
            assertEquals(
                mapOf("project.json" to listOf("/updatedAt"), "pages/note/nt_mfk2x0a5keep01.json" to listOf("/updatedAt"), "pages/note/nt_mfk2x0a5sent02.json" to listOf("/updatedAt"),
                    "maps/map_mfk2x0a5case1.cvlt.json" to listOf("/title")).toSortedMap(),
                lost(before.getValue("notes"), "notes").toSortedMap(), "메모, 모르는 칸 $strange",
            )
            // 다시 켜도 화면 값이 같다.
            val shown = r.everything()
            assertEquals(shown, device.start().everything(), "모르는 칸 $strange")
        }
    }

    /** 옮기고 · 지우고 · 되살리는 동안에도 모르는 칸이 따라다닌다. */
    @Test
    fun unknownFieldsFollowTheBlock() {
        install(strange = true)
        val s = device.start().store(lamp)
        s.blocks("ch_mfk2x0a1one001"); s.blocks("ch_mfk2x0a1two002"); device.idle()
        assertTrue(s.moveBlockTo("ch_mfk2x0a1one001", "b_mfk2x0a1aaaa02", "ch_mfk2x0a1two002", 1) is BlockMove.Moved)
        assertTrue(s.updateBlock("ch_mfk2x0a1two002", s.blocks("ch_mfk2x0a1two002").value[1].copy(text = "불을 켜 줘.")))
        device.idle()
        val lines = device.file("projects/$lamp/scenarios/ch_mfk2x0a1two002/blocks.jsonl").readLines()
        assertEquals(3, lines.size)
        assertTrue("불을 켜 줘." in lines[1] && lines.all { "\"x_next\"" in it })
    }

    // ── 설정 ─────────────────────────────────────────────
    @Test
    fun settingsKeepWhatWasChosen() {
        for (strange in listOf(false, true)) {
            device.files.listFiles()!!.forEach(File::deleteRecursively)
            install(strange)
            val old = CvltJson.parseToJsonElement(device.file("settings.json").readText())
            val s = settings(); val now = s.settings.value
            assertFalse(s.settingsLost)
            // 고른 것은 그대로, 용어만 누구나 아는 말로.
            assertEquals("harbor-ink" to DarkMode.Dark, now.themeId to now.darkMode)
            assertEquals("flame-ink", now.appIcon)
            assertEquals(lamp to listOf(hidden), now.lastProjectId to now.hiddenProjects)
            assertEquals(Terminology.Standard, now.terminology)
            // 새 칸의 처음 값.
            assertEquals(LightColor.Book to ScriptFont.Default, now.light to now.scriptFont)
            assertEquals(AppSettings.fresh().run { Triple(webAddressSeen, sideChapters, sideWiki) }, now.run { Triple(webAddressSeen, sideChapters, sideWiki) })
            s.setDarkMode(DarkMode.Light); device.idle()
            assertEquals(listOf("/darkMode", "/terminology"), lost(old, CvltJson.parseToJsonElement(device.file("settings.json").readText())), "화면 효과 등 옛 칸 · 모르는 칸 $strange")
            assertEquals(s.settings.value, settings().settings.value)
        }
    }

    /** 0.5.0.0의 아이콘 여덟: 처음 값이던 것만 새 처음 값으로 바뀌고 골라 둔 것은 그대로. 이은 뒤에는 다시 바꾸지 않는다. */
    @Test
    fun chosenIconStays() {
        val old = File(sample, "settings.json").readText()
        for (id in listOf("nib-flame-mono", "nib", "nib-flame", "book", "flame2", "flame-ink", "nib-ink", "book-ink")) {
            device.files.listFiles()!!.forEach(File::deleteRecursively)
            device.write("settings.json", old.replace("\"flame-ink\"", "\"$id\""))
            val s = settings()
            assertEquals(if (id == "nib-flame-mono") "book" else id, s.settings.value.appIcon)
            s.setAppIcon("nib-flame-mono"); device.idle()
            assertEquals("nib-flame-mono", settings().settings.value.appIcon)
        }
    }

    @Test
    fun hiddenArchivedAndFavourites() {
        install()
        val r = device.start(); val set = settings().settings.value
        // 즐겨찾기 차례는 그대로, 숨긴 것은 자리만 지키고 나오지 않는다.
        val shown = r.projects.value.filter { it.favorite && !it.archived && it.id !in set.hiddenProjects }.map { it.id }
        assertEquals(listOf(star, lamp), HomeOrder.arrange(shown, set.homeOrder))
        assertEquals(listOf(archived), r.projects.value.filter { it.archived }.map { it.id })
        val skip = set.hiddenProjects.toSet()
        assertEquals(emptyList(), runBlocking { r.searchAll("아무도 몰라야", skip) })
        assertEquals(1, runBlocking { r.searchAll("아무도 몰라야") }.size)
    }

    /** 불러온 테마도 이어진다. */
    @Test
    fun importedThemeStays() {
        install()
        val bundled = File("src/main/assets/themes").listFiles()!!.filter { it.extension == "json" }.sorted()
        val themes = ThemeRepository(AppStorage(device.files, bundled = { bundled.map { it.readText() } }))
        assertEquals("항구의 먹" to false, themes.byId(settings().settings.value.themeId).let { it.nameKo to it.builtin })
    }

    /** 그때는 쓰던 글을 남기지 않았다 — 없이도 켜지고, 그 뒤로는 남는다. */
    @Test
    fun startsWithoutSession() {
        install()
        fun session() = SessionStore(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val s = session()
        assertNull(s.draft("ch_mfk2x0a1one001")); assertNull(s.scroll("ch_mfk2x0a1one001")); assertNull(s.mapView(lamp))
        s.setDraft("ch_mfk2x0a1one001", Draft(text = "쓰던 글")); runBlocking { s.flush() }
        assertEquals("쓰던 글", session().draft("ch_mfk2x0a1one001")?.text)
    }

    /** 0.5.0.0이 내보낸 `.cvlt`: 빈 기기에는 같은 id로, 이미 있으면 사본으로 — 어느 쪽이든 내용은 같다. */
    @Test
    fun oldExportComesIn() {
        val bytes = File(sample, "lamp.cvlt").readBytes()
        fun ProjectRepository.bring() = runBlocking { commitImport(prepareImport { ByteArrayInputStream(bytes) }) }
        val r = device.start()
        assertEquals(lamp, r.bring().id)
        fun same(id: String, vararg but: String) {
            device.idle()
            val old = File(sample, "projects/$lamp").let { d -> d.walkTopDown().filter { it.isFile }.associate { it.relativeTo(d).invariantSeparatorsPath to it.readText() } }
            for ((path, text) in old - "project.json") assertEquals(text, device.file("projects/$id/$path").readText(), path)
            assertContentEquals(but.toList().sorted(), lost(mapOf("project.json" to old.getValue("project.json")), "projects/$id").values.flatten().sorted())
        }
        same(lamp, "/openedAt")
        val copy = r.bring().id
        same(copy, "/id", "/title", "/openedAt")
        assertFalse(r.isReadOnly(copy))
    }
}
