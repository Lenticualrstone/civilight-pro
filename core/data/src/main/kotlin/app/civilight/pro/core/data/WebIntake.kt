package app.civilight.pro.core.data

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.Layout
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.format.ProjectMigration
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.ProjectMeta
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.Base64

/** 끊겼다 다시 이어진 웹이 보낸 것 하나. [bytes] null = 지움. */
class WebPut(val s: Long, val path: String, val bytes: ByteArray?)

enum class WebTaken { Done, Locked, Failed }

/**
 * 웹(QR 무선 연결)이 고친 것을 휴대폰 파일에 넣는 곳. 휴대폰에서 쓴 것과 휴대폰만 아는 것을 웹이 지우지 않게 한다.
 *
 * - 웹이 모르는 `project.json`의 칸은 지금 값을 지킨다([withPhoneKeys]).
 * - 그림을 지우라고 해도 문서 · 표지 · 휴지통 · 읽지 못한 문서가 쓰면 파일을 남긴다.
 * - 끊긴 뒤 늦게 온 것([resent])은 웹이 마지막으로 알던 모습([WebLedger])과 지금 파일을 견준다. 그 사이 휴대폰에서 고쳤으면
 *   휴대폰 글을 그대로 두고 웹의 글은 `.unread/`에 남겨 「읽지 못한 부분」에 보인다.
 * - 숨긴 프로젝트의 늦은 글은 따로 받아 두었다가([held]) 기기 인증을 거쳐 웹에 열 때 같은 견주기로 넣는다([openHeld]).
 *
 * 경로는 `filesDir` 기준이고, 부르는 쪽이 받아도 되는 자리인지 먼저 본다. 화면 스레드에서 부르지 않는다.
 */
