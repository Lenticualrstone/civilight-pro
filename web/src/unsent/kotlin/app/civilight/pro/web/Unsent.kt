package app.civilight.pro.web

import app.civilight.pro.core.model.Ids
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 휴대폰에 아직 닿지 않은 바꿈. 화면도 전송도 모르는 셈이다(시험: `:core:check`의 UnsentCases).
 *
 * 보낸 것은 휴대폰이 받았다고 할 때까지 여기 남는다. 끊기거나 잠겨서 못 간 것은 [held]에 쥐고 있다가, 휴대폰의 지금 파일을
 * 받은 뒤([meet]) 견주어 보낸다. 끊긴 사이 휴대폰에서도 고쳤을 수 있으므로 무턱대고 덮지 않는다:
 * - 휴대폰이 그대로면 웹의 것을 보낸다.
 * - 휴대폰도 고쳤으면 하나로 합친다([JsonMerge]). 원고는 블록끼리, 페이지는 칸끼리.
 * - 같은 글을 양쪽이 고쳐 합칠 수 없으면 휴대폰의 것을 그대로 두고, 웹의 것은 「… (웹)」이라는 새 장 · 새 페이지로 둔다.
 * - 프로젝트가 휴대폰에 보이지 않으면(숨겼거나, 지웠거나, 다른 휴대폰) 보내지 않고 계속 쥔다.
 *
 * 보내는 도중에도 다시 끊길 수 있으므로, 글이 들어가는 파일을 빠지는 파일보다 먼저 보낸다([safely]).
 */
internal class Unsent {
    /** 갈라지기 전의 모양: 휴대폰에 있는 것으로 아는 내용. 끊긴 뒤에는 [held]에 얽힌 것만 남긴다. */
    private val known = HashMap<String, ByteArray>()
    private class Change(val path: String, val bytes: ByteArray?)
    /** 보냈고 답을 기다리는 것. 열쇠 = 전송 번호. */
    private val flying = LinkedHashMap<Int, Change>()
    /** 갈 때를 기다리는 것. 파일마다 마지막 것만, null = 지움. 차례 = 마지막에 쓴 차례. */
    private val held = LinkedHashMap<String, ByteArray?>()
    /** 보냈으나 받았는지 듣지 못한 내용들. 휴대폰이 이 가운데 하나를 갖고 있으면 휴대폰에서 고친 것이 아니다. */
    private val unheard = HashMap<String, ArrayList<ByteArray?>>()

    /** 쥐고 있는 파일의 수. */
    val size: Int get() = held.size
    val paths: Set<String> get() = held.keys

    fun sent(seq: Int, path: String, bytes: ByteArray?) {
        flying[seq] = Change(path, bytes)
        held -= path
    }

    /** 휴대폰이 저장했다고 한다. */
    fun arrived(seq: Int) {
        val c = flying.remove(seq) ?: return
        if (c.bytes == null) known -= c.path else known[c.path] = c.bytes
        if (c.path !in held) unheard -= c.path
    }

    /** 휴대폰이 받을 수 없는 것이라 한다(규칙에 어긋난 경로 …). 다시 보내도 같으므로 쥐지 않는다. */
    fun rejected(seq: Int) { flying -= seq }

    /** 휴대폰이 지금은 받지 않는다(잠김 · 저장 공간). 뒤에 보낸 같은 파일이 없으면 쥔다. */
    fun refused(seq: Int) {
        val c = flying.remove(seq) ?: return
        if (flying.values.none { it.path == c.path }) hold(c)
    }

    /** 앞서 쥔 것이 있으면 그 자리를 비우고 맨 뒤로. */
    private fun hold(c: Change) { held -= c.path; held[c.path] = c.bytes }

