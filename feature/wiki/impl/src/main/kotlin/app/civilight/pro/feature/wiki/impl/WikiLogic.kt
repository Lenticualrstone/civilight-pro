package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

// Compose와 상관없는 위키 규칙들. 화면 코드에서 떼어 두어 눈으로 확인하기 쉽게 한다.

/** 관계 이름 추천. */
internal val RelationSuggestions = listOf("스승", "제자", "동료", "적", "가족", "소속")

/**
 * 분류별 기본 인포박스 행. 인포박스가 비어 있을 때 처음 편집에 들어가면 넣는다.
 * 소속은 머리글의 「소속」([WikiPage.affiliation])이 맡으므로 인포박스에 다시 넣지 않는다(두 곳이 어긋나지 않게).
 */
internal fun defaultInfobox(page: WikiPage, pagesById: Map<String, WikiPage>): List<InfoField> {
    val labels = when (page.kind) {
        Category.Character -> listOf("나이", "역할")
        Category.Nation -> listOf("수도", "체제")
        Category.Faction -> listOf("근거지", "지도자")
        Category.Place -> listOf("위치")
        Category.Term -> listOf("분야")
        else -> listOf("구분")
    }
    return labels.map { InfoField(it, "") }
}

/** 찾기 대상 본문: 한 줄 설명 · 태그 · 인포박스 값 · 섹션 제목과 본문 · 각주. */
internal fun WikiPage.searchBody(): String = buildString {
    append(subtitle).append('\n')
    tags.forEach { append(it).append('\n') }
    infobox.forEach { append(it.label).append(' ').append(it.value).append('\n') }
    blocks.forEach { b ->
        b.title?.let { append(it).append('\n') }
        append(WikiText.plain(b.text)).append('\n')
        b.source?.let { append(it).append('\n') }
    }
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

// ─────────────────────────── 본문 블록 ───────────────────────────

/** 제목 단계: 섹션 1, 소제목 2, 그 밖 0(제목 아님). */
internal fun PageBlock.level(): Int = when (shownType) {
    PageBlock.Section -> 1
    PageBlock.Subsection -> 2
    else -> 0
}

/** 제목 번호: 섹션 「1」 「2」, 소제목 「2.1」. 첫 섹션 앞의 소제목은 「0.1」. */
internal fun headingNumbers(blocks: List<PageBlock>): Map<String, String> {
    val out = HashMap<String, String>()
    var sec = 0
    var sub = 0
    for (b in blocks) when (b.level()) {
        1 -> { sec++; sub = 0; out[b.id] = "$sec" }
        2 -> { sub++; out[b.id] = "$sec.$sub" }
    }
    return out
}

/** 이 제목이 이끄는 범위(제목 포함): 다음 같은 단계 이상의 제목 앞까지. 제목이 아니면 자기 하나. */
internal fun headingRange(blocks: List<PageBlock>, index: Int): IntRange {
    val lv = blocks.getOrNull(index)?.level() ?: return IntRange.EMPTY
    if (lv == 0) return index..index
    var end = index + 1
    while (end < blocks.size) {
        val l = blocks[end].level()
        if (l in 1..lv) break
        end++
    }
    return index until end
}

/** 읽을 때 보이는 블록: 접힌 섹션 · 소제목 아래는 숨긴다(제목은 보인다). */
internal fun visibleBlocks(blocks: List<PageBlock>): List<PageBlock> {
    val out = mutableListOf<PageBlock>()
    var hideUntilLevel = 0 // 이 단계 이하 제목이 나오면 다시 보인다
    for (b in blocks) {
        val lv = b.level()
        if (hideUntilLevel > 0) {
            if (lv in 1..hideUntilLevel) hideUntilLevel = 0 else continue
        }
        out += b
        if (lv > 0 && b.folded) hideUntilLevel = lv
    }
    return out
}

/**
 * 끌어서 놓을 수 있는 자리(0..size, 「이 번호 블록 앞」). 제목을 들면 그 범위 통째로, 같은 단계 이상 제목 앞 · 맨 끝에만.
 * 다른 블록은 어디든(자기 자리 제외).
 */
internal fun dropSlots(blocks: List<PageBlock>, index: Int): List<Int> {
    val range = headingRange(blocks, index)
    val lv = blocks[index].level()
    return (0..blocks.size).filter { slot ->
        if (slot in range.first..(range.last + 1)) return@filter false
        if (lv == 0) true
        else slot == blocks.size || blocks[slot].level() in 1..lv
    }
}

/** [index] 블록(제목이면 그 범위)을 [slot](「이 번호 블록 앞」, 옮기기 전 번호) 자리로. */
internal fun moveToSlot(blocks: List<PageBlock>, index: Int, slot: Int): List<PageBlock> {
    val range = headingRange(blocks, index)
    if (range.isEmpty() || slot in range.first..(range.last + 1)) return blocks
    val moving = blocks.subList(range.first, range.last + 1)
    val rest = blocks.filterIndexed { i, _ -> i !in range }
    val at = if (slot > range.last) slot - moving.size else slot
    return rest.toMutableList().apply { addAll(at, moving) }
}

/** 위로 · 아래로 한 칸(제목이면 범위 통째로, 이웃 섹션을 건너). 못 옮기면 null. */
internal fun moveStep(blocks: List<PageBlock>, index: Int, up: Boolean): List<PageBlock>? {
    val slots = dropSlots(blocks, index)
    val range = headingRange(blocks, index)
    val target = if (up) slots.filter { it < range.first }.maxOrNull() else slots.filter { it > range.last + 1 }.minOrNull()
    return target?.let { moveToSlot(blocks, index, it) }
}
