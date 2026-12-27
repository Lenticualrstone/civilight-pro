package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.civilight.pro.core.check.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

/** 시험용 앱 안 폴더 하나(`filesDir`). 저장소는 안드로이드 `Context` 없이 만든다. */
internal class Device(val files: File = Files.createTempDirectory("device").toFile()) {
    val lock = WebEditLock()

    /** 지금 시각에 더하는 값(휴지통의 날수 시험). */
    var later = 0L
    val purged = mutableListOf<String>()

    /** 앱을 (다시) 켠다. [wait] = 서재를 다 읽을 때까지 기다림. */
    fun start(wait: Boolean = true, templates: List<String> = emptyList()): ProjectRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        return ProjectRepository(files, scope, lock, templateTexts = { templates }, onPurged = { purged += it }, now = { System.currentTimeMillis() + later })
            .also { r -> lock.onReread = { r.reread() }; lock.beforeUnlock = r::rereadThen; if (wait) idle() }
    }

    fun file(rel: String) = File(files, rel)
    fun write(rel: String, text: String) = file(rel).apply { parentFile!!.mkdirs() }.writeText(text)

    /** 맡긴 디스크 일이 모두 끝날 때까지([Io]는 한 줄). 디스크 일이 다시 디스크 일을 맡기는 경우까지 몇 번. */
    fun idle() = runBlocking { repeat(4) { withContext(Io) {} } }

    /** `.unread/`와 임시 파일을 뺀 모든 파일. */
    fun tree(rel: String): Map<String, String> = file(rel).walkTopDown().onEnter { !it.name.startsWith(".") }
        .filter { it.isFile && !it.name.startsWith(".") }.associate { it.relativeTo(file(rel)).invariantSeparatorsPath to it.readText() }

    /** 0.5.0.0이 만든 프로젝트 폴더 모양(그 앱의 CvltJson: 기본값도 적고 null은 뺀다). 손으로 적음. */
    fun project050(id: String = "prj_a") {
        write(
            "projects/$id/project.json",
            """{"id":"$id","title":"유리등 항로","logline":"등대섬 이야기","createdAt":1,"updatedAt":100,"archived":false,""" +
                """"categories":[{"id":"character","name":"인물","icon":"person","builtin":true},{"id":"nation","name":"국가","icon":"flag","builtin":true},""" +
                """{"id":"faction","name":"세력","icon":"shield","builtin":true},{"id":"place","name":"장소","icon":"pin","builtin":true},""" +
                """{"id":"term","name":"용어","icon":"book","builtin":true},{"id":"event","name":"사건","icon":"event","builtin":true}],""" +
                """"lastChapterId":"ch_a","openedAt":90,"cover":{"icon":"book","color":"violet"},"favorite":true,"showAccent":true,""" +
                """"hourglass":{"preset":2,"glass":"#D0C3FF"}}""",
        )
        write(
            "projects/$id/scenarios/ch_a/scenario.json",
            """{"id":"ch_a","title":"1장 · 첫 번째 등","order":["b_1","b_2","b_3"],"speakers":["pg_a"],"archived":false,"updatedAt":80,"index":0}""",
        )
        write(
            "projects/$id/scenarios/ch_a/blocks.jsonl",
            """{"id":"b_1","type":"scene","text":"#1 밤","ts":1}""" + "\n" +
                """{"id":"b_2","type":"dialogue","speaker":"pg_a","text":"불을 켜 줘.","ts":2}""" + "\n" +
                """{"id":"b_3","type":"direction","text":"파도 소리.","ts":3}""" + "\n",
        )
        write("projects/$id/scenarios/ch_b/scenario.json", """{"id":"ch_b","title":"2장","order":[],"speakers":[],"archived":false,"updatedAt":70,"index":1}""")
        write("projects/$id/scenarios/ch_b/blocks.jsonl", "\n")
        write(
            "projects/$id/pages/character/pg_a.json",
            """{"id":"pg_a","kind":"character","title":"하늬","subtitle":"항해사","tags":["등대"],"affiliation":"pg_f","infobox":[{"label":"나이","value":"19"}],"sections":[],""" +
                """"blocks":[{"id":"k1","type":"section","text":"개요","folded":false},{"id":"k2","type":"paragraph","text":"[[page:pg_f]] 소속.","folded":false},""" +
                """{"id":"k3","type":"swatch","text":"항해복","folded":false,"title":"먹빛 남색","color":"#1F2A44"}],"footnotes":[{"id":"1","body":"각주"}],""" +
                """"relations":[{"to":"pg_f","label":"소속"}],"archived":false,"updatedAt":60,"portrait":{"icon":"person","color":"violet"},"locked":false,"favorite":false,"accent":"k3"}""",
        )
        write(
            "projects/$id/pages/faction/pg_f.json",
            """{"id":"pg_f","kind":"faction","title":"등불조합","subtitle":"","tags":[],"infobox":[],"sections":[],"blocks":[],"footnotes":[],"relations":[],"archived":false,"updatedAt":50,"locked":false,"favorite":false}""",
        )
        write("projects/$id/maps/main.canvas", """{"nodes":[{"id":"n1","type":"text","x":0,"y":0,"width":100,"height":40,"text":"하늬"}],"edges":[]}""")
        write("projects/$id/maps/main.cvlt.json", """{"nodes":{"n1":{"role":"page","pageId":"pg_a"}}}""")
    }
}