    /** 끊겼다. 답을 듣지 못한 것을 모두 쥐고, 견주는 데 쓰지 않을 휴대폰 글은 버린다. */
    fun lost() {
        for (c in flying.values) {
            unheard.getOrPut(c.path) { ArrayList() } += c.bytes
            hold(c)
        }
        flying.clear()
        val units = held.keys.mapTo(HashSet(), ::unitOf)
        val projects = held.keys.mapTo(HashSet(), ::rootOf)
        known.keys.retainAll { unitOf(it) in units || it.endsWith("/$PROJECT") && rootOf(it) in projects }
    }

    /** 쥔 것 가운데 [only]를 견주지 않고 내준다: 이어진 채로 다시 보낼 때(그동안 휴대폰은 읽기만 하므로 바뀌지 않았다). */
    fun again(only: Set<String>): List<Pair<String, ByteArray?>> = safely(held.filterKeys { it in only }, known)

    /** 숨긴 프로젝트([ids])를 잠갔다. 아직 닿지 않은 것과 견줄 것만 남기고 그 글을 버린다. */
    fun close(ids: Collection<String>) {
        val left = (held.keys + flying.values.map { it.path }).mapTo(HashSet(), ::unitOf)
        known.keys.removeAll { p -> ids.any { p.startsWith("projects/$it/") } && unitOf(p) !in left && !p.endsWith("/$PROJECT") }
    }

    fun forget() { known.clear(); flying.clear(); held.clear(); unheard.clear() }

    /** [send] = 휴대폰에 보낼 것(차례대로, null = 지움. 한 파일이 두 번 나오면 뒤의 것이 끝 모양). [copies] = 따로 둔 장 · 페이지의 이름. */
    class Meeting(val send: List<Pair<String, ByteArray?>>, val copies: List<String>)

    /**
     * 휴대폰의 지금 파일([now])을 받았다. [whole] = 서재를 통째로 받음. 아니면 더 받은 것(숨긴 프로젝트)이다.
     * 보낼 곳이 보이는 것은 정리해 내주고, 아닌 것은 계속 쥔다.
     */
    fun meet(now: Map<String, ByteArray>, whole: Boolean): Meeting {
        val send = LinkedHashMap<String, ByteArray?>()
        val copies = ArrayList<String>()
        for ((root, inRoot) in held.keys.toList().groupBy(::rootOf)) {
            if (!reachable(root, now, whole)) continue
            // 프로젝트를 통째로 지운 것: 휴대폰에서 하나라도 달라졌으면 지우지 않는다(반만 지워진 프로젝트를 남기지 않게).
            if ("$root/$PROJECT" in held && held["$root/$PROJECT"] == null) {
                if (inRoot.all { held[it] == null && untouched(it, now) }) inRoot.filter { it in now }.forEach { send[it] = null }
                inRoot.forEach(::drop)
                continue
            }
            for ((unit, inUnit) in inRoot.groupBy(::unitOf)) if (settle(unit, inUnit, now, send, copies)) inUnit.forEach(::drop)
        }
        if (whole) {
            val roots = held.keys.mapTo(HashSet(), ::rootOf)
            known.keys.retainAll { rootOf(it) in roots }
        }
        // 끝내 정리하지 못해 쥔 묶음은 갈라지기 전의 모양을 잊지 않는다.
        val stuck = held.keys.mapTo(HashSet(), ::unitOf)
        for ((path, bytes) in now) if (unitOf(path) !in stuck) known[path] = bytes
        return Meeting(safely(send, now), copies)
    }

