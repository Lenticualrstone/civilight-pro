package app.civilight.pro.core.data

import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.data.ProjectStore.SearchHit
import app.civilight.pro.core.format.ChapterName
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/** 프로젝트 하나에서 찾은 것. 메모는 [projectId]가 [ProjectRepository.NOTES_ID]이고 맨 뒤에 온다. */
data class ProjectHits(val projectId: String, val projectTitle: String, val hits: List<SearchHit>)

/** 최근에 연 것 하나([ProjectRepository.recentItem]): 페이지면 [page], 장이면 [chapter]. */
data class RecentItem(
    val page: WikiPage?,
    val chapter: Chapter?,
    /** 장이면 보관한 것을 뺀 차례, 인물이면 그 프로젝트의 인물 가운데 만든 차례(정한 색이 없을 때의 색). 0부터, 나머지는 -1. */
    val nth: Int,
)

/**
 * [key](=[SearchText.key])를 찾는다. 보관한 것은 뺀다. 차례는 제목 그대로 → 제목 앞부분 → 제목 안 → 나머지 →
 * 치는 중인 말로 맞은 것(같은 차례로, [SearchText.PART]), 그 안에서 페이지(최근에 고친 것부터) → 장 → 원고의 블록(원고 순서). [limit] = 페이지와 원고 각각의 최대 수.
 * [alive]는 사이사이에 불러, 그만둘 때가 되었으면 던진다.
 */
internal fun searchIn(all: ProjectText, key: String, limit: Int, alive: () -> Unit = {}): List<SearchHit> {
    if (key.isEmpty()) return emptyList()
    val people = all.pages.filter { it.kind == Category.Character }.map { it.id }.sorted().withIndex().associate { (i, id) -> id to i }
    val pages = all.pages.mapNotNull { p -> alive(); if (p.archived) null else pageHit(all, p, key)?.copy(nth = people[p.id] ?: -1) }
        .sortedWith(compareBy<SearchHit> { it.rank }.thenByDescending { it.updatedAt }).take(limit)
    val chapters = ArrayList<SearchHit>()
    val blocks = ArrayList<SearchHit>()
    /** 치는 중인 말로만 맞은 블록. 그대로 맞은 것의 자리를 빼앗지 않게 따로 모은다. */
    val parts = ArrayList<SearchHit>()
    all.live.forEachIndexed { i, c ->
        val label = all.label(i)
        // 번호까지 친 말(「2장」 · 「2장 · 젖은」)도, 이름만 친 말도 앞부분부터 맞은 것으로 본다.
        listOfNotNull(SearchText.rank(label, key), SearchText.rank(ChapterName.bare(c.title), key)).minOrNull()?.let { rank ->
            chapters += SearchHit(SearchHit.Kind.Chapter, c.id, label, "", c.id, updatedAt = c.updatedAt, rank = rank)
        }
    }
    for ((i, c) in all.live.withIndex()) {
        if (chapters.count { it.rank < SearchText.PART } + blocks.size >= limit) break
        alive()
        val label = all.label(i)
        for (b in all.blocks(c)) {
            val text = all.plain(b.text)
            val same = SearchText.exact(text, key)
            val at = same ?: (if (parts.size < limit) SearchText.part(text, key) else null) ?: continue
            val speaker = if (b.type == BlockType.Dialogue) all.page(b.speaker) else null
            (if (same != null) blocks else parts) += SearchHit(
                SearchHit.Kind.Block, b.id, label, SearchText.snippet(text, at), c.id, SearchHit.Match.Body,
                reason = listOfNotNull(ChapterName.number(i), speaker?.title).joinToString(" · "), speaker = speaker?.title,
                updatedAt = c.updatedAt, rank = SearchText.ELSEWHERE + if (same != null) 0 else SearchText.PART, page = speaker, nth = speaker?.let { people[it.id] } ?: -1,
            )
        }
    }
    return (pages + (chapters + blocks + parts).sortedBy { it.rank }.take(limit)).sortedBy { it.rank }
}

/** 페이지 어디에든 그대로 맞은 곳이 있으면 그곳, 없으면 치는 중인 말로 맞은 곳. */
private fun pageHit(all: ProjectText, p: WikiPage, key: String): SearchHit? {
    val plain = HashMap<String, String>()
    fun plain(text: String) = plain.getOrPut(text) { all.plain(text) }
    return pageHit(all, p, ::plain, 0) { SearchText.exact(it, key) } ?: pageHit(all, p, ::plain, SearchText.PART) { SearchText.part(it, key) }
}

private fun pageHit(all: ProjectText, p: WikiPage, plain: (String) -> String, later: Int, find: (String) -> IntRange?): SearchHit? {
    fun hit(match: SearchHit.Match, reason: String, snippet: String = reason, rank: Int = SearchText.ELSEWHERE + later) =
        SearchHit(SearchHit.Kind.Page, p.id, p.title, snippet, null, match, reason, updatedAt = p.updatedAt, rank = rank, page = p)

    find(p.title)?.let { at ->
        return hit(SearchHit.Match.Title, all.categories.firstOrNull { it.id == p.kind }?.name.orEmpty(), SearchText.oneLine(plain(p.subtitle)), SearchText.rank(p.title, at) + later)
    }

    /** 「이름: 값」. 값에서 맞았거나, 사용자가 지은 이름([named])에서 맞았을 때. 값이 길면 맞은 둘레만. */
    fun property(label: String, value: String, named: Boolean): String? {
        if (value.isBlank()) return null
        val at = find(value) ?: if (named && find(label) != null) 0..0 else return null
        return (if (label.isBlank()) "" else "$label: ") + if (value.length <= SHORT) SearchText.oneLine(value) else SearchText.snippet(value, at)
    }
    (all.page(p.affiliation)?.let { property(belongsLabel(p.kind), it.title, named = false) }
        ?: p.time?.let { t -> times(t).firstNotNullOfOrNull { property("때", it, named = false) } }
        ?: p.infobox.firstNotNullOfOrNull { f -> property(f.label, plain(f.value).ifBlank { all.page(f.link)?.title.orEmpty() }, named = true) }
        ?: p.relations.firstNotNullOfOrNull { r -> all.page(r.to)?.let { property(r.label.ifBlank { "관계" }, it.title, named = r.label.isNotBlank()) } })
        ?.let { return hit(SearchHit.Match.Property, it) }
    p.tags.firstOrNull { find(it) != null }?.let { return hit(SearchHit.Match.Tag, "태그: $it") }

    fun around(raw: String?): String? {
        val text = raw?.takeIf { it.isNotBlank() }?.let(plain) ?: return null
        return find(text)?.let { SearchText.snippet(text, it) }
    }
    (around(p.subtitle) ?: p.blocks.firstNotNullOfOrNull { b ->
        around(b.text) ?: around(b.title) ?: around(b.source) ?: b.target.takeIf { b.type == PageBlock.Link }?.let(::around)
    })?.let { return hit(SearchHit.Match.Body, it) }
    p.footnotes.firstNotNullOfOrNull { around(it.body) }?.let { return hit(SearchHit.Match.Footnote, "각주: $it", it) }
    return null
}

/** 이만큼까지는 속성 값을 자르지 않는다. */
private const val SHORT = 60

/** 사건의 때를 적는 글: 대신 보일 글과 연도. */
private fun times(t: EventTime): List<String> = listOfNotNull(
    t.text.takeIf { it.isNotBlank() }, t.year?.let { (if (it < 0) "전 ${-it}년" else "${it}년") + if (t.approx) "경" else "" },
)
