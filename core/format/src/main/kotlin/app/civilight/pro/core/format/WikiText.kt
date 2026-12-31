package app.civilight.pro.core.format

import app.civilight.pro.core.model.WikiPage

/**
 * 위키 본문 한 블록의 글 문법. 화면(읽기 · 편집)과 옮기기 · 찾기가 함께 쓴다.
 *
 * - 링크: `[[page:<id>]]`(그 문서의 지금 제목을 보임) · `[[page:<id>|보이는 글]]` · 옛 `[[제목]]` · `[[제목|글]]`
 * - 각주: `[^n]`
 * - 서식: `**굵게**` `*기울임*` `~~취소선~~` `||스포일러||` — 짝이 없는 기호는 그냥 글
 *
 * [parse]는 원문 위치(srcStart..srcEnd)를 잃지 않는 조각 목록을 돌려준다. 편집 화면은 이것으로
 * 기호를 숨기고 커서 위치를 옮긴다(링크 · 각주는 한 덩어리).
 */
object WikiText {

    enum class Mark(val token: String) { Bold("**"), Italic("*"), Strike("~~"), Spoiler("||") }

    sealed interface Ref {
        data class ById(val id: String) : Ref
        data class ByTitle(val title: String) : Ref
    }

    sealed interface Seg {
        val srcStart: Int
        val srcEnd: Int

        /** 보이는 글(원문 그대로). */
        data class Plain(override val srcStart: Int, override val srcEnd: Int, val text: String, val marks: Set<Mark>) : Seg

        /** 숨기는 서식 기호. */
        data class Hidden(override val srcStart: Int, override val srcEnd: Int, val mark: Mark) : Seg

        /** 문서 링크 한 덩어리. [label]이 없으면 대상 문서의 지금 제목(옛 제목 링크면 그 제목)을 보인다. */
        data class Link(override val srcStart: Int, override val srcEnd: Int, val ref: Ref, val label: String?, val marks: Set<Mark>) : Seg

        /** 각주 표시 한 덩어리. */
        data class Note(override val srcStart: Int, override val srcEnd: Int, val id: String, val marks: Set<Mark>) : Seg
    }

    private val Atom = Regex("""\[\[([^\[\]\n]+?)]]|\[\^([^\]\s]+)]""")
    private const val PagePrefix = "page:"

    fun parse(text: String): List<Seg> {
        // 1) 링크 · 각주 덩어리
        val atoms = Atom.findAll(text).toList()
        // 2) 덩어리 밖의 서식 기호 후보
        data class Cand(val mark: Mark, val pos: Int)
        val cands = mutableListOf<Cand>()
        var ai = 0
        var i = 0
        while (i < text.length) {
            if (ai < atoms.size && i >= atoms[ai].range.first) {
                i = atoms[ai].range.last + 1
                ai++
                continue
            }
            val m = when {
                text.startsWith("**", i) -> Mark.Bold
                text.startsWith("~~", i) -> Mark.Strike
                text.startsWith("||", i) -> Mark.Spoiler
                text[i] == '*' -> Mark.Italic
                else -> null
            }
            if (m != null) {
                // 덩어리를 가로지르지 않게
                val end = i + m.token.length
                if (ai < atoms.size && end > atoms[ai].range.first) { i++; continue }
                cands += Cand(m, i)
                i = end
            } else i++
        }
        // 3) 같은 종류끼리 짝짓기(여는 것 → 닫는 것). 남은 여는 기호는 그냥 글.
        val open = HashMap<Mark, Int>()
        val pairs = mutableListOf<Pair<Cand, Cand>>()
        for ((idx, c) in cands.withIndex()) {
            val o = open[c.mark]
            if (o == null) open[c.mark] = idx else {
                // 빈 짝(`****`)은 서식으로 보지 않는다.
                if (cands[o].pos + c.mark.token.length < c.pos) pairs += cands[o] to c
                open.remove(c.mark)
            }
        }
        // 4) 경계 목록: 숨길 범위 + 서식이 켜지고 꺼지는 자리
        val hidden = pairs.flatMap { (a, b) ->
            listOf(Triple(a.pos, a.pos + a.mark.token.length, a.mark), Triple(b.pos, b.pos + b.mark.token.length, b.mark))
        }.sortedBy { it.first }
        val markRanges = pairs.map { (a, b) -> Triple(a.pos + a.mark.token.length, b.pos, a.mark) }
        fun marksAt(pos: Int): Set<Mark> = markRanges.filter { pos >= it.first && pos < it.second }.map { it.third }.toSet()

        val cuts = sortedSetOf(0, text.length)
        hidden.forEach { cuts += it.first; cuts += it.second }
        atoms.forEach { cuts += it.range.first; cuts += it.range.last + 1 }
        markRanges.forEach { cuts += it.first; cuts += it.second }

        val out = mutableListOf<Seg>()
        val points = cuts.toList()
        var k = 0
        while (k < points.size - 1) {
            val s = points[k]
            val h = hidden.firstOrNull { it.first == s }
            val atom = atoms.firstOrNull { it.range.first == s }
            when {
                h != null -> {
                    out += Seg.Hidden(h.first, h.second, h.third)
                    while (k < points.size - 1 && points[k] < h.second) k++
                }
                atom != null -> {
                    val e = atom.range.last + 1
                    val marks = marksAt(s)
                    val link = atom.groupValues[1]
                    out += if (link.isNotEmpty()) linkSeg(s, e, link, marks) else Seg.Note(s, e, atom.groupValues[2], marks)
                    while (k < points.size - 1 && points[k] < e) k++
                }
                else -> {
                    val e = points[k + 1]
                    if (e > s) out += Seg.Plain(s, e, text.substring(s, e), marksAt(s))
                    k++
                }
            }
        }
        return merge(out)
    }