    /**
     * 어디에서 끊겨도 글이 휴대폰의 어느 파일에든 남는 차례로 세운다. [there] = 휴대폰의 지금 파일.
     * 휴지통에 넣은 것 → 그 밖에 쓰는 것 → 지우는 것. 쓰는 것 가운데 장은 글이 정보보다 먼저이고,
     * 블록이 장을 옮겼으면 받는 장이 앞 장보다 먼저다. 서로 주고받은 두 장은 한쪽을 뺄 블록까지 담아 한 번 더 보낸다.
     */
    private fun safely(changes: Map<String, ByteArray?>, there: Map<String, ByteArray>): List<Pair<String, ByteArray?>> {
        val out = ArrayList<Pair<String, ByteArray?>>()
        val texts = changes.keys.filter { it.endsWith("/$BLOCKS") }
        val has = texts.associateWith { blocks(changes[it]) }
        /** 그 장에서 빠지는 블록(id → 줄). */
        val leaving = texts.associateWith { t -> blocks(there[t]).filterKeys { it !in has.getValue(t) } }
        val begun = HashSet<String>()
        val done = HashSet<String>()
        val both = HashSet<String>()
        fun chapter(text: String) {
            if (!begun.add(text)) return
            for (to in texts) {
                if (to == text || to in done || leaving.getValue(text).keys.none { it in has.getValue(to) }) continue
                if (to !in begun) { chapter(to); continue }
                // 돌고 돌아 제자리다. 먼저 시작한 장([to])을, 빠질 블록을 남긴 채 보내 둔다.
                if (both.add(to)) {
                    val lines = lines(changes[to]) + leaving.getValue(to).values
                    out += to to (lines.joinToString("\n") { it.decodeToString() } + "\n").encodeToByteArray()
                }
            }
            if (changes[text] != null) out += text to changes[text]
            val info = text.removeSuffix(BLOCKS) + SCENARIO
            changes[info]?.let { out += info to it }
            done += text
        }
        changes.forEach { (p, b) -> if (b != null && "/trash/" in p) out += p to b }
        for ((p, b) in changes) when {
            b == null || "/trash/" in p -> Unit
            p in has -> chapter(p)
            p.endsWith("/$SCENARIO") && p.removeSuffix(SCENARIO) + BLOCKS in has -> chapter(p.removeSuffix(SCENARIO) + BLOCKS)
            else -> out += p to b
        }
        changes.forEach { (p, b) -> if (b == null) out += p to null }
        return out
    }

    private fun drop(path: String) { held -= path; unheard -= path }

    /** 휴대폰에 있는 프로젝트이거나, 끊긴 사이 웹에서 새로 만든 것인지. 메모 · 테마는 늘 있다. 서재의 일부만 받았으면 거기 든 프로젝트만. */
    private fun reachable(root: String, now: Map<String, ByteArray>, whole: Boolean): Boolean {
        val meta = "$root/$PROJECT"
        return meta in now || whole && (!root.startsWith("projects/") || meta !in known && held[meta] != null)
    }

    /** 갈라진 뒤로 휴대폰에서 고치지 않았는지. */
    private fun untouched(path: String, now: Map<String, ByteArray>): Boolean {
        val p = now[path]
        return same(p, known[path]) || unheard[path].orEmpty().any { same(p, it) }
    }

    /** 웹에서의 모양. 쥐고 있지 않으면 휴대폰이 아는 것과 같다. */
    private fun mine(path: String): ByteArray? = if (path in held) held[path] else known[path]

    /** 한 덩어리(장 하나 · 페이지 하나 · 관계도 하나 · 그 밖의 파일 하나)를 정리한다. 어쩔 수 없으면 false(계속 쥔다). */
    private fun settle(unit: String, paths: List<String>, now: Map<String, ByteArray>, send: MutableMap<String, ByteArray?>, copies: MutableList<String>): Boolean {
        val todo = paths.filter { !same(held[it], now[it]) }
        if (todo.all { untouched(it, now) }) { todo.forEach { send[it] = held[it] }; return true }
        val parts = unit.split('/')
        val kind = parts[parts.size - 2]
        val id = parts.last()
        return when (kind) {
            "scenarios" -> chapter(unit, id, now, send, copies)
            "pages" -> page(paths, id, now, send, copies)
            // 휴대폰에서 지운 관계도를 웹에서 고쳤다: 그림과 딸린 정보를 함께 되살린다.
            "maps" -> {
                val both = listOf("$unit.canvas", "$unit.cvlt.json")
                if (both.none { it in now }) both.forEach { p -> mine(p)?.let { send[p] = it } } else todo.forEach { single(it, now, send) }
                true
            }
            else -> { todo.forEach { single(it, now, send) }; true }
        }
    }

