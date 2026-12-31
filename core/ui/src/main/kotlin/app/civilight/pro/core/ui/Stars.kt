package app.civilight.pro.core.ui

import app.civilight.pro.core.model.WikiPage

/** 즐겨찾기의 차례(프로젝트 홈과 사이드바가 함께 쓴다): 손으로 옮긴 차례([order])대로, 아직 옮기지 않은 것은 그 뒤에 이름순으로. */
fun starPages(pages: List<WikiPage>, order: List<String>): List<WikiPage> {
    val at = order.withIndex().associate { (i, id) -> id to i }
    return pages.filter { it.favorite && !it.archived }.sortedWith(compareBy<WikiPage> { at[it.id] ?: Int.MAX_VALUE }.thenBy { it.title })
}