    private fun linkSeg(s: Int, e: Int, inner: String, marks: Set<Mark>): Seg.Link {
        val bar = inner.indexOf('|')
        val head = (if (bar >= 0) inner.substring(0, bar) else inner).trim()
        val label = if (bar >= 0) inner.substring(bar + 1).trim().ifEmpty { null } else null
        val ref = if (head.startsWith(PagePrefix)) Ref.ById(head.removePrefix(PagePrefix).trim()) else Ref.ByTitle(head)
        return Seg.Link(s, e, ref, label, marks)
    }

    /** 붙은 같은 서식의 그냥 글을 하나로. */
    private fun merge(segs: List<Seg>): List<Seg> {
        val out = mutableListOf<Seg>()
        for (s in segs) {
            val last = out.lastOrNull()
            if (s is Seg.Plain && last is Seg.Plain && last.marks == s.marks && last.srcEnd == s.srcStart) {
                out[out.size - 1] = Seg.Plain(last.srcStart, s.srcEnd, last.text + s.text, s.marks)
            } else out += s
        }
        return out
    }

    // ── 만들기 ──────────────────────────────────────────

    fun linkToken(id: String, label: String? = null): String =
        if (label.isNullOrBlank()) "[[$PagePrefix$id]]" else "[[$PagePrefix$id|${label.replace("]]", "] ]").replace("\n", " ")}]]"

    fun noteToken(id: String) = "[^$id]"

    /** [start, end) 범위가 이 서식 안에 다 들어 있는지(선택 메뉴에서 켜진 것 = 보라). */
    fun hasMark(text: String, start: Int, end: Int, mark: Mark): Boolean {
        val (a, b) = minOf(start, end) to maxOf(start, end)
        val segs = parse(text).filter { it !is Seg.Hidden && it.srcEnd > a && it.srcStart < (if (b == a) a + 1 else b) }
        if (segs.isEmpty()) return false
        return segs.all { marksOf(it).contains(mark) }
    }

    private fun marksOf(s: Seg): Set<Mark> = when (s) {
        is Seg.Plain -> s.marks
        is Seg.Link -> s.marks
        is Seg.Note -> s.marks
        is Seg.Hidden -> emptySet()
    }

    /**
     * 선택 범위에만 서식을 켜거나 끈다. 고른 글이 모두 그 서식이면 끄고, 하나라도 아니면 모두 켠다.
     * 걸쳐 있던 짝은 고른 데의 밖에서 다시 여닫으므로 고르지 않은 글의 서식은 그대로다. 링크 · 각주는 한 덩어리로 본다.
     * 글에 짝 잃은 기호가 있어 그대로 되지 않으면 손대지 않는다.
     * 돌려주는 것: 새 글과 새 선택 범위(원문 위치).
     */
    fun toggleMark(text: String, start: Int, end: Int, mark: Mark): Triple<String, Int, Int> {
        val a = minOf(start, end).coerceIn(0, text.length)
        val b = maxOf(start, end).coerceIn(0, text.length)
        val same = Triple(text, a, b)
        if (a == b) return same
        val on = !hasMark(text, a, b, mark)
        val out = StringBuilder()
        val want = ArrayList<Pair<Char, Set<Mark>>>()
        var from = -1
        var to = -1
        // 마지막 글의 끝: 닫는 기호는 여기에, 그 뒤에 따라온 다른 서식의 기호보다 앞에 둔다.
        var tail = 0
        var open = false
        fun put(s: Int, e: Int, marks: Set<Mark>, picked: Boolean) {
            if (s >= e) return
            val next = if (!picked) marks else if (on) marks + mark else marks - mark
            if (open && mark !in next) { out.insert(tail, mark.token); open = false }
            else if (!open && mark in next) { out.append(mark.token); open = true }
            if (picked && from < 0) from = out.length
            out.append(text, s, e)
            tail = out.length
            if (picked) to = tail
            for (i in s until e) want += text[i] to next
        }
        for (g in parse(text)) when {
            g is Seg.Hidden -> if (g.mark != mark) out.append(text, g.srcStart, g.srcEnd)
            g is Seg.Plain -> {
                val x = a.coerceIn(g.srcStart, g.srcEnd)
                val y = b.coerceIn(x, g.srcEnd)
                put(g.srcStart, x, g.marks, false)
                put(x, y, g.marks, true)
                put(y, g.srcEnd, g.marks, false)
            }
            else -> put(g.srcStart, g.srcEnd, marksOf(g), g.srcEnd > a && g.srcStart < b)
        }
        if (open) out.insert(tail, mark.token)
        if (from < 0) return same
        val next = out.toString()
        val got = parse(next).filter { it !is Seg.Hidden }.flatMap { g -> val m = marksOf(g); next.substring(g.srcStart, g.srcEnd).map { it to m } }
        return if (got == want) Triple(next, from, to) else same
    }

    // ── 편집 다듬기 ─────────────────────────────────────

    /**
     * [old]의 [start, end)가 바뀌어 [new]가 되었다고 볼 수 있는 길들. 이웃 링크는 `[[page:`로 똑같이 시작하므로 글만 견주면
     * 어디가 바뀌었는지 하나로 정해지지 않는다 → 고른 데([from]–[to]) · 바꾼 뒤의 커서([cursor]) 앞 · 앞뒤의 같은 글 차례로 본다. 모르면 -1.
     */
    private fun ways(old: String, new: String, from: Int, to: Int, cursor: Int): List<IntRange> {
        val most = minOf(old.length, new.length)
        fun head(q: Int): Int { var a = 0; while (a < most - q && old[a] == new[a]) a++; return a }
        val out = ArrayList<IntRange>(3)
        if (from in 0 until to && to <= old.length) {
            val q = old.length - to
            if (from + q <= new.length && old.regionMatches(0, new, 0, from) && old.regionMatches(to, new, new.length - q, q)) out += from until to
        }
        if (cursor in 0..new.length) {
            val q = new.length - cursor
            if (q <= most && old.regionMatches(old.length - q, new, cursor, q)) out += head(q) until old.length - q
        }
        val a = head(0)
        var q = 0
        while (q < most - a && old[old.length - 1 - q] == new[new.length - 1 - q]) q++
        out += a until old.length - q
        return out
    }

    /** 바뀐 자리: [old]의 앞에서 그대로 남은 길이와 뒤에서 그대로 남은 길이. 인자는 [normalizeEdit]와 같다. */
    fun changed(old: String, new: String, from: Int = -1, to: Int = -1, cursor: Int = -1): Pair<Int, Int> =
        ways(old, new, from, to, cursor).first().let { it.first to old.length - it.last - 1 }

    /**
     * 글쇠판으로 바꾼 글([old] → [new])이 링크 · 각주 덩어리나 서식 기호를 반만 지웠으면 다듬는다.
     * - 덩어리를 반만 지웠으면 덩어리 전체를 지운다(`]]` 하나만 지워져 기호가 드러나지 않게).
     * - 서식 짝 중 하나만 지웠거나 짝 사이의 글이 모두 지워졌으면 남은 기호도 지운다.
     * 덩어리 · 기호에 닿지 않은 바꿈(보통 글자 · 한글 조합)은 null — 손대지 않는다.
     * [from]–[to] = 바꾸기 전에 고른 데, [cursor] = 바꾼 뒤의 커서. 나란한 링크에서 어느 것을 지웠는지는 이것이 있어야 안다.
     * 돌려주는 것: 다듬은 글과 커서(원문 위치).
     */
    fun normalizeEdit(old: String, new: String, from: Int = -1, to: Int = -1, cursor: Int = -1): Pair<String, Int>? {
        val segs = parse(old)
        if (segs.all { it is Seg.Plain }) return null
        val fixed = ways(old, new, from, to, cursor).map { w -> mend(old, segs, w.first, w.last + 1, new.substring(w.first, new.length - (old.length - w.last - 1))) }
        // 아무것도 가르지 않고 설명되는 길이 있으면 바뀐 글은 그대로 온전하다.
        return if (fixed.any { it.first == new }) null else fixed.first()
    }

    /** [old]의 [a, b)를 [typed]로 바꾸되 반만 걸친 덩어리와 짝 잃은 기호를 함께 지운다. */
    private fun mend(old: String, segs: List<Seg>, a: Int, b: Int, typed: String): Pair<String, Int> {
        // 넣기만 했으면 잃은 것이 없다.
        if (a >= b) return old.replaceRange(a, a, typed) to a + typed.length
        // 덩어리 · 기호는 서로 겹치지 않으므로 양 끝에 걸친 것만 통째로 넣으면 된다.
        val atoms = segs.filter { it !is Seg.Plain && it.srcStart < b && it.srcEnd > a }
        val a2 = minOf(a, atoms.minOfOrNull { it.srcStart } ?: a)
        val b2 = maxOf(b, atoms.maxOfOrNull { it.srcEnd } ?: b)
        val gone = BooleanArray(old.length) { it in a2 until b2 }
        fun drop(s: Seg) = gone.fill(true, s.srcStart, s.srcEnd)
        val hidden = segs.filterIsInstance<Seg.Hidden>()
        val pairs = Mark.entries.flatMap { m -> hidden.filter { it.mark == m }.chunked(2).filter { it.size == 2 } }
        for ((o, c) in pairs) if (gone[o.srcStart] != gone[c.srcStart]) { drop(o); drop(c) }
        // 빈 짝(`****`)은 기호가 글에 드러난다. 안쪽 짝이 사라지면 바깥 짝도 빌 수 있다.
        var more = typed.isEmpty()
        while (more) {
            more = false
            for ((o, c) in pairs) if (!gone[o.srcStart] && c.srcStart > o.srcEnd && (o.srcEnd until c.srcStart).all { gone[it] }) { drop(o); drop(c); more = true }
        }
        val head = buildString { for (i in 0 until a2) if (!gone[i]) append(old[i]) } + typed
        return head + buildString { for (i in b2 until old.length) if (!gone[i]) append(old[i]) } to head.length
    }

    // ── 읽기 ────────────────────────────────────────────

    /** 기호를 뺀 글(찾기 · 미리보기). [titleOf]는 id 링크가 보일 제목. */
    fun plain(text: String, titleOf: (String) -> String? = { null }): String {
        // 대부분의 글에는 기호가 없다 — 큰 작품을 찾거나 셀 때 조각내지 않고 지나간다.
        if (text.none { it == '[' || it == '*' || it == '~' || it == '|' }) return text
        return buildString {
            for (s in parse(text)) when (s) {
                is Seg.Plain -> append(s.text)
                is Seg.Hidden -> Unit
                is Seg.Link -> append(s.label ?: when (val r = s.ref) { is Ref.ById -> titleOf(r.id) ?: ""; is Ref.ByTitle -> r.title })
                is Seg.Note -> Unit
            }
        }
    }

    /** 이 글이 가리키는 문서 id들(id 링크만). */
    fun linkedIds(text: String): List<String> =
        parse(text).filterIsInstance<Seg.Link>().mapNotNull { (it.ref as? Ref.ById)?.id }

    /** 이 글에 쓰인 각주 id들. */
    fun noteIds(text: String): List<String> = parse(text).filterIsInstance<Seg.Note>().map { it.id }

    /**
     * 옛 제목 링크 → id 링크. 같은 제목 문서가 없으면 그대로 둔다(글을 버리지 않는다).
     * `[[제목]]` → `[[page:id]]`, `[[제목|글]]` → `[[page:id|글]]`.
     */
    fun linkTitlesToIds(text: String, pages: List<WikiPage>): String {
        // 거의 모든 문단에는 링크가 없다 — 페이지를 읽을 때마다 부르므로 풀어 보지 않고 돌아선다.
        if ("[[" !in text) return text
        val segs = parse(text).filterIsInstance<Seg.Link>().filter { it.ref is Ref.ByTitle }
        if (segs.isEmpty()) return text
        val sb = StringBuilder(text)
        for (s in segs.sortedByDescending { it.srcStart }) {
            val title = (s.ref as Ref.ByTitle).title
            val target = resolveTitle(title, pages) ?: continue
            sb.replace(s.srcStart, s.srcEnd, linkToken(target.id, s.label))
        }
        return sb.toString()
    }

    /**
     * 제목으로 문서 찾기. 같은 제목이 여럿이면 보관하지 않은 문서 → 최근에 고친 문서 순. 대소문자는 가리지 않는다.
     */
    fun resolveTitle(title: String, pages: List<WikiPage>): WikiPage? {
        val t = title.trim()
        if (t.isEmpty()) return null
        return pages.filter { it.title.equals(t, ignoreCase = true) }
            .sortedWith(compareBy<WikiPage> { it.archived }.thenByDescending { it.updatedAt })
            .firstOrNull()
    }
}
