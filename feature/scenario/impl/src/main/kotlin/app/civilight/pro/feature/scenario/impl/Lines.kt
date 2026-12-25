package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Immutable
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

/** 편집을 끝낼 때 저장할 블록. 비웠거나 바뀐 것이 없으면 null — 원래 글을 지킨다. */
internal fun edited(from: Block, text: String, speaker: String?): Block? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val next = from.copy(text = t, speaker = if (from.type == BlockType.Dialogue) speaker else from.speaker)
    return next.takeIf { it != from }
}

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
