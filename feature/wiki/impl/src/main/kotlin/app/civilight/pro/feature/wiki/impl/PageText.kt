package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.format.WikiText.Seg
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/*
 * 블록의 글을 나누고 합치는 규칙과 각주의 번호. 화면과 상관없는 셈이라 시험으로 지킨다.
 */

/**
 * 글을 [at](원문 위치)에서 둘로 나눈다. 굵게 같은 서식이 걸쳐 있으면 앞에서 닫고 뒤에서 다시 연다 —
 * 그냥 자르면 짝 잃은 기호가 글에 드러난다. 링크 · 각주 한 덩어리의 안쪽이면 그 뒤에서 나눈다.
 */
internal fun splitText(text: String, at: Int): Pair<String, String> {
    var cut = at.coerceIn(0, text.length)
    val segs = WikiText.parse(text)
    val hidden = segs.filterIsInstance<Seg.Hidden>()
    // 여는 기호(짝의 첫째)와 닫는 기호.
    val pairs = Mark.entries.flatMap { m -> hidden.filter { it.mark == m }.chunked(2).filter { it.size == 2 } }
    segs.firstOrNull { it !is Seg.Plain && cut > it.srcStart && cut < it.srcEnd }?.let { cut = if (it is Seg.Hidden && pairs.any { p -> p[0] === it }) it.srcStart else it.srcEnd }
    // 여는 기호 바로 뒤면 그 앞에서, 닫는 기호 바로 앞이면 그 뒤에서: 빈 짝(`****`)을 만들지 않는다.
    var moved = true
    while (moved) {
        moved = false
        pairs.firstOrNull { it[0].srcEnd == cut }?.let { cut = it[0].srcStart; moved = true }
        if (!moved) pairs.firstOrNull { it[1].srcStart == cut }?.let { cut = it[1].srcEnd; moved = true }
    }
    val across = pairs.filter { it[0].srcEnd <= cut && it[1].srcStart >= cut }.sortedBy { it[0].srcStart }
    return Pair(
        text.substring(0, cut) + across.reversed().joinToString("") { it[0].mark.token },
        across.joinToString("") { it[0].mark.token } + text.substring(cut),
    )
}

/** 줄바꿈으로 나눈 글. [at] = 마지막 줄에서 커서가 설 자리. */
internal class Broken(val lines: List<String>, val at: Int)

/**
 * 글쇠판이나 붙여넣기로 줄바꿈이 들어온 글을 줄마다 나눈다. 줄바꿈이 새로 들어오지 않았으면 null.
 * 붙여 넣은 글의 빈 줄은 블록 사이의 틈이므로 뺀다. [from]–[to] = 고른 데, [cursor] = 바꾼 뒤의 커서([WikiText.normalizeEdit]와 같다).
 */
internal fun splitLines(old: String, new: String, from: Int = -1, to: Int = -1, cursor: Int = -1): Broken? {
    if ('\n' !in new) return null
    val (p, q) = WikiText.changed(old, new, from, to, cursor)
    val added = new.substring(p, new.length - q)
    if ('\n' !in added) return null
    val lines = added.replace("\r", "").split('\n')
    // 고른 글을 덮어쓰며 서식의 한쪽 기호만 지웠으면 나머지 짝도 지운다.
    val rest = new.substring(0, p) + new.substring(new.length - q)
    val (kept, at) = WikiText.normalizeEdit(old, rest, p, old.length - q, p) ?: (rest to p)
    val (head, tail) = splitText(kept, at)
    return Broken(listOf(head + lines.first()) + lines.subList(1, lines.size - 1).filter { it.isNotBlank() } + (lines.last() + tail), lines.last().length)
}

