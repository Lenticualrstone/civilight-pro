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
     * 선택 범위에 서식을 켜거나 끈다. 이미 그 서식 안이면 그 짝의 기호를 지워 풀고, 아니면 앞뒤에 기호를 붙인다.
     * 돌려주는 것: 새 글과 새 선택 범위(원문 위치).
     */
    fun toggleMark(text: String, start: Int, end: Int, mark: Mark): Triple<String, Int, Int> {
        val a = minOf(start, end).coerceIn(0, text.length)
        val b = maxOf(start, end).coerceIn(0, text.length)
        if (hasMark(text, a, b, mark)) {
            // a를 품은 짝을 찾아 지운다.
            val segs = parse(text)
            val hidden = segs.filterIsInstance<Seg.Hidden>().filter { it.mark == mark }
            val opener = hidden.lastOrNull { it.srcEnd <= a } ?: return Triple(text, a, b)
            val closer = hidden.firstOrNull { it.srcStart >= maxOf(b, opener.srcEnd) } ?: return Triple(text, a, b)
            val t = mark.token.length
            val next = text.removeRange(closer.srcStart, closer.srcEnd).removeRange(opener.srcStart, opener.srcEnd)
            return Triple(next, a - t, b - t)
        }
        if (a == b) return Triple(text, a, b)
        val tok = mark.token
        val next = text.substring(0, a) + tok + text.substring(a, b) + tok + text.substring(b)
        return Triple(next, a + tok.length, b + tok.length)
    }

    // ── 편집 다듬기 ─────────────────────────────────────

    /**
     * 글쇠판으로 바꾼 글([old] → [new])이 링크 · 각주 덩어리나 서식 기호를 반만 지웠으면 다듬는다.
     * - 덩어리를 반만 지웠으면 덩어리 전체를 지운다(`]]` 하나만 지워져 기호가 드러나지 않게).
     * - 서식 짝 중 하나만 지웠으면 다른 하나도 지운다.
     * 덩어리 · 기호에 닿지 않은 바꿈(보통 글자 · 한글 조합)은 null — 손대지 않는다.
     * 돌려주는 것: 다듬은 글과 커서(원문 위치).
     */
    fun normalizeEdit(old: String, new: String): Pair<String, Int>? {
        var p = 0
        while (p < old.length && p < new.length && old[p] == new[p]) p++
        var q = 0
        while (q < old.length - p && q < new.length - p && old[old.length - 1 - q] == new[new.length - 1 - q]) q++
        val a = p
        val b = old.length - q
        if (a >= b) return null // 넣기만 함
        val inserted = new.substring(p, new.length - q)
        val segs = parse(old)
        var a2 = a
        var b2 = b
        // 덩어리 · 기호를 반만 지웠으면 통째로
        var grew = true
        while (grew) {
            grew = false
            for (sg in segs) {
                if (sg is Seg.Plain) continue
                val touches = sg.srcStart < b2 && sg.srcEnd > a2
                val inside = sg.srcStart >= a2 && sg.srcEnd <= b2
                if (touches && !inside) {
                    a2 = minOf(a2, sg.srcStart); b2 = maxOf(b2, sg.srcEnd); grew = true
                }
            }
        }
        // 짝 잃은 서식 기호
        val hidden = segs.filterIsInstance<Seg.Hidden>()
        val extra = mutableListOf<IntRange>()
        for (m in Mark.entries) {
            val hs = hidden.filter { it.mark == m }
            for (k in 0 until hs.size - 1 step 2) {
                val o = hs[k]
                val c = hs[k + 1]
                val oIn = o.srcStart >= a2 && o.srcEnd <= b2
                val cIn = c.srcStart >= a2 && c.srcEnd <= b2
                if (oIn && !cIn) extra += c.srcStart until c.srcEnd
                if (cIn && !oIn) extra += o.srcStart until o.srcEnd
            }
        }
        if (a2 == a && b2 == b && extra.isEmpty()) return null
        val sb = StringBuilder(old)
        // 뒤에서부터 지운다.
        val cuts = (extra.map { it.first to it.last + 1 } + (a2 to b2)).sortedByDescending { it.first }
        var cursor = a2 + inserted.length
        for ((x, y) in cuts) {
            if (x == a2 && y == b2) sb.replace(x, y, inserted)
            else {
                sb.delete(x, y)
                if (x < a2) cursor -= (y - x)
            }
        }
        return sb.toString() to cursor.coerceIn(0, sb.length)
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
