package app.civilight.pro.core.data

import app.civilight.pro.core.format.ChapterName
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage

/**
 * 프로젝트 하나의 글, 읽은 그 순간의 것. 찾기 · 백링크 · 셈이 모두 이것만 본다(순수한 셈이라 시험하기 쉽다).
 * [blocks]는 장의 블록을 순서대로.
 */
internal class ProjectText(
    val categories: List<Category>,
    val pages: List<WikiPage>,
    val chapters: List<Chapter>,
    val blocks: (Chapter) -> List<Block>,
) {
    private val byId = pages.associateBy { it.id }
    /** 보관하지 않은 장, 원고 순서대로. 이 목록의 차례가 화면에 보이는 장의 번호다. */
    val live = chapters.filter { !it.archived }.sortedBy { it.index }

    fun page(id: String?): WikiPage? = id?.let(byId::get)

    /** 기호를 뺀 글. 링크는 그 문서의 지금 제목으로. */
    fun plain(text: String): String = WikiText.plain(text) { byId[it]?.title }

    /** [live]의 [index]번째 장의 이름: 「1장 · 첫 번째 등」. */
    fun label(index: Int): String = ChapterName.label(index, live[index].title)
}

/** 소속 칸의 이름(화면의 속성 이름과 같게): 세력은 속한 국가, 사건은 상위 사건. */
internal fun belongsLabel(kind: String): String = when (kind) {
    Category.Faction -> "속한 국가"
    Category.Event -> "상위 사건"
    else -> "소속"
}
