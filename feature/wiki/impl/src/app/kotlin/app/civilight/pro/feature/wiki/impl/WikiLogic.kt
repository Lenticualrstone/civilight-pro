package app.civilight.pro.feature.wiki.impl; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

// Compose와 상관없는 위키 규칙들. 화면 코드에서 떼어 두어 눈으로 확인하기 쉽게 한다.

/** 이 페이지를 가리키는 다른 페이지의 관계(역방향). */
internal data class IncomingRelation(val from: WikiPage, val label: String)

internal fun incomingRelations(pageId: String, pages: List<WikiPage>): List<IncomingRelation> =
    pages.filter { it.id != pageId }
        .flatMap { p -> p.relations.filter { it.to == pageId }.map { IncomingRelation(p, it.label) } }
        .sortedBy { it.from.title }

/** 다음 각주 id: 숫자 id 중 가장 큰 것 + 1. */
internal fun nextFootnoteId(page: WikiPage): String =
    (((page.footnotes.map { it.id } + noteNumbers(page.blocks).keys).mapNotNull { it.toIntOrNull() }.maxOrNull() ?: 0) + 1).toString()

/** 쉼표로 적은 태그 → 목록. */
internal fun parseTags(text: String): List<String> =
    text.split(',', '，', '、').map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }.distinct()

/** 목록 안에서 한 칸 옮긴다. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * 빈 텍스트 블록에 옅게 보일 안내(사건처럼 틀이 있는 종류): 바로 앞이 틀의 제목이면 그 제목의 안내.
 * 블록 id → 안내.
 */
internal fun templateHintsFor(page: WikiPage, hints: Map<String, String>): Map<String, String> {
    if (hints.isEmpty()) return emptyMap()
    return page.blocks.zipWithNext().mapNotNull { (a, b) ->
        if (a.shownType == PageBlock.Section && b.shownType == PageBlock.Paragraph && b.text.isEmpty()) hints[a.text.trim()]?.let { b.id to it } else null
    }.toMap()
}
