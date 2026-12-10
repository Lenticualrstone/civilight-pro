package app.civilight.pro.feature.wiki.impl

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.format.WikiText.Ref
import app.civilight.pro.core.format.WikiText.Seg
import app.civilight.pro.core.model.WikiPage

/** 본문 글을 그릴 때 함께 쓰는 것: 문서 찾기와 색. */
internal class RichCtx(
    val byId: Map<String, WikiPage>,
    val pages: List<WikiPage>,
    val noteIds: Set<String>,
    val link: Color,
    val linkPress: Color,
    val muted: Color,
    /** 스포일러 먹 막대 색(글과 같은 색으로 덮는다). */
    val ink: Color,
    /** 스포일러를 연 뒤의 옅은 면. */
    val spoilerOpen: Color,
) {
    /** 링크가 가리키는 문서(없으면 null). */
    fun target(ref: Ref): WikiPage? = when (ref) {
        is Ref.ById -> byId[ref.id]
        is Ref.ByTitle -> WikiText.resolveTitle(ref.title, pages)
    }

    /** 링크에 보일 글. */
    fun label(s: Seg.Link): String = s.label ?: when (val r = s.ref) {
        is Ref.ById -> byId[r.id]?.title ?: "(삭제된 문서)"
        is Ref.ByTitle -> r.title
    }
}

internal fun SpanStyle.withMarks(marks: Set<Mark>): SpanStyle {
    var st = this
    if (Mark.Bold in marks) st = st.copy(fontWeight = FontWeight.Bold)
    if (Mark.Italic in marks) st = st.copy(fontStyle = FontStyle.Italic)
    if (Mark.Strike in marks) st = st.copy(textDecoration = (st.textDecoration ?: TextDecoration.None) + TextDecoration.LineThrough)
    return st
}

private operator fun TextDecoration.plus(o: TextDecoration) = TextDecoration.combine(listOf(this, o))

private val NoteSup = SpanStyle(fontSize = 0.72.em, baselineShift = BaselineShift.Superscript, fontWeight = FontWeight.SemiBold)

/**
 * 읽기 모양(잠긴 문서 · 읽기 전용).
 * - 링크: 남보라 글자 + 밑줄, 누르는 동안만 옅은 남보라 면. 없는 문서면 그냥 글.
 * - 각주: 작은 위첨자 [n](남보라), 누르면 내용. 없는 각주면 회색.
 * - 스포일러: 먹 막대(글자와 같은 색으로 덮음), 누르면 열린다([revealed]에 스포일러 번호).
 */
internal fun readAnnotated(
    text: String,
    ctx: RichCtx,
    revealed: Set<Int>,
    onOpenPage: (String) -> Unit,
    onNote: (String) -> Unit,
    onSpoiler: (Int) -> Unit,
): AnnotatedString = buildAnnotatedString {
    val segs = WikiText.parse(text)
    // 스포일러 번호: 열린 짝마다 0, 1, 2…
    var spoilerNo = -1
    var inSpoiler = false
    for (s in segs) {
        if (s is Seg.Hidden) {
            if (s.mark == Mark.Spoiler) { inSpoiler = !inSpoiler; if (inSpoiler) spoilerNo++ }
            continue
        }
        val marks = when (s) { is Seg.Plain -> s.marks; is Seg.Link -> s.marks; is Seg.Note -> s.marks; else -> emptySet() }
        val spoiler = Mark.Spoiler in marks
        val hidden = spoiler && spoilerNo !in revealed
        val base = SpanStyle().withMarks(marks).let {
            when {
                hidden -> it.copy(color = ctx.ink, background = ctx.ink)
                spoiler -> it.copy(background = ctx.spoilerOpen)
                else -> it
            }
        }
        val no = spoilerNo
        fun spoilerWrap(content: () -> Unit) {
            withLink(LinkAnnotation.Clickable("spoiler:$no") { onSpoiler(no) }) { content() }
        }
        when (s) {
            is Seg.Plain -> if (hidden) spoilerWrap { withStyle(base) { append(s.text) } } else withStyle(base) { append(s.text) }
            is Seg.Link -> {
                val target = ctx.target(s.ref)
                val label = ctx.label(s)
                if (hidden) spoilerWrap { withStyle(base) { append(label) } }
                else if (target != null) {
                    val rest = base.merge(SpanStyle(color = ctx.link, textDecoration = TextDecoration.Underline))
                    val active = rest.copy(background = ctx.linkPress)
                    val id = target.id
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "page:$id",
                            styles = TextLinkStyles(style = rest, focusedStyle = active, hoveredStyle = active, pressedStyle = active),
                        ) { onOpenPage(id) },
                    ) { append(label) }
                } else withStyle(base) { append(label) }
            }
            is Seg.Note -> {
                if (hidden) { spoilerWrap { withStyle(base.merge(NoteSup)) { append("[${s.id}]") } }; continue }
                if (s.id in ctx.noteIds) {
                    val rest = NoteSup.copy(color = ctx.link)
                    val active = rest.copy(background = ctx.linkPress)
                    val id = s.id
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "note:$id",
                            styles = TextLinkStyles(style = rest, focusedStyle = active, hoveredStyle = active, pressedStyle = active),
                        ) { onNote(id) },
                    ) { append("[$id]") }
                } else withStyle(NoteSup.copy(color = ctx.muted)) { append("[${s.id}]") }
            }
            is Seg.Hidden -> Unit
        }
    }
}