    private fun chapter(unit: String, id: String, now: Map<String, ByteArray>, send: MutableMap<String, ByteArray?>, copies: MutableList<String>): Boolean {
        val info = "$unit/$SCENARIO"
        val text = "$unit/$BLOCKS"
        // 웹에서 지웠는데 휴대폰에서 고쳤다: 남긴다.
        val myInfo = mine(info) ?: return true
        val myText = mine(text)
        if (now[info] != null) mergeChapter(info, text, myInfo, myText, now)?.let { (i, t) ->
            if (!same(t, now[text])) send[text] = t
            if (!same(i, now[info])) send[info] = i
            return true
        }
        // 합칠 수 없거나 휴대폰에는 없는 장이다. 새 장으로 둔다.
        val o = parse(myInfo) ?: return false
        val fresh = unit.removeSuffix(id) + Ids.chapter()
        val renamed = HashMap<String, String>()
        val lines = lines(myText).map { line ->
            val b = parse(line)?.takeIf { it.str("id") != null } ?: return@map line.decodeToString()
            JsonObject(b + ("id" to JsonPrimitive(Ids.block().also { renamed[b.str("id")!!] = it }))).toString()
        }
        val chapters = (now.keys + send.keys).filter { it.startsWith(unit.removeSuffix(id)) && it.endsWith("/$SCENARIO") }
        val last = chapters.maxOfOrNull { c -> ((send[c] ?: now[c])?.let(::parse)?.get("index") as? JsonPrimitive)?.intOrNull ?: 0 } ?: 0
        val order = (o["order"] as? JsonArray).orEmpty().map { e -> (e as? JsonPrimitive)?.contentOrNull?.let { renamed[it] }?.let(::JsonPrimitive) ?: e }
        val title = o.str("title").orEmpty() + MARK
        val changed = mapOf("id" to JsonPrimitive(fresh.substringAfterLast('/')), "title" to JsonPrimitive(title), "order" to JsonArray(order), "index" to JsonPrimitive(last + 1))
        // 글이 먼저: 여기서 다시 끊겨도 글 없는 장이 남지 않는다.
        send["$fresh/$BLOCKS"] = (lines.joinToString("\n") + "\n").encodeToByteArray()
        send["$fresh/$SCENARIO"] = JsonObject(o + changed).toString().encodeToByteArray()
        copies += title
        return true
    }

    /** 장의 정보와 글을 함께 합친다. 읽지 못하는 줄이 있거나 같은 글이 부딪치면 null. */
    private fun mergeChapter(info: String, text: String, myInfo: ByteArray, myText: ByteArray?, now: Map<String, ByteArray>): Pair<ByteArray, ByteArray>? {
        fun rows(bytes: ByteArray?): JsonArray? = lines(bytes).map { parse(it)?.takeIf { b -> b.str("id") != null } ?: return null }.let(::JsonArray)
        val m = JsonMerge()
        val list = m.of(rows(known[text]) ?: return null, rows(now[text]) ?: return null, rows(myText) ?: return null) as JsonArray
        val head = m.of(known[info]?.let { parse(it) ?: return null }, parse(now.getValue(info)) ?: return null, parse(myInfo) ?: return null) as JsonObject
        if (m.clash) return null
        // 순서는 정보 파일이 정한다. 남은 블록이 순서에 빠지지 않게 한다.
        val ids = list.mapTo(LinkedHashSet<JsonElement>()) { it.jsonObject.getValue("id") }
        val order = (head["order"] as? JsonArray).orEmpty().filter { it in ids }
        val whole = JsonObject(head + ("order" to JsonArray((order + ids).distinct())))
        return whole.toString().encodeToByteArray() to (list.joinToString("\n") + "\n").encodeToByteArray()
    }