/** 두 글을 잇는다. 맞닿은 같은 서식은 하나로 잇는다(`**가**` + `**나**` → `**가나**`). 돌려주는 것: 이은 글과 이은 자리(커서). */
internal fun joinText(a: String, b: String): Pair<String, Int> {
    val end = WikiText.parse(a).takeLastWhile { it is Seg.Hidden }.map { it as Seg.Hidden }
    val start = WikiText.parse(b).takeWhile { it is Seg.Hidden }.map { it as Seg.Hidden }
    val both = end.map { it.mark }.toSet() intersect start.map { it.mark }.toSet()
    if (both.isEmpty()) return a + b to a.length
    val head = a.substring(0, end.first().srcStart) + end.filter { it.mark !in both }.joinToString("") { it.mark.token }
    return head + start.filter { it.mark !in both }.joinToString("") { it.mark.token } + b.substring(start.last().srcEnd) to head.length
}

// ── 블록 ──

internal fun textBlock(text: String = "", type: String = PageBlock.Paragraph) = PageBlock(Ids.pageBlock(), type, text)

/** 줄 머리의 기호. 노션 · 마크다운과 같다: `#` 섹션 제목, `##` 소제목, `>` 인용. */
private val HeadMarks = listOf("# " to PageBlock.Section, "## " to PageBlock.Subsection, "> " to PageBlock.Quote)

/** 방금 빈칸을 쳐서([old] → [now], 커서 [at]) 줄 머리의 기호가 완성되었으면 바꿀 종류와 남을 글. 붙여 넣은 글은 바꾸지 않는다. */
internal fun headMark(old: String, now: String, at: Int): Pair<String, String>? {
    val (mark, type) = HeadMarks.firstOrNull { now.startsWith(it.first) } ?: return null
    if (at != mark.length || old != now.removeRange(at - 1, at)) return null
    return type to now.substring(at)
}

/** 글을 쓰고 서로 바꿀 수 있는 블록인지(이미지 · 관계도 · 색상 · 링크는 바꾸면 내용을 잃는다). */
internal val PageBlock.isText: Boolean get() = shownType in PageBlock.TextTypes

/** 빈 블록에서 지우기를 누르면 함께 사라질 것이 없는지. */
internal val PageBlock.isBare: Boolean get() = isText && text.isEmpty() && title.isNullOrBlank() && source.isNullOrBlank()

/** Enter로 나눈 결과: 블록들과 커서가 갈 블록. */
internal class Cut(val blocks: List<PageBlock>, val focus: String, val at: Int)

/**
 * [id] 블록에 [lines]를 나눠 담는다. 첫 줄은 그 블록에, 나머지는 새 텍스트 블록으로 아래에.
 * 비어 있는 제목 · 인용 · 콜아웃에서 Enter를 누르면 새 블록 대신 텍스트로 돌아간다.
 */
internal fun cutBlock(blocks: List<PageBlock>, id: String, broken: Broken): Cut? {
    val lines = broken.lines
    val i = blocks.indexOfFirst { it.id == id }
    if (i < 0 || lines.size < 2) return null
    val b = blocks[i]
    if (b.shownType != PageBlock.Paragraph && b.isBare && lines.all { it.isEmpty() })
        return Cut(blocks.toMutableList().also { it[i] = b.copy(type = PageBlock.Paragraph, kind = null, title = null, source = null) }, id, 0)
    val more = lines.drop(1).map { textBlock(it) }
    // 줄 맨 앞에서 Enter: 글은 아래로 내려가고 위에 빈 줄이 생긴다. 제목이면 종류도 글을 따라 내려간다.
    if (lines.size == 2 && lines[0].isEmpty() && lines[1].isNotEmpty() && b.shownType != PageBlock.Paragraph)
        return Cut(blocks.toMutableList().apply { set(i, b.copy(text = lines[1])); add(i, textBlock()) }, id, broken.at)
    return Cut(blocks.toMutableList().apply { set(i, b.copy(text = lines[0])); addAll(i + 1, more) }, more.last().id, broken.at)
}