/**
 * 편집 모양. 서식 기호는 숨기고 모양만, 링크는 남보라 밑줄(한 덩어리), 각주는 위첨자 [n].
 * 커서 위치는 [OffsetMapping]으로 옮긴다: 숨긴 기호 자리는 앞쪽(서식 밖) 경계로, 덩어리 안은 가까운 끝으로.
 * [spoilers]: 편집 중 점선 면을 그릴 스포일러 범위(보이는 글 위치).
 */
internal class EditView(val transformed: TransformedText, val spoilers: List<IntRange>, val links: List<Pair<IntRange, Seg.Link>>)

internal fun editView(text: String, ctx: RichCtx): EditView {
    val segs = WikiText.parse(text)
    val n = text.length
    val o2t = IntArray(n + 1)
    val disp = StringBuilder()
    val t2oList = ArrayList<Int>() // t → o (가장 작은 원문 위치), 길이 m+1
    fun setT(t: Int, o: Int) {
        while (t2oList.size <= t) t2oList += -1
        if (t2oList[t] == -1) t2oList[t] = o
    }
    val spoilers = mutableListOf<IntRange>()
    val links = mutableListOf<Pair<IntRange, Seg.Link>>()
    val annotated = buildAnnotatedString {
        for (s in segs) {
            val tpos = disp.length
            when (s) {
                is Seg.Plain -> {
                    for (i in s.srcStart until s.srcEnd) { o2t[i] = tpos + (i - s.srcStart); setT(tpos + (i - s.srcStart), i) }
                    withStyle(SpanStyle().withMarks(s.marks)) { append(s.text) }
                    disp.append(s.text)
                    if (Mark.Spoiler in s.marks) spoilers += tpos until tpos + s.text.length
                }
                is Seg.Hidden -> {
                    for (i in s.srcStart until s.srcEnd) o2t[i] = tpos
                    setT(tpos, s.srcStart)
                }
                is Seg.Link, is Seg.Note -> {
                    val (shown, style) = if (s is Seg.Link) {
                        val ok = ctx.target(s.ref) != null
                        ctx.label(s) to SpanStyle(color = if (ok) ctx.link else ctx.muted, textDecoration = TextDecoration.Underline).withMarks(s.marks)
                    } else {
                        "[${(s as Seg.Note).id}]" to NoteSup.copy(color = ctx.link)
                    }
                    val len = shown.length.coerceAtLeast(1)
                    val display = shown.ifEmpty { " " }
                    o2t[s.srcStart] = tpos
                    for (i in s.srcStart + 1 until s.srcEnd) o2t[i] = if (i - s.srcStart <= s.srcEnd - i) tpos else tpos + len
                    setT(tpos, s.srcStart)
                    for (j in 1 until len) setT(tpos + j, if (j <= len / 2) s.srcStart else s.srcEnd)
                    withStyle(style) { append(display) }
                    disp.append(display)
                    if (s is Seg.Link) links += (tpos until tpos + len) to s
                    val marks = if (s is Seg.Link) s.marks else (s as Seg.Note).marks
                    if (Mark.Spoiler in marks) spoilers += tpos until tpos + len
                }
            }
        }
    }
    val m = disp.length
    o2t[n] = m
    setT(m, n)
    val t2o = IntArray(m + 1) { t -> t2oList.getOrElse(t) { -1 } }
    // 비어 있는 칸(이론상 없음)은 앞 칸을 따른다.
    for (t in 0..m) if (t2o[t] < 0) t2o[t] = if (t == 0) 0 else t2o[t - 1]
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = o2t[offset.coerceIn(0, n)]
        override fun transformedToOriginal(offset: Int): Int = t2o[offset.coerceIn(0, m)]
    }
    return EditView(TransformedText(annotated, mapping), spoilers, links)
}

/** 편집 칸에 끼우는 변환. 같은 글이면 다시 계산하지 않는다. */
internal class WikiEditTransformation(private val ctx: RichCtx) : VisualTransformation {
    private var lastText: String? = null
    private var last: EditView? = null
    fun view(text: String): EditView {
        if (text != lastText || last == null) { last = editView(text, ctx); lastText = text }
        return last!!
    }
    override fun filter(text: AnnotatedString): TransformedText = view(text.text).transformed
    override fun equals(other: Any?) = other is WikiEditTransformation && other.ctx === ctx
    override fun hashCode() = ctx.hashCode()  // RichCtx는 hashCode를 고치지 않음 = 개체마다 다름
}
