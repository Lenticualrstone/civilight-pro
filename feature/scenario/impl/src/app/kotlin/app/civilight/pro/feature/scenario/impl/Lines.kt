package app.civilight.pro.feature.scenario.impl; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType

/*
 * 원고 화면의 셈. 그림도 저장소도 모른다(시험: LinesTest).
 */

internal fun BlockType.label(): String = when (this) {
    BlockType.Dialogue -> "대사"
    BlockType.Direction -> "지침"
    BlockType.Scene -> "장면"
}

/** 메뉴의 「…로 전환」이 가리키는 다음 종류. 거듭 누르면 셋을 한 바퀴 돈다. */
internal fun BlockType.next(): BlockType = when (this) {
    BlockType.Dialogue -> BlockType.Direction
    BlockType.Direction -> BlockType.Scene
    BlockType.Scene -> BlockType.Dialogue
}

/** 원고의 한 줄: 블록, 얼굴과 이름을 그릴지([head]), 위의 빈칸([gap], dp). */
@Immutable
internal data class Line(val block: Block, val head: Boolean, val gap: Int)

internal const val GapNear = 4
internal const val GapBlock = 16
internal const val GapScene = 36

/** 같은 화자의 대사가 이어지면 둘째부터 얼굴과 이름을 뺀다. */
internal fun linesOf(blocks: List<Block>): List<Line> {
    var prev: Block? = null
    return blocks.map { b ->
        val p = prev
        val near = p != null && b.type == BlockType.Dialogue && p.type == BlockType.Dialogue && p.speaker == b.speaker
        prev = b
        Line(b, head = b.type == BlockType.Dialogue && !near, gap = if (p == null) 0 else if (near) GapNear else if (b.type == BlockType.Scene) GapScene else GapBlock)
    }
}

/**
 * 끄는 동안의 차례. 얼굴을 넣고 빼는 것은 놓은 뒤에 한다 — 옮길 때마다 줄의 높이가 바뀌면 이웃이 흔들린다.
 * [order]가 지금 블록과 맞지 않으면(그 사이 지워짐 등) null.
 */
internal fun arranged(lines: List<Line>, order: List<String>): List<Line>? {
    if (order.size != lines.size) return null
    val byId = lines.associateBy { it.block.id }
    val out = order.mapNotNull { byId[it] }
    if (out.size != lines.size) return null
    return out.mapIndexed { i, l -> if (i == 0 && l.gap != 0) l.copy(gap = 0) else if (i > 0 && l.gap == 0) l.copy(gap = GapBlock) else l }
}

/** [id]를 [to]가 있는 자리로. 바뀐 것이 없으면 null. */
internal fun moved(order: List<String>, id: String, to: String): List<String>? {
    val i = order.indexOf(id)
    val j = order.indexOf(to)
    if (i < 0 || j < 0 || i == j) return null
    return order.toMutableList().apply { add(j, removeAt(i)) }
}

/** 보이는 글자 수(공백 포함, 링크는 보이는 이름으로). */
internal fun charsOf(blocks: List<Block>, titleOf: (String) -> String?): Int = blocks.sumOf { shownText(it.text, titleOf).length }

/** 원고에서 기호는 글 그대로 두고 페이지 링크만 이름으로 바꾼다. */
internal fun shownText(text: String, titleOf: (String) -> String?): String {
    if ("[[" !in text) return text
    return buildString { for (p in piecesOf(text)) append(p.shown(titleOf)) }
}

/** 글 조각: 그냥 글이거나 페이지 링크. */
internal data class Piece(val start: Int, val end: Int, val text: String, val link: WikiText.Seg.Link? = null) {
    fun shown(titleOf: (String) -> String?): String = when (val r = link?.ref) {
        null -> text
        is WikiText.Ref.ById -> link.label ?: titleOf(r.id)?.takeIf { it.isNotBlank() } ?: "없는 페이지"
        is WikiText.Ref.ByTitle -> link.label ?: r.title
    }
}

internal fun piecesOf(text: String): List<Piece> {
    if ("[[" !in text) return listOf(Piece(0, text.length, text))
    val out = ArrayList<Piece>()
    var at = 0
    for (l in WikiText.parse(text)) if (l is WikiText.Seg.Link) {
        if (l.srcStart > at) out += Piece(at, l.srcStart, text.substring(at, l.srcStart))
        out += Piece(l.srcStart, l.srcEnd, text.substring(l.srcStart, l.srcEnd), l)
        at = l.srcEnd
    }
    if (at < text.length) out += Piece(at, text.length, text.substring(at))
    return out
}