class WebIntake(
    private val files: File,
    /** 기기에만 있고 백업에도 웹에도 가지 않는 자리. */
    own: File,
    private val projects: ProjectRepository,
    private val hidden: () -> Set<String>,
    /** 파일 하나를 원자적으로 쓴다(null = 지움). 못 쓰면 던진다. */
    private val put: (String, ByteArray?) -> Unit,
) {
    private val ledger = WebLedger(File(own, "seen.txt"))
    private val heldDir = File(own, "held")

    /** 이어진 웹이 방금 고친 것. */
    @Synchronized
    fun write(path: String, bytes: ByteArray?, s: Long) = place(path, bytes, s)

    @Synchronized
    fun refused(s: Long) = ledger.answered(s)

    /** 웹에 이 파일들을 다 보냈다 — 이제 웹이 아는 모습이다. */
    @Synchronized
    fun sent(sent: Map<String, ByteArray>, vault: Boolean) {
        val ids = hidden()
        ledger.reset(ledger.known.filterKeys { (projectOf(it) in ids) != vault } + sent.mapValues { (p, b) -> markOf(p, b) })
    }

    // ── 늦게 온 것 ───────────────────────────────────────
    fun resent(items: List<WebPut>): List<WebTaken> = inLine { take(items) }

    /** 열린 저장소의 읽기 · 쓰기와 같은 줄에서 한다 — 「읽지 못한 부분」의 목록을 서로 덮지 않게. */
    private fun <T> inLine(block: () -> T): T = runBlocking { withContext(Io) { synchronized(this@WebIntake, block) } }

    private fun take(items: List<WebPut>): List<WebTaken> {
        if (items.isEmpty()) return emptyList()
        val ids = hidden()
        val follows = ledger.follows(items.first().let { it.s to seal(it) })
        val answers = HashMap<WebPut, WebTaken>()
        val fresh = items.filter { i -> ledger.has(i.s, seal(i)).also { if (it) answers[i] = WebTaken.Done } == false }
        val (locked, open) = fresh.partition { projectOf(it.path) in ids }
        answers += settle(open.map { Late(it, follows) })
        for (i in locked) answers[i] = when {
            // 앞 연결에서 웹이 받아 본 적이 없는 프로젝트다.
            "projects/${projectOf(i.path)}/${Layout.PROJECT}" !in ledger.known -> WebTaken.Locked
            runCatching { hold(i, follows) }.isSuccess -> WebTaken.Done
            else -> WebTaken.Failed
        }
        // 적은 차례가 아니라 웹이 보낸 차례로 기억한다 — 다음에 이을 때 번호가 이어지는지 본다.
        for (i in items) when (answers.getValue(i)) {
            WebTaken.Done -> ledger.done(i.s, seal(i))
            WebTaken.Locked -> ledger.answered(i.s)
            WebTaken.Failed -> ledger.owe(i.s, seal(i))
        }
        return items.map { answers.getValue(it) }
    }

    /** 늦게 온 것 하나. [follows]가 아니면 웹이 알던 모습을 모른다(다른 탭이거나 기억이 없음). */
    private class Late(val item: WebPut, val follows: Boolean)

    private fun settle(late: List<Late>): Map<WebPut, WebTaken> {
        val out = HashMap<WebPut, WebTaken>()
        for ((store, all) in late.groupBy { storeOf(it.item.path) }) {
            // 같은 파일은 마지막 것만 쓴다. 지우는 것은 뒤에 — 아직 쓰는 그림인지 다 쓴 뒤의 글로 본다.
            val last = all.associateBy { it.item.path }.values.sortedBy { it.item.bytes == null }
            val done = if (store == null) last.associate { it.item.path to attempt { loose(it) } } else settleStore(store, last)
            all.forEach { out[it.item] = if (done.getValue(it.item.path)) WebTaken.Done else WebTaken.Failed }
        }
        return out
    }

    private inline fun attempt(block: () -> Unit): Boolean = runCatching(block).isSuccess

    /** 프로젝트 밖(테마): 휴대폰에서 바꿨으면 휴대폰 것. */
    private fun loose(l: Late) { if (!l.changed(listOf(l.item.path))) place(l.item.path, l.item.bytes, 0) }

    private fun settleStore(store: String, last: List<Late>): Map<String, Boolean> {
        val info = "$store/${Layout.PROJECT}"
        // 휴대폰에서 영구 삭제한 프로젝트를 반쪽으로 되살리지 않는다.
        if (ledger.known[info].let { it != null && it != GONE } && !file(info).isFile) return last.associate { it.item.path to true }
        // 웹이 프로젝트를 통째로 지웠다: 하나라도 휴대폰에서 고쳤으면 지우지 않는다. 일부만 지우면 열 수 없는 프로젝트가 된다.
        val whole = last.firstOrNull { it.item.path == info && it.item.bytes == null }
        val kept = whole != null && whole.changed(under(store).filter { !it.startsWith("$store/${Layout.MEDIA}/") })
        val paths = (under(store) + ledger.known.filterValues { it != GONE }.keys.filter { it.startsWith("$store/") }).distinct().groupBy(::unitOf)
        val units = last.map { unitOf(it.item.path) }.distinct().associateWith { u ->
            kept || last.any { unitOf(it.item.path) == u && it.changed(paths[u].orEmpty()) }
        }
        val folder = ProjectFolder(file(store))
        return last.associate { l ->
            val (path, bytes) = l.item.path to l.item.bytes
            path to attempt {
                when {
                    path.startsWith("$store/${Layout.MEDIA}/") -> if (bytes != null || !kept) place(path, bytes, 0)
                    !units.getValue(unitOf(path)) -> {
                        // 앞의 탭인지 확실하지 않으면 덮는 글도 하나 남긴다(알리지는 않는다).
                        if (!ledger.sure && file(path).isFile && bytes?.contentEquals(file(path).readBytes()) != true) folder.keepReplaced(path.removePrefix("$store/"), null, 0)
                        place(path, bytes, 0)
                    }
                    bytes == null -> Unit
                    else -> {
                        val mark = markOf(path, bytes)
                        // 웹이 새로 고친 것이 없거나 이미 같은 글이면 남길 것도 없다.
                        if (mark != ledger.known[path] && mark != nowOf(path)) folder.setAside(path.removePrefix("$store/"), bytes, projects.now())
                    }
                }
            }
        }
    }

    /** 웹이 마지막으로 알던 뒤로 [paths] 가운데 하나라도 휴대폰에서 바뀌었는지. 알던 모습을 모르면, 있거나 있던 파일은 바뀐 것으로 본다. */
    private fun Late.changed(paths: List<String>): Boolean = paths.any { p ->
        val then = ledger.known[p] ?: GONE
        val now = nowOf(p)
        if (follows) now != then else now != GONE || then != GONE
    }

    // ── 숨긴 프로젝트의 늦은 글 ─────────────────────────────
    /** 아직 제자리에 넣지 않은 수. */
    @Synchronized
    fun held(): Int = heldFiles().size

    /** 받아 둔 것을 넣고 넣은 수를 돌려준다. [all]이 아니면 더는 숨기지 않은 프로젝트의 것만. */
    fun openHeld(all: Boolean): Int = inLine { open(all) }

    private fun open(all: Boolean): Int {
        val ids = hidden()
        val read = heldFiles().mapNotNull { f -> readHeld(f)?.let { f to it } }
        // 그 사이 영구 삭제한 프로젝트의 글은 남겨 두지 않는다.
        val (alive, dead) = read.partition { (_, l) -> storeOf(l.item.path)?.let { file(it).isDirectory } == true }
        dead.forEach { it.first.delete() }
        val due = alive.filter { (_, l) -> all || projectOf(l.item.path) !in ids }
        val taken = settle(due.map { it.second })
        return due.count { (f, l) -> (taken[l.item] == WebTaken.Done).also { if (it) f.delete() } }
    }

    private fun heldFiles(): List<File> = heldDir.listFiles().orEmpty().filter { it.name.endsWith(".json") && !it.name.startsWith(".") }.sorted()

    /** 웹은 받았다는 답에 제 것을 버린다 → 디스크까지 내린 뒤에 돌아온다. 같은 파일은 나중 것만. */
    private fun hold(i: WebPut, follows: Boolean) {
        val o = mapOf("p" to JsonPrimitive(i.path), "b" to JsonPrimitive(i.bytes?.let { Base64.getEncoder().encodeToString(it) }), "follows" to JsonPrimitive(follows))
        ProjectFolder.atomicWrite(File(heldDir, "${MediaFiles.sha256(i.path.encodeToByteArray())}.json"), JsonObject(o).toString())
    }

    private fun readHeld(f: File): Late? = runCatching {
        val o = CvltJson.parseToJsonElement(f.readText()) as JsonObject
        val b = o.getValue("b") as JsonPrimitive
        val path = (o.getValue("p") as JsonPrimitive).content
        Late(WebPut(0, path, if (b.isString) Base64.getDecoder().decode(b.content) else null), (o.getValue("follows") as JsonPrimitive).content == "true")
    }.getOrNull()

    // ── 쓰기 ────────────────────────────────────────────
    /** 제자리에 쓰고, 웹이 아는 모습을 새로 한다. [s] 0 = 번호는 따로 적는다. */
    private fun place(path: String, bytes: ByteArray?, s: Long) {
        val store = storeOf(path)
        val image = store != null && path.startsWith("$store/${Layout.MEDIA}/")
        if (bytes == null && image && inUse(store!!, path.removePrefix("$store/"))) return ledger.done(s, "$GONE $path")
        val next = if (bytes != null && store != null && path == "$store/${Layout.PROJECT}" && file(path).isFile) withPhoneKeys(bytes, file(path).readBytes()) else bytes
        put(path, next)
        ledger.wrote(s, path, next?.let { markOf(path, it) } ?: GONE)
        if (bytes == null && store != null) sweep(store)
    }

    /** 프로젝트를 통째로 지울 때 쓰는 문서가 아직 있어 남긴 그림: 다른 것이 다 없어졌으면 함께 지운다. */
    private fun sweep(store: String) {
        if (!store.startsWith("projects/") || file("$store/${Layout.PROJECT}").exists()) return
        val media = "$store/${Layout.MEDIA}/"
        val left = under(store)
        if (left.all { it.startsWith(media) }) left.forEach { put(it, null) }
    }

    private class Used(val stamp: List<Any>, val images: Set<String>, val folder: ProjectFolder)
    /** 그림 여럿을 잇달아 지울 때 문서를 매번 다시 읽지 않게. */
    private var used: Pair<String, Used>? = null

    /** 이 그림을 쓰는 곳이 있는지. 하나라도 읽지 못해 알 수 없으면 true. */
    private fun inUse(store: String, image: String): Boolean = runCatching {
        if (!MediaFiles.isSafePath(image)) return false
        val id = store.substringAfterLast('/')
        val stamp = under(store).filter { !it.startsWith("$store/${Layout.MEDIA}/") }.map { p -> file(p).let { Triple(p, it.lastModified(), it.length()) } }
        val u = used?.takeIf { it.first == store && it.second.stamp == stamp }?.second ?: run {
            val folder = ProjectFolder(file(store), keepOriginals = false)
            val images = HashSet<String>()
            // 웹이 통째로 지우는 중이면 정보 파일이 이미 없을 수 있다.
            if (folder.exists()) folder.readProject().cover?.let { images += listOfNotNull(it.image, it.shelf) }
            for (p in folder.readPages()) { images += listOfNotNull(p.portrait?.image, p.portrait?.shelf) + p.blocks.mapNotNull { it.image } }
            for (t in folder.listTrashIds()) images += (folder.readTrash(t) ?: return true).images
            Used(stamp, images, folder).also { used = store to it }
        }
        image in u.images || projects.bin.usesImage(id, image) || u.folder.unreadMentions(image)
    }.getOrDefault(true)

    // ── 경로 ────────────────────────────────────────────
    private fun file(path: String) = File(files, path)

    /** 점으로 시작하지 않는 파일 모두(`filesDir` 기준). */
    private fun under(dir: String): List<String> = file(dir).let { root ->
        root.walkTopDown().onEnter { it == root || !it.name.startsWith(".") }.filter { it.isFile && !it.name.startsWith(".") }
            .map { it.relativeTo(files).invariantSeparatorsPath }.toList()
    }

    private fun nowOf(path: String): String = file(path).let { if (it.isFile) markOf(path, it.readBytes()) else GONE }

    private fun seal(i: WebPut) = "${i.bytes?.let { markOf(i.path, it) } ?: GONE} ${i.path}"

    /** 함께 바뀌는 파일의 묶음: 장 폴더, 관계도의 짝. 나머지는 파일 하나. 문서는 분류를 옮겨도 같은 것이라 id로 본다. */
    private fun unitOf(path: String): String {
        val store = storeOf(path) ?: return path
        val p = path.removePrefix("$store/").split('/')
        return when {
            p[0] == Layout.SCENARIOS && p.size > 2 -> "$store/${p[0]}/${p[1]}"
            p[0] == Layout.PAGES && p.size == 3 || p[0] == Layout.MAPS && p.size == 2 -> "$store/${p[0]}/${p.last().substringBefore('.')}"
            else -> path
        }
    }

    internal companion object {
        const val GONE = "-"

        /** 웹이 비우면 빠진 채 오는 칸 — 옛 값을 되살리지 않는다. */
        private val Clearable = setOf("lastChapterId", "cover", "eventMergeAsked", "hourglass")

        /** 프로젝트의 폴더(`projects/<id>` · `notes`). 그 밖은 null. */
        fun storeOf(path: String): String? = path.split('/').let { p ->
            when {
                p[0] == "projects" && p.size > 2 && Ids.isSafe(p[1]) -> "projects/${p[1]}"
                p[0] == "notes" && p.size > 1 -> "notes"
                else -> null
            }
        }

        private fun projectOf(path: String): String? = storeOf(path)?.takeIf { it != "notes" }?.substringAfter('/')

        /**
         * 웹이 보낸 `project.json`에 빠진 맨 위 칸을 휴대폰의 지금 값으로 채운다. 옛 웹은 제가 모르는 칸(즐겨찾기의 차례 · 인물 색)을 버리고 다시 적는다.
         * 채울 것이 없거나 어느 한쪽이라도 읽지 못하면 받은 그대로.
         */
        fun withPhoneKeys(web: ByteArray, phone: ByteArray): ByteArray {
            fun read(b: ByteArray) = runCatching { CvltJson.parseToJsonElement(b.decodeToString()) as? JsonObject }.getOrNull()
            val new = read(web) ?: return web
            val missing = read(phone).orEmpty().filterKeys { it !in new && it !in Clearable }
            return if (missing.isEmpty()) web else JsonObject(new + missing).toString().encodeToByteArray()
        }

        /** 내용의 표. 프로젝트 정보는 열기만 해도 바뀌는 칸과 옛 웹이 모르는 칸을 빼고 본다. */
        fun markOf(path: String, bytes: ByteArray): String {
            val meta = if (storeOf(path)?.let { path == "$it/${Layout.PROJECT}" } == true) {
                runCatching { ProjectMigration.migrate(CvltJson.decodeFromString(ProjectMeta.serializer(), bytes.decodeToString())) }.getOrNull()
            } else null
            val plain = meta?.copy(updatedAt = 0, openedAt = 0, lastChapterId = null, starOrder = emptyList(), personColor = true)
            return MediaFiles.sha256(plain?.let { CvltJson.encodeToString(ProjectMeta.serializer(), it).encodeToByteArray() } ?: bytes)
        }
    }
}

