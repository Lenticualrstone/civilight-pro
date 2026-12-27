package app.civilight.pro.core.ui

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage

// 소속을 고를 수 있는 종류와 후보. 새 페이지 · 속성 편집 · 사이드 보기가 함께 쓴다.

/** 새 문서 시트의 「장」 선택값(위키 분류 id와 겹치지 않는 값). */
const val KindChapter = "~chapter"

/** 소속 후보 한 줄. [parent]가 있으면 2단(그 국가에 속한 세력) — 「국가 › 세력」. */
class AffOption(val page: WikiPage, val parent: WikiPage?)

/** 소속 칸이 있는 분류: 국가 · 장소 · 용어는 없음, 세력은 「속한 국가」, 인물 · 사용자 분류는 국가 › 세력. */
fun affiliationAllowed(kind: String) = kind != Category.Nation && kind != Category.Place && kind != Category.Term && kind != KindChapter

fun affiliationLabel(kind: String) = when (kind) {
    Category.Faction -> "속한 국가 (선택)"
    Category.Event -> "상위 사건 (선택)"
    else -> "소속 (선택)"
}

/**
 * 소속 후보(단계). 1단 = 국가 또는 국가급 세력(속한 국가가 없는 세력), 2단 = 그 국가에 속한 세력.
 * 세력은 국가만 고른다(위아래가 뒤집히지 않게). 새 문서 시트와 머리 시트가 같은 목록을 쓴다.
 */
fun affiliationOptions(pages: List<WikiPage>, kind: String, selfId: String? = null): List<AffOption> {
    val names = koreanCollator()
    val live = pages.filter { !it.archived && it.id != selfId }
    val nations = live.filter { it.kind == Category.Nation }.sortedWith(compareBy(names) { it.title })
    if (kind == Category.Faction) return nations.map { AffOption(it, null) }
    val factions = live.filter { it.kind == Category.Faction }.sortedWith(compareBy(names) { it.title })
    val nationIds = nations.map { it.id }.toSet()
    val nested = nations.flatMap { n -> listOf(AffOption(n, null)) + factions.filter { it.affiliation == n.id }.map { AffOption(it, n) } }
    val loose = factions.filter { it.affiliation !in nationIds }.map { AffOption(it, null) }
    return nested + loose
}