/**
 * 쥔 편집([text] · [speaker])을 저장소의 지금 블록([now])에 얹은 것. 필드마다 [base](편집을 시작하거나 마지막으로 저장했을 때의 블록)와 견주어
 * 내가 바꾼 것만 쓰고, 그 사이 다른 곳에서 바뀐 것은 덮지 않는다. 비웠거나 시작한 글로 돌려놓았으면 [origin](시작한 블록)의 글.
 * 글을 양쪽에서 고쳤으면 null — 부르는 쪽이 쥔 글을 따로 살린다.
 */
internal fun merged(origin: Block, base: Block, now: Block, text: String, speaker: String?): Block? {
    val t = text.trim()
    val put = when {
        t == base.text.trim() -> now.text
        t.isEmpty() || t == origin.text.trim() -> if (sameText(now.text, base.text)) origin.text else now.text
        sameText(now.text, base.text) || now.text.trim() == t -> t
        else -> return null
    }
    val mine = if (t.isEmpty()) origin.speaker else speaker
    val voiced = origin.type == BlockType.Dialogue && now.type == BlockType.Dialogue
    return now.copy(text = put, speaker = if (voiced && mine != base.speaker && now.speaker == base.speaker) mine else now.speaker)
}

/** 앞뒤 빈칸은 바뀐 것으로 치지 않는다 — 저장할 때 어차피 걷는다. */
internal fun sameText(a: String, b: String): Boolean = a.trim() == b.trim()

/** 글로 내보낼 때의 한 장. */
internal fun chapterText(title: String, blocks: List<Block>, titleOf: (String) -> String?): String = buildString {
    append(title)
    for (b in blocks) {
        append("\n\n")
        val t = shownText(b.text, titleOf)
        when (b.type) {
            BlockType.Dialogue -> { b.speaker?.let(titleOf)?.takeIf { it.isNotBlank() }?.let { append(it).append(": ") }; append(t) }
            BlockType.Direction -> append('(').append(t).append(')')
            BlockType.Scene -> append("# ").append(t)
        }
    }
}

/**
 * 글쇠판이 바꾼 글([old] → [new])이 링크를 반만 지웠으면 통째로 지운다(기호가 드러나지 않게). 손댈 것이 없으면 null.
 * 「~~」나 「*」는 원고에서 글이므로 보지 않는다. [picked] = 바꾸기 전에 고른 데, [cursor] = 바꾼 뒤의 커서.
 *
 * 글만 견주어서는 어디가 바뀌었는지 하나로 정해지지 않는다(이웃 링크도 `[[page:`로 똑같이 시작한다) →
 * 고른 데 · 커서의 앞 · 앞뒤의 같은 글 차례로 보고, 그 가운데 링크를 가르지 않고 설명되는 것이 있으면 손대지 않는다.
 */
internal fun mended(old: String, picked: TextRange, new: String, cursor: Int): Pair<String, Int>? {
    if ("[[" !in old) return null
    val most = minOf(old.length, new.length)
    /** 바꾼 뒤에도 그대로 남은 앞([a])과 뒤([q])의 길이. */
    val ways = ArrayList<Pair<Int, Int>>(3)
    fun same(a: Int, q: Int) = a >= 0 && q >= 0 && a + q <= most && new.startsWith(old.substring(0, a)) && new.endsWith(old.substring(old.length - q))
    fun head(q: Int): Int { var a = 0; while (a < most - q && old[a] == new[a]) a++; return a }
    if (!picked.collapsed) (picked.min to old.length - picked.max).let { (a, q) -> if (same(a, q)) ways += a to q }
    (new.length - cursor).let { q -> if (q in 0..most && same(0, q)) ways += head(q) to q }
    val a0 = head(0)
    var q0 = 0
    while (q0 < most - a0 && old[old.length - 1 - q0] == new[new.length - 1 - q0]) q0++
    ways += a0 to q0

    val links = piecesOf(old).filter { it.link != null }
    fun cut(way: Pair<Int, Int>): List<Piece> {
        val a = way.first; val b = old.length - way.second
        return if (a >= b) emptyList() else links.filter { it.start < b && it.end > a && (it.start < a || it.end > b) } // 넣기만 했으면 가른 것이 없다
    }
    if (ways.any { cut(it).isEmpty() }) return null
    val (a, q) = ways.first()
    val torn = cut(a to q)
    val from = minOf(a, torn.first().start)
    val typed = new.substring(a, new.length - q)
    return old.substring(0, from) + typed + old.substring(maxOf(old.length - q, torn.last().end)) to from + typed.length
}