/**
 * 웹이 마지막으로 알던 휴대폰 파일의 모습(경로 → 내용의 표)과 이미 받은 번호. 앱이 꺼졌다 켜져도 남게 파일에 둔다.
 * 저장마다 통째로 다시 적지 않게 줄을 덧붙이기만 한다. 한 줄 = 번호 · 갈래(`=` 이 모습을 앎, `!` 받기만 함, `?` 적지 못해 답하지 않음, `~` 앞 연결에서 받음) · 표 · 경로.
 * 덧붙이지 못했거나 잃으면 「모름」이 되고, 그때는 휴대폰 글을 지키는 쪽이다.
 */
private class WebLedger(private val file: File) {
    private val marks = HashMap<String, String>()
    private val seals = LinkedHashSet<String>()
    /** 적지 못해 답하지 않은 것 — 웹이 다시 보낸다. */
    private val owed = LinkedHashSet<String>()
    /** 이 연결에서 마지막으로 답한 번호. 0 = 아직 없음. */
    private var last = 0L

    val known: Map<String, String> get() = marks
    /** 다음에 올 번호를 알아, 같은 탭이 이어 보낸 것인지 가릴 수 있는지. */
    var sure = false
        private set

    init {
        runCatching { if (file.isFile) file.forEachLine(action = ::take) }
    }

