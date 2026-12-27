package app.civilight.pro.feature.home.impl; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/** 메모 목록의 한 줄: 메모이거나 메모 관계도([page]가 null). */
internal class NoteLine(val id: String, val title: String, val desc: String, val pinned: Boolean, val at: Long, val page: WikiPage?)

/** 상단에 고정한 것, 그다음 최근에 고친 것. [plain] = 본문에서 기호를 뺀 글. */
internal fun noteLines(pages: List<WikiPage>, maps: Collection<NodeMap>, plain: (String) -> String): List<NoteLine> =
    (pages.filter { it.kind == Category.Note && !it.archived }.map { NoteLine(it.id, it.title, noteDesc(it, plain), it.favorite, it.updatedAt, it) } +
        maps.map { m -> NoteLine(m.id, m.sidecar.title?.trim().orEmpty().ifEmpty { "제목 없는 관계도" }, "카드 ${m.canvas.nodes.size}", m.sidecar.pinned == true, m.sidecar.updatedAt ?: 0, null) })
        .sortedWith(compareByDescending<NoteLine> { it.pinned }.thenByDescending { it.at }.thenByDescending { it.id })

/** 보고 있는 동안 앞의 차례를 지킨다. 새것이 들어오거나 고정이 바뀌었을 때만 새 차례로 — 글을 고친다고 그 줄이 위로 뛰지 않는다. */
internal fun keepNotes(shown: List<NoteLine>, next: List<NoteLine>): List<NoteLine> {
    val pins = shown.associate { it.id to it.pinned }
    return if (next.all { pins[it.id] == it.pinned }) keepOrder(shown.map { it.id }, next) { it.id } else next
}

/** 둘째 줄: 제목 다음의 첫 글, 글이 없으면 「링크 2 · 이미지 1」. */
internal fun noteDesc(p: WikiPage, plain: (String) -> String): String {
    val head = p.blocks.indexOfFirst { it.text.isNotBlank() || it.target != null }
    val rest = p.blocks.drop(head + 1)
    val under = p.blocks.getOrNull(head)?.takeIf { it.type != PageBlock.Link }?.let { lines(plain(it.text)).drop(1).firstOrNull() }
    under?.let { return it }
    rest.firstNotNullOfOrNull { b -> if (b.type in Bare) null else lines(plain(b.text)).firstOrNull() }?.let { return it }
    val links = rest.count { it.type == PageBlock.Link && (it.target != null || it.text.isNotBlank()) }
    val images = p.blocks.count { it.type == PageBlock.Image && it.image != null }
    return listOfNotNull("링크 $links".takeIf { links > 0 }, "이미지 $images".takeIf { images > 0 }).joinToString(" · ")
}

/** 글이 아닌 블록. 안에 적힌 글(이미지 설명 등)은 둘째 줄에 쓰지 않는다. */
private val Bare = setOf(PageBlock.Link, PageBlock.Image, PageBlock.Node)

private fun lines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

private val Url = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

/** 입력란의 글을 메모로: 첫 줄은 제목, 나머지는 빈 줄마다 한 문단. 주소만 있는 줄은 링크 블록이 된다. */
internal fun splitNote(text: String): Pair<String, List<PageBlock>> {
    val all = text.trim().lines()
    val blocks = mutableListOf<PageBlock>()
    val run = mutableListOf<String>()
    fun close() {
        if (run.isNotEmpty()) blocks += PageBlock(Ids.pageBlock(), PageBlock.Paragraph, run.joinToString("\n"))
        run.clear()
    }
    for (raw in all.drop(1)) {
        val line = raw.trimEnd()
        when {
            line.isBlank() -> close()
            Url.matches(line.trim()) -> { close(); blocks += PageBlock(Ids.pageBlock(), PageBlock.Link, target = line.trim()) }
            else -> run += line
        }
    }
    close()
    return all.first().trim() to blocks
}
