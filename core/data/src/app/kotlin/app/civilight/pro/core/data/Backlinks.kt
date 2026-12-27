package app.civilight.pro.core.data

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage

/** 이 페이지를 가리키는 페이지. [where] = 어디에 적혀 있는지: 「관계」, 여럿이면 「관계 · 본문」. */
data class BacklinkPage(val page: WikiPage, val where: String)

/** 이 페이지가 나오는 장. */
data class BacklinkChapter(
    val chapter: Chapter,
    /** 이 페이지가 화자인 대사의 수. */
    val dialogue: Int,
    /** 글에서 이 페이지로 링크를 건 블록의 수. */
    val mentions: Int,
    /** 처음 나온 블록(누르면 갈 자리). */
    val firstBlockId: String?,
    /** 화면에 보이는 장 번호(0부터, 보관한 장은 세지 않음). [Chapter.index]는 보관하면 어긋난다. */
    val index: Int = chapter.index,
)

/** 백링크: 이름순 페이지와 원고 순서의 장. 보관한 것은 뺀다. */
data class Backlinks(val pages: List<BacklinkPage>, val chapters: List<BacklinkChapter>)

/** [alive]는 사이사이에 불러, 그만둘 때가 되었으면 던진다. */
internal fun backlinksOf(all: ProjectText, pageId: String, alive: () -> Unit = {}): Backlinks {
    val titles = HashMap<String, Boolean>()
    /** 글에 이 페이지로 가는 링크가 있는지. 아직 id로 바뀌지 않은 옛 제목 링크도 본다. */
    fun links(text: String?): Boolean = text != null && "[[" in text && WikiText.parse(text).any { s ->
        when (val ref = (s as? WikiText.Seg.Link)?.ref) {
            is WikiText.Ref.ById -> ref.id == pageId
            is WikiText.Ref.ByTitle -> titles.getOrPut(ref.title) { WikiText.resolveTitle(ref.title, all.pages)?.id == pageId }
            null -> false
        }
    }
    val pages = all.pages.mapNotNull { p ->
        alive()
        if (p.id == pageId || p.archived) return@mapNotNull null
        val where = listOfNotNull(
            "관계".takeIf { p.relations.any { it.to == pageId } },
            belongsLabel(p.kind).takeIf { p.affiliation == pageId },
            "속성".takeIf { p.infobox.any { it.link == pageId || links(it.value) } },
            "본문".takeIf { links(p.subtitle) || p.blocks.any { links(it.text) || links(it.title) || links(it.source) } },
            "각주".takeIf { p.footnotes.any { links(it.body) } },
        )
        if (where.isEmpty()) null else BacklinkPage(p, where.joinToString(" · "))
    }
    val chapters = all.live.mapIndexedNotNull { i, c ->
        alive()
        val blocks = all.blocks(c)
        val spoken = blocks.count { it.type == BlockType.Dialogue && it.speaker == pageId }
        val mentions = blocks.count { links(it.text) }
        if (spoken + mentions == 0) null
        else BacklinkChapter(c, spoken, mentions, blocks.firstOrNull { it.type == BlockType.Dialogue && it.speaker == pageId || links(it.text) }?.id, i)
    }
    return Backlinks(pages.sortedBy { it.page.title }, chapters)
}