    private fun take(line: String) {
        val p = line.split(' ', limit = 4)
        val s = p.getOrNull(0)?.toLongOrNull() ?: return
        if (p.size < 4) return
        if (p[1] == "=") marks[p[3]] = p[2]
        // 서재를 보낼 때 옮겨 적은 앞 연결의 번호는 이어지는 번호로 세지 않는다.
        if (p[1] == "?") { owed += "$s ${p[2]} ${p[3]}"; return }
        if (s > 0) { seals += "$s ${p[2]} ${p[3]}"; if (p[1] != "~") last = s }
    }

    private fun add(line: String) {
        take(line)
        runCatching { file.parentFile?.mkdirs(); file.appendText("$line\n") }
    }

    fun wrote(s: Long, path: String, mark: String) { if ('\n' !in path) add("$s = $mark $path") }
    /** 받았지만 파일의 모습은 그대로. [seal] = 표 · 경로. */
    fun done(s: Long, seal: String) { if (s > 0 && '\n' !in seal) add("$s ! $seal") }
    fun owe(s: Long, seal: String) { if (s > 0 && '\n' !in seal) add("$s ? $seal") }
    fun answered(s: Long) = done(s, "${WebIntake.GONE} ")

    fun has(s: Long, seal: String): Boolean = s > 0 && "$s $seal" in seals

    /** 처음 다시 온 것([first] = 번호와 표 · 경로)이 마지막 연결에 이어지는지. 그 연결에서 웹이 아무것도 고치지 않았으면 알 수 없어 이어진다고 본다([sure]가 false). */
    fun follows(first: Pair<Long, String>): Boolean {
        val again = has(first.first, first.second) || "${first.first} ${first.second}" in owed
        sure = again || last > 0
        return again || last == 0L || first.first == last + 1
    }

    fun reset(next: Map<String, String>) {
        val old = seals.toList().takeLast(KEEP)
        val still = owed.filter { it !in seals }.takeLast(KEEP)
        marks.clear(); seals.clear(); owed.clear(); last = 0
        val lines = next.filterKeys { '\n' !in it }.map { (p, m) -> "0 = $m $p" } + old.map { it.replaceFirst(" ", " ~ ") } + still.map { it.replaceFirst(" ", " ? ") }
        lines.forEach(::take)
        // 옛 모습이 남으면 휴대폰에서 고친 것을 알아보지 못한다.
        runCatching { ProjectFolder.atomicWrite(file, lines.joinToString("\n", postfix = "\n")) }.onFailure { file.delete() }
    }

    private companion object { const val KEEP = 2000 }
}