/**
 * [id] 블록의 맨 앞에서 지우기: 앞의 글 블록과 합친다. 앞이 이미지 같은 것이면 빈 블록만 사라진다.
 * 합칠 것이 없으면 null.
 */
internal fun joinUp(blocks: List<PageBlock>, id: String): Cut? {
    val i = blocks.indexOfFirst { it.id == id }
    if (i <= 0) return null
    val b = blocks[i]
    if (!b.isText || !b.title.isNullOrBlank() || !b.source.isNullOrBlank()) return null
    val up = blocks[i - 1]
    if (up.isText) {
        val (text, at) = joinText(up.text, b.text)
        return Cut(blocks.toMutableList().apply { set(i - 1, up.copy(text = text)); removeAt(i) }, up.id, at)
    }
    if (!b.isBare) return null
    val to = blocks.subList(0, i).lastOrNull { it.isText } ?: blocks.getOrNull(i + 1)?.takeIf { it.isText } ?: return null
    return Cut(blocks.toMutableList().apply { removeAt(i) }, to.id, if (blocks.indexOf(to) < i) to.text.length else 0)
}

/** 한 칸 옮긴 목록. 못 옮기면 null. */
internal fun stepBlock(blocks: List<PageBlock>, id: String, by: Int): List<PageBlock>? {
    val i = blocks.indexOfFirst { it.id == id }
    val to = i + by
    return if (i < 0 || to !in blocks.indices) null else blocks.moved(i, to)
}

/** 칸의 글이 밖에서 [old] → [new]로 바뀌었을 때 커서가 설 자리: 바뀐 데의 뒤에 있었으면 뒤의 글을, 앞에 있었으면 앞의 글을 따른다. */
internal fun followCursor(old: String, new: String, at: Int): Int {
    val most = minOf(old.length, new.length)
    var p = 0
    while (p < most && old[p] == new[p]) p++
    var q = 0
    while (q < most - p && old[old.length - 1 - q] == new[new.length - 1 - q]) q++
    return when {
        at >= old.length - q -> at + new.length - old.length
        at <= p -> at
        else -> new.length - q
    }.coerceIn(0, new.length)
}

/**
 * 되돌려서 커서가 있던 [id] 블록이 사라졌을 때 커서가 갈 자리: 그 위에서 가장 가까운 남은 글 블록, 없으면 첫 글 블록.
 * 나눈 것을 되돌렸으면 나누었던 그 자리에 선다.
 */
internal fun afterUndo(was: List<PageBlock>, now: List<PageBlock>, id: String): Pair<String, Int>? {
    if (now.any { it.id == id }) return null
    val by = now.filter { it.isText }.associateBy { it.id }
    val up = was.take(was.indexOfFirst { it.id == id }.coerceAtLeast(0)).lastOrNull { it.id in by }
    if (up == null) return now.firstOrNull { it.isText }?.let { it.id to 0 }
    return up.id to up.text.commonPrefixWith(by.getValue(up.id).text).length
}

/** 아직 아무것도 적지 않은 페이지(새 페이지의 안내와 버튼을 보일 때). */
internal fun isUnwritten(p: WikiPage): Boolean =
    p.blocks.all { it.isBare && it.shownType == PageBlock.Paragraph } && p.footnotes.isEmpty() && p.relations.isEmpty()

// ── 두 곳에서 고친 글 ──

/**
 * 저장이 막힌 사이에 저장소의 글([theirs])도 바뀌었을 때 하나로. [base] = 둘이 갈라지기 전, [mine] = 화면의 글.
 * 저장소의 것을 그대로 두고 내 것을 더한다: 내가 고치거나 새로 쓴 블록은 저장소가 건드리지 않았으면 그 자리에,
 * 저장소도 고치거나 지웠으면 그 아래에 새 블록으로. 그래서 블록과 각주에 적은 글은 어느 쪽도 사라지지 않는다.
 * 저장소의 본문이 그대로면 본문은 내 것 그대로다(지우고 옮긴 것까지). 둘 다 바꾼 한 줄짜리(제목 · 한 줄 설명 · 때)는 저장소의 것이([latest]면 방금 고친 내 것이) 남고, 본문을 둘 다 바꿨으면 내가 지우거나 비우거나 옮긴 것은 옮겨 적지 않는다.
 */
