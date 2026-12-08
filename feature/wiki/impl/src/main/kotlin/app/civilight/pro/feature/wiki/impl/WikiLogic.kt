package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.WikiPage

// Compose와 상관없는 위키 규칙들. 화면 코드에서 떼어 두어 눈으로 확인하기 쉽게 한다.

/** 관계 이름 추천. */
internal val RelationSuggestions = listOf("스승", "제자", "동료", "적", "가족", "소속")

/**
 * 분류별 기본 인포박스 행. 인포박스가 비어 있을 때 처음 편집에 들어가면 넣는다.
 * 인물의 소속 행은 [WikiPage.affiliation]이 있으면 그 문서로 채우고 연결한다.
 */
internal fun defaultInfobox(page: WikiPage, pagesById: Map<String, WikiPage>): List<InfoField> {
    val labels = when (page.kind) {
        Category.Character -> listOf("소속", "나이", "역할")
        Category.Nation -> listOf("수도", "체제")
        Category.Faction -> listOf("근거지", "지도자")
        Category.Place -> listOf("위치")
        Category.Term -> listOf("분야")
        else -> listOf("구분")
    }
    val aff = page.affiliation?.let { pagesById[it] }
    return labels.map { label ->
        if (label == "소속" && aff != null) InfoField(label, aff.title, aff.id) else InfoField(label, "")
    }
}

/** 찾기 대상 본문: 한 줄 설명 · 태그 · 인포박스 값 · 섹션 제목과 본문 · 각주. */
internal fun WikiPage.searchBody(): String = buildString {
    append(subtitle).append('\n')
    tags.forEach { append(it).append('\n') }
    infobox.forEach { append(it.label).append(' ').append(it.value).append('\n') }
    sections.forEach { append(it.heading).append('\n').append(it.body).append('\n') }
    footnotes.forEach { append(it.body).append('\n') }
}

/** 제목 · 한 줄 설명 · 본문으로 거른다. 빈 찾기어는 모두 통과. */
internal fun WikiPage.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return title.contains(q, ignoreCase = true) || searchBody().contains(q, ignoreCase = true)
}

/** 이 문서를 가리키는 다른 문서의 관계(역방향). 보관한 문서도 보인다(눌러서 열 수 있다). */
internal data class IncomingRelation(val from: WikiPage, val label: String)

internal fun incomingRelations(pageId: String, pages: List<WikiPage>): List<IncomingRelation> =
    pages.filter { it.id != pageId }
        .flatMap { p -> p.relations.filter { it.to == pageId }.map { IncomingRelation(p, it.label) } }
        .sortedBy { it.from.title }

/**
 * `[[문서 이름]]`(또는 `[[문서 이름|보이는 글]]`)이 가리키는 문서.
 * 같은 제목이 여럿이면 보관하지 않은 문서 → 최근에 고친 문서 순으로 고른다. 대소문자는 가리지 않는다.
 */
internal fun resolveTitle(title: String, pages: List<WikiPage>): WikiPage? {
    val t = title.trim()
    if (t.isEmpty()) return null
    return pages.filter { it.title.equals(t, ignoreCase = true) }
        .sortedWith(compareBy<WikiPage> { it.archived }.thenByDescending { it.updatedAt })
        .firstOrNull()
}

/** 본문 조각: 그냥 글 · 문서 링크 · 각주 표시. */
internal sealed interface Piece {
    data class Plain(val text: String) : Piece
    data class Link(val target: String, val label: String) : Piece
    data class Note(val id: String) : Piece
}

private val Token = Regex("""\[\[([^\[\]\n]+?)]]|\[\^([^\]\s]+)]""")

/** 본문을 조각으로 나눈다. `[[이름]]` · `[[이름|글]]` · `[^n]`. */
internal fun parseBody(body: String): List<Piece> {
    val out = mutableListOf<Piece>()
    var i = 0
    for (m in Token.findAll(body)) {
        if (m.range.first > i) out += Piece.Plain(body.substring(i, m.range.first))
        val link = m.groupValues[1]
        if (link.isNotEmpty()) {
            val bar = link.indexOf('|')
            if (bar >= 0) out += Piece.Link(link.substring(0, bar).trim(), link.substring(bar + 1).trim().ifEmpty { link.substring(0, bar).trim() })
            else out += Piece.Link(link.trim(), link.trim())
        } else {
            out += Piece.Note(m.groupValues[2])
        }
        i = m.range.last + 1
    }
    if (i < body.length) out += Piece.Plain(body.substring(i))
    return out
}

/** 다음 각주 id: 숫자 id 중 가장 큰 것 + 1. */
internal fun nextFootnoteId(page: WikiPage): String =
    ((page.footnotes.mapNotNull { it.id.toIntOrNull() }.maxOrNull() ?: 0) + 1).toString()

/** 각주 정렬: 숫자 id는 숫자 순, 나머지는 뒤에 글자 순. */
internal fun WikiPage.sortedFootnotes() =
    footnotes.sortedWith(compareBy({ it.id.toIntOrNull() ?: Int.MAX_VALUE }, { it.id }))

/** 쉼표로 적은 태그 → 목록. */
internal fun parseTags(text: String): List<String> =
    text.split(',', '，', '、').map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }.distinct()

/** 목록 안에서 한 칸 옮긴다. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}
