package app.civilight.pro.feature.mindmap.impl; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.CanvasNode
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.chapterName

/** 카드 한 장에 보일 것. [x] · [y]는 저장된 상자의 가운데(dp). */
internal data class CardInfo(
    val id: String,
    val kind: Kind,
    val x: Float,
    val y: Float,
    /** 페이지 이름 · 장 제목. 글 카드면 그 글 전부. */
    val title: String,
    /** 둘째 줄. 글 카드의 「각주」 · 「분기」(예전에 만든 것). */
    val desc: String = "",
    val page: WikiPage? = null,
    val chapterId: String? = null,
    /** 페이지의 종류(아이콘). */
    val sort: Category? = null,
) {
    enum class Kind { Page, Chapter, Text, Lost }

    val isText get() = kind == Kind.Text
    /** 한 줄로 부를 때의 이름. */
    val name get() = if (isText) title.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty().ifEmpty { "글 카드" } else title
}

/** 화면 이름 가운데 카드에 적히는 것(설정 › 용어). */
internal class CardWords(val manuscript: String, val memo: String, val archived: String)

/** 장마다 보일 이름. 번호는 보관하지 않은 장의 차례에서 나온다(「1장 · 첫 번째 등」). [chapters]는 차례대로. */
internal fun chapterNames(chapters: Collection<Chapter>): Map<String, String> {
    var i = 0
    return chapters.associate { c -> c.id to if (c.archived) chapterName(c.title).ifEmpty { "제목 없음" } else chapterLabel(i++, c.title) }
}

internal fun cardsOf(map: NodeMap, pages: Map<String, WikiPage>, chapters: Map<String, Chapter>, categories: List<Category>, words: CardWords): List<CardInfo> {
    val kinds = categories.associateBy { it.id }
    val names = chapterNames(chapters.values)
    return map.canvas.nodes.map { n ->
        val info = map.infoOf(n)
        when (info.role) {
            NodeRole.Page -> pages[info.pageId]?.let { p -> pageCard(n, p, kinds[p.kind], words) } ?: lost(n, "삭제된 페이지")
            NodeRole.Chapter -> chapters[info.chapterId]?.let { c -> card(n, CardInfo.Kind.Chapter, names.getValue(c.id), kept(words.manuscript, c.archived, words)).copy(chapterId = c.id) } ?: lost(n, "삭제된 장")
            else -> card(n, CardInfo.Kind.Text, n.text.orEmpty(), when (info.role) { NodeRole.Footnote -> "각주"; NodeRole.Branch -> "분기"; else -> "" })
        }
    }
}

private fun pageCard(n: CanvasNode, p: WikiPage, kind: Category?, words: CardWords): CardInfo = pageInfo(p, kind, words).copy(id = n.id, x = n.x + n.width / 2f, y = n.y + n.height / 2f)

/** 페이지 하나를 카드로 보일 때의 이름과 둘째 줄(자리는 아직 없음). */
internal fun pageInfo(p: WikiPage, kind: Category?, words: CardWords): CardInfo {
    val sort = if (p.kind == Category.Note) words.memo else kind?.name ?: "페이지"
    // 인물은 어떤 사람인지, 나머지는 무엇인지.
    val desc = if (p.kind == Category.Character) p.subtitle.ifBlank { sort } else sort
    return CardInfo("", CardInfo.Kind.Page, 0f, 0f, p.title.ifBlank { "제목 없음" }, kept(desc, p.archived, words), page = p, sort = kind)
}

private fun kept(desc: String, archived: Boolean, words: CardWords) = if (archived) "$desc · ${words.archived}" else desc
private fun lost(n: CanvasNode, desc: String) = card(n, CardInfo.Kind.Lost, "??", desc)
private fun card(n: CanvasNode, kind: CardInfo.Kind, title: String, desc: String) = CardInfo(n.id, kind, n.x + n.width / 2f, n.y + n.height / 2f, title, desc)