internal fun mergePage(base: WikiPage, mine: WikiPage, theirs: WikiPage, latest: Boolean = false): WikiPage {
    fun <T> pick(of: (WikiPage) -> T): T = if (of(theirs) == of(base) || latest && of(mine) != of(base)) of(mine) else of(theirs)
    val was = base.blocks.associateBy { it.id }
    val out = theirs.blocks.toMutableList()
    var above: String? = null
    if (theirs.blocks != base.blocks) for (b in mine.blocks) {
        val i = out.indexOfFirst { it.id == b.id }
        if (b == was[b.id] || out.getOrNull(i) == b || (b.isBare && b.isText)) { if (i >= 0) above = b.id; continue }
        if (i >= 0 && out[i] == was[b.id]) { out[i] = b; above = b.id; continue }
        val new = if (i >= 0) b.copy(id = Ids.pageBlock()) else b
        val at = if (i >= 0) i else out.indexOfFirst { it.id == above }
        out.add(if (at >= 0) at + 1 else if (above == null && b.id == mine.blocks.first().id) 0 else out.size, new)
        above = new.id
    }
    val notes = if (theirs.footnotes == base.footnotes) mine.footnotes else theirs.footnotes.map { t ->
        val m = mine.footnotes.firstOrNull { it.id == t.id }
        val old = base.footnotes.firstOrNull { it.id == t.id }
        if (m == null || m == old || m == t || m.body.isBlank()) t else if (t == old || t.body.isBlank()) m else t.copy(body = t.body + "\n" + m.body)
    } + mine.footnotes.filter { m -> m !in base.footnotes && theirs.footnotes.none { it.id == m.id } }
    val box = pick { it.infobox }.let { l -> if (theirs.infobox == base.infobox) l else l + (mine.infobox + theirs.infobox).filter { it !in base.infobox && it !in l && it.value.isNotBlank() } }
    val ties = pick { it.relations }.let { l -> l + (mine.relations + theirs.relations).filter { it !in base.relations && it !in l } }
    return theirs.copy(
        kind = pick { it.kind }, title = pick { it.title }, subtitle = pick { it.subtitle }, affiliation = pick { it.affiliation }, infobox = box, blocks = if (theirs.blocks == base.blocks) mine.blocks else out, footnotes = notes,
        relations = ties, archived = pick { it.archived }, portrait = pick { it.portrait }, locked = pick { it.locked }, favorite = pick { it.favorite },
        time = pick { it.time }, accent = pick { it.accent },
    )
}

// ── 각주 ──

private val NoteToken = Regex("""\[\^([^\]\s]+)]""")

private fun PageBlock.notes(): Sequence<String> = sequenceOf(title, text, source).filterNotNull().filter { "[^" in it }.flatMap { NoteToken.findAll(it) }.map { it.groupValues[1] }

/** 각주 id → 보이는 번호. 글에 나오는 차례대로 1부터. 글에 없는 각주에는 번호가 없다. */
internal fun noteNumbers(blocks: List<PageBlock>): Map<String, Int> {
    val out = LinkedHashMap<String, Int>()
    for (b in blocks) for (id in b.notes()) if (id !in out) out[id] = out.size + 1
    return out
}

/** 각주 [id]의 번호가 처음 나오는 칸의 이름(블록 id · 「id:title」 · 「id:source」). */
internal fun firstNoteField(blocks: List<PageBlock>, id: String): String? {
    val token = WikiText.noteToken(id)
    // [noteNumbers]와 같은 차례로 본다.
    for (b in blocks) for ((text, tail) in listOf(b.title to ":title", b.text to "", b.source to ":source")) if (text != null && token in text) return b.id + tail
    return null
}