    private fun page(paths: List<String>, id: String, now: Map<String, ByteArray>, send: MutableMap<String, ByteArray?>, copies: MutableList<String>): Boolean {
        // 종류를 옮기면 옛 자리를 지우고 새 자리에 쓴다 — 쓴 쪽이 웹의 것이다. 지우기만 했으면 휴대폰의 것을 남긴다.
        val path = paths.lastOrNull { held[it] != null } ?: return true
        val o = parse(held[path]!!) ?: return false
        val there = now[path]
        if (paths.size == 1 && there != null) {
            val m = JsonMerge()
            val merged = m.of(known[path]?.let(::parse), parse(there), o)
            if (merged != null && !m.clash) {
                merged.toString().encodeToByteArray().let { if (!same(it, there)) send[path] = it }
                return true
            }
        }
        val fresh = Ids.page()
        val title = o.str("title").orEmpty() + MARK
        send[path.substringBeforeLast('/') + "/$fresh.json"] = JsonObject(o + mapOf("id" to JsonPrimitive(fresh), "title" to JsonPrimitive(title))).toString().encodeToByteArray()
        copies += title
        return true
    }

    /** 프로젝트 정보 · 관계도 · 휴지통 …: 칸끼리 합치고, 부딪치는 칸은 휴대폰의 것. 휴대폰에서 없앤 파일은 없는 채로(사진만 다시 보낸다 — 웹의 글이 쓸 수 있다). */
    private fun single(path: String, now: Map<String, ByteArray>, send: MutableMap<String, ByteArray?>) {
        val web = held[path] ?: return
        val phone = now[path] ?: run { if ("/media/" in path) send[path] = web; return }
        val merged = JsonMerge().of(known[path]?.let(::parse), parse(phone) ?: return, parse(web) ?: return) ?: return
        merged.toString().encodeToByteArray().let { if (!same(it, phone)) send[path] = it }
    }

    private companion object {
        const val PROJECT = "project.json"
        const val SCENARIO = "scenario.json"
        const val BLOCKS = "blocks.jsonl"
        /** 따로 둔 것의 이름 끝. */
        const val MARK = " (웹)"

        fun same(a: ByteArray?, b: ByteArray?): Boolean = a === b || a != null && b != null && a.contentEquals(b)
        fun parse(bytes: ByteArray): JsonObject? = runCatching { Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)) as? JsonObject }.getOrNull()
        fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
        /** 원고의 블록(id → 줄). 읽지 못하는 줄은 빠진다. */
        fun blocks(bytes: ByteArray?): Map<String, ByteArray> = buildMap { for (l in lines(bytes)) parse(l)?.str("id")?.let { put(it, l) } }
        /** 빈 줄을 뺀 줄들. 글자로 풀지 않고 나눈다(깨진 글자가 있어도 그대로 남게). */
        fun lines(bytes: ByteArray?): List<ByteArray> = buildList {
            var from = 0
            val all = bytes ?: return@buildList
            for (i in 0..all.size) if (i == all.size || all[i] == '\n'.code.toByte()) {
                all.copyOfRange(from, i).takeIf { line -> line.any { it > 32 || it < 0 } }?.let(::add)
                from = i + 1
            }
        }

        /** `projects/<id>` · `notes` · `themes`. */
        fun rootOf(path: String): String = path.split('/').let { if (it[0] == "projects" && it.size > 2) "projects/${it[1]}" else it[0] }

        /** 함께 움직여야 뜻이 맞는 파일 묶음: 장은 정보와 글, 관계도는 그림과 딸린 정보, 페이지는 종류를 옮겨도 하나. */
        fun unitOf(path: String): String {
            val root = rootOf(path)
            val rest = path.removePrefix("$root/").split('/')
            return when {
                rest[0] == "scenarios" && rest.size > 2 -> "$root/scenarios/${rest[1]}"
                rest[0] == "pages" && rest.size > 2 -> "$root/pages/${rest.last().removeSuffix(".json")}"
                rest[0] == "maps" -> "$root/maps/${rest.last().removeSuffix(".canvas").removeSuffix(".cvlt.json")}"
                else -> path
            }
        }
    }
}
