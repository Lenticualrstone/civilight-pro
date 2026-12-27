package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/** 프로젝트로 보낼 메모의 사본: 첫 줄이 새 페이지의 이름, 나머지가 본문. */
internal class NoteCopy(val title: String, val blocks: List<PageBlock>, val footnotes: List<Footnote>)

/** 메모끼리의 링크([titleOf]로 이름을 찾음)는 받는 프로젝트에 없으므로 글로 푼다. 링크 줄도 「이름 주소」 문단이 된다. */
internal fun noteCopy(memo: WikiPage, titleOf: (String) -> String?): NoteCopy {
    fun unlink(t: String) = if ("[[" !in t) t else PAGE_LINK.replace(t) { m -> m.groupValues[2].ifBlank { titleOf(m.groupValues[1].trim()).orEmpty() } }
    val all = memo.blocks.map { it.copy(text = unlink(it.text), title = it.title?.let(::unlink), source = it.source?.let(::unlink)) }
    val body = withoutTitle(all).map { b ->
        if (b.type != PageBlock.Link) b
        else b.copy(type = PageBlock.Paragraph, text = listOf(b.text, b.target.orEmpty()).filter { it.isNotBlank() }.joinToString(" "), target = null)
    }
    return NoteCopy(noteTitle(all), body, memo.footnotes.map { it.copy(body = unlink(it.body)) })
}

/** 이름이 된 첫 줄([noteTitle]과 같은 조건)과 그 앞의 빈 블록을 뺀 것. 이름에 다 담기지 않는 긴 줄은 본문에도 남긴다. */
private fun withoutTitle(all: List<PageBlock>): List<PageBlock> {
    val at = all.indexOfFirst { it.text.isNotBlank() || it.target != null }
    if (at < 0 || all[at].type != PageBlock.Paragraph) return all
    val lines = all[at].text.lines()
    val line = lines.indexOfFirst { it.isNotBlank() }
    val whole = WikiText.plain(lines[line]).trim().length > NOTE_TITLE_MAX
    val rest = if (whole) all[at].text else lines.drop(line + 1).joinToString("\n").trim('\n')
    // 이름 앞의 빈 블록만 뺀다 — 글 없는 색상 시안지 · 그림은 남긴다.
    return all.take(at).filterNot(::isEmptyBlock) + listOfNotNull(all[at].copy(text = rest).takeIf { rest.isNotBlank() }) + all.drop(at + 1)
}

/**
 * [copy]를 [kind]의 새 페이지로. 쉬지 않고 한 번에 넣는다 — 도중에 끊겨 이름만 있는 페이지가 남지 않게.
 * 그 사이 잠겼거나 받지 못했으면 null.
 */
internal fun ProjectStore.receive(kind: String, copy: NoteCopy): String? {
    if (readOnly) return null
    val made = createPage(kind, copy.title)
    if (page(made.id) == null) return null
    updatePage(made.copy(blocks = copy.blocks.ifEmpty { made.blocks }, footnotes = copy.footnotes))
    return made.id
}

private val PAGE_LINK = Regex("""\[\[page:([^\]|]+)(?:\|([^\]]*))?]]""")
