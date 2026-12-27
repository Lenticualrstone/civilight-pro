package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/**
 * 다른 앱으로 보낼 메모의 글: 그림은 빠지고, 링크는 이름과 주소로. 각주는 글에 나온 차례대로 번호를 붙여 끝에 두고,
 * 본문에도 같은 숫자를 작게 남긴다(「목소리¹」). [plain] = 서식 기호를 뺀 글.
 */
fun noteText(p: WikiPage, plain: (String) -> String): String = noteText(p, footnotes = true, plain)

/** [footnotes]를 끄면 각주의 번호와 글이 모두 빠진다. */
internal fun noteText(p: WikiPage, footnotes: Boolean, plain: (String) -> String): String {
    val order = p.blocks.flatMap { b -> listOfNotNull(b.title, b.text, b.source).flatMap(WikiText::noteIds) }.distinct()
    /** 번호 덩어리만 보이는 숫자로 바꾼 원문. 나머지 기호는 [plain]이 뺀다. */
    fun numbered(text: String): String {
        var note = false
        return WikiText.parse(text).joinToString("") { s ->
            val was = note
            note = s is WikiText.Seg.Note || (note && s is WikiText.Seg.Hidden)
            if (s is WikiText.Seg.Note) (if (was) "," else "") + superscript(order.indexOf(s.id) + 1) else text.substring(s.srcStart, s.srcEnd)
        }
    }
    fun clean(text: String?) = text?.let { plain(if (footnotes && "[^" in it) numbered(it) else it) }?.trim()?.takeIf { it.isNotEmpty() }
    val body = p.blocks.map { b ->
        when (b.type) {
            PageBlock.Link -> listOfNotNull(b.text.trim().takeIf { it.isNotEmpty() && it != b.target }, b.target)
            PageBlock.Node -> emptyList()
            else -> listOfNotNull(clean(b.title), clean(b.text), clean(b.source)?.let { "— $it" })
        }.joinToString("\n")
    }
    // 글에서 번호가 사라진 각주도 내용은 남아 있다 — 맨 뒤에 번호 없이 잇는다.
    val notes = (if (footnotes) p.footnotes else emptyList()).sortedBy { f -> order.indexOf(f.id).let { if (it < 0) Int.MAX_VALUE else it } }
        .mapNotNull { f -> clean(f.body)?.let { if (f.id in order) "${order.indexOf(f.id) + 1}. $it" else "– $it" } }
    return (body + notes.joinToString("\n")).filter { it.isNotBlank() }.joinToString("\n\n")
}
