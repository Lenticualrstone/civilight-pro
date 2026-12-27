package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Section
import app.civilight.pro.core.model.WikiPage

/**
 * 위키 문서 형식 1 → 2. 문서를 읽을 때마다 돈다(이미 옮긴 문서는 그대로 — 결과가 늘 같다).
 *
 * - 섹션 제목 → [PageBlock.Section] 블록(접힘 유지), 본문 → 빈 줄로 나눈 [PageBlock.Paragraph] 블록.
 * - 옛 제목 링크 `[[제목]]` → id 링크 `[[page:id]]`(같은 제목 문서가 있을 때만; 없으면 글 그대로).
 *
 * 작업 폴더(압축을 푼 것)에는 manifest가 없어 `.cvlt`를 풀 때가 아니라 문서를 읽을 때 옮긴다.
 */
object PageMigration {

    fun migrate(pages: List<WikiPage>): List<WikiPage> {
        val blocked = pages.map { toBlocks(it) }
        return blocked.map { p ->
            val blocks = p.blocks.map { b ->
                val t = WikiText.linkTitlesToIds(b.text, blocked)
                if (t == b.text) b else b.copy(text = t)
            }
            if (blocks == p.blocks) p else p.copy(blocks = blocks)
        }
    }

    /** 섹션 → 블록. 블록이 이미 있으면 섹션은 버리지 않고 그대로 둔다(형식 2 문서). */
    fun toBlocks(page: WikiPage): WikiPage {
        if (page.blocks.isNotEmpty() || page.sections.isEmpty()) return page
        val out = mutableListOf<PageBlock>()
        var n = 0
        fun id() = "km${n++}"
        for (s in page.sections) {
            out += PageBlock(id(), PageBlock.Section, s.heading, folded = s.folded)
            for (para in paragraphs(s)) out += PageBlock(id(), PageBlock.Paragraph, para)
        }
        return page.copy(blocks = out, sections = emptyList())
    }

    /** 빈 줄(공백만 있는 줄 포함)로 나눈 문단. 문단 안의 한 줄 바꿈은 그대로. */
    internal fun paragraphs(s: Section): List<String> =
        s.body.replace("\r\n", "\n")
            .split(Regex("""\n(?:[ \t]*\n)+"""))
            .map { it.trim('\n') }
            .filter { it.isNotBlank() }
}