/** 커서 [at]에서 각주 번호를 넣을 자리: 바로 앞의 빈칸을 건너뛰어 앞 글자에 붙인다. 줄의 맨 앞이거나 앞이 빈칸뿐이면 커서 자리 그대로. */
internal fun noteSpot(text: String, at: Int): Int {
    var i = at.coerceIn(0, text.length)
    while (i > 0 && text[i - 1].isWhitespace() && text[i - 1] != '\n') i--
    return if (i == 0 || text[i - 1] == '\n') at.coerceIn(0, text.length) else i
}

/**
 * 글이 [was]에서 [now]로 바뀐 뒤의 각주: 새로 나온 번호에는 빈 각주를 만들고, 번호가 사라진 빈 각주는 함께 지운다.
 * 내용이 있는 각주는 번호가 사라져도 남는다.
 */
internal fun followNotes(was: WikiPage, now: WikiPage): WikiPage {
    if (was.blocks === now.blocks || was.blocks == now.blocks) return now
    val before = was.blocks.flatMapTo(HashSet()) { it.notes() }
    val after = now.blocks.flatMapTo(LinkedHashSet()) { it.notes() }
    if (before == after) return now
    val have = now.footnotes.mapTo(HashSet()) { it.id }
    val kept = now.footnotes.filterNot { it.body.isBlank() && it.id in before && it.id !in after }
    val made = after.filter { it !in before && it !in have }.map { Footnote(it, "") }
    return if (kept.size == now.footnotes.size && made.isEmpty()) now else now.copy(footnotes = kept + made)
}

/**
 * 고른 글을 페이지 링크로: 보이는 글은 이름표로 남는다(서식 기호와 대괄호는 뺀다). 고른 글이 [title]과 같으면 이름표를 붙이지 않아
 * 제목이 바뀔 때 함께 바뀐다. 고른 글에 든 각주 번호는 링크 바로 뒤로 옮긴다.
 */
internal fun linkOver(picked: String, id: String, title: String, name: (String) -> String?): String {
    val label = WikiPlain(picked, name).filterNot { it == '[' || it == ']' }.replace('\n', ' ').trim()
    return WikiText.linkToken(id, label.takeIf { it.isNotEmpty() && it != title.trim() }) + WikiText.parse(picked).filterIsInstance<Seg.Note>().joinToString("") { picked.substring(it.srcStart, it.srcEnd) }
}

/** 원문의 [a]..[b]를 떼어 낸 글. 서식 짝이 걸쳐 있으면 그 안에서도 짝을 맞춘다. */
internal fun cutOut(text: String, a: Int, b: Int): String = splitText(splitText(text, b).first, a).second

/** 각주를 지운다: 내용과 글 속의 번호 모두. */
internal fun dropNote(p: WikiPage, id: String): WikiPage {
    val token = WikiText.noteToken(id)
    fun String.cut() = replace(token, "")
    return p.copy(
        footnotes = p.footnotes.filter { it.id != id },
        blocks = p.blocks.map { b -> if (b.notes().none { it == id }) b else b.copy(text = b.text.cut(), title = b.title?.cut(), source = b.source?.cut()) },
    )
}

/** `[[`를 치고 이름을 적는 중인지: 여는 자리와 지금까지 적은 이름. */
internal class Asking(val start: Int, val end: Int, val query: String)

internal fun askingAt(text: String, cursor: Int): Asking? {
    if (cursor < 2) return null
    val open = text.lastIndexOf("[[", cursor - 1)
    if (open < 0 || cursor - open < 2) return null
    val q = text.substring(open + 2, cursor)
    return if ("]]" in q || '\n' in q || "[[" in q || q.length > 40) null else Asking(open, cursor, q)
}
