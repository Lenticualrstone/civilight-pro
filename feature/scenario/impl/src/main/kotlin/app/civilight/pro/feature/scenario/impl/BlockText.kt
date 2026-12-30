package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.WikiPage

/** 글 속 링크가 가리키는 페이지와 여는 법. */
@Stable
internal class Links(pages: List<WikiPage>, val open: (String) -> Unit) {
    private val byId = pages.associateBy { it.id }
    private val all = pages
    fun title(id: String): String? = byId[id]?.title
    fun page(id: String?): WikiPage? = id?.let { byId[it] }
    /** 링크가 가리키는 페이지. 없으면 null(점선 밑줄). */
    fun target(ref: WikiText.Ref): String? = when (ref) {
        is WikiText.Ref.ById -> ref.id.takeIf { it in byId }
        is WikiText.Ref.ByTitle -> WikiText.resolveTitle(ref.title, all)?.id
    }
}

/** 누른 자리를 글의 자리로 바꾸는 데 쓰는, 화면에 놓인 글과 누르는 칸. 그리는 데는 쓰지 않는다. */
internal class TextSpot {
    var box: LayoutCoordinates? = null
    var words: LayoutCoordinates? = null
    var laid: TextLayoutResult? = null
    /** 손가락이 닿은 자리([box] 기준). */
    var at: Offset? = null

    /** 그 자리의 커서(원문 [raw] 기준). 아직 놓이지 않았으면 null. */
    fun cursor(raw: String, titleOf: (String) -> String?): Int? {
        val b = box?.takeIf { it.isAttached } ?: return null
        val w = words?.takeIf { it.isAttached } ?: return null
        val shown = (laid ?: return null).getOffsetForPosition(w.localPositionOf(b, at ?: return null))
        return rawOffset(raw, shown, titleOf)
    }
}

/** 보이는 글의 자리 → 원문의 자리. 링크 안을 누르면 가까운 끝. */
internal fun rawOffset(raw: String, shown: Int, titleOf: (String) -> String?): Int {
    val pieces = piecesOf(raw)
    return LinkOffsets(pieces, pieces.map { it.shown(titleOf).length }).transformedToOriginal(shown).coerceIn(0, raw.length)
}

/** 블록의 글. 페이지 링크는 이름으로 보이고 누르면 사이드 보기, 없는 페이지는 점선 밑줄. */
@Composable
internal fun BlockText(text: String, links: Links, style: TextStyle, color: ColorProducer, modifier: Modifier = Modifier, oneLine: Boolean = false, spot: TextSpot? = null) {
    val lines = if (oneLine) 1 else Int.MAX_VALUE
    val cut = if (oneLine) TextOverflow.Ellipsis else TextOverflow.Clip
    val placed = if (spot == null) modifier else modifier.onPlaced { spot.words = it }
    if ("[[" !in text) { BasicText(text, placed, style, onTextLayout = { spot?.laid = it }, overflow = cut, maxLines = lines, color = color); return }
    val c = Cv.colors
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    val lost = remember(text, links) { ArrayList<TextRange>() }
    val shown: AnnotatedString = remember(text, links, c.link) {
        lost.clear()
        buildAnnotatedString {
            for (p in piecesOf(text)) {
                val word = p.shown(links::title)
                val to = p.link?.let { links.target(it.ref) }
                when {
                    p.link == null -> append(word)
                    to != null -> withLink(LinkAnnotation.Clickable(to, TextLinkStyles(SpanStyle(color = c.link, textDecoration = TextDecoration.Underline))) { links.open(to) }) { append(word) }
                    else -> { lost += TextRange(length, length + word.length); withStyle(SpanStyle(color = c.sub)) { append(word) } }
                }
            }
        }
    }
    BasicText(
        shown,
        if (lost.isEmpty()) placed else placed.drawBehind {
            val l = laid ?: return@drawBehind
            if (l.layoutInput.text.text != shown.text) return@drawBehind
            val w = 1.5.dp.toPx()
            val dots = PathEffect.dashPathEffect(floatArrayOf(0.01f, w * 2.4f))
            for (r in lost) for (n in l.getLineForOffset(r.start)..l.getLineForOffset((r.end - 1).coerceAtLeast(r.start))) {
                val a = if (n == l.getLineForOffset(r.start)) l.getHorizontalPosition(r.start, true) else l.getLineLeft(n)
                val b = if (r.end <= l.getLineEnd(n)) l.getHorizontalPosition(r.end, true).let { if (it <= a) l.getLineRight(n) else it } else l.getLineRight(n)
                val y = l.getLineBaseline(n) + 4.dp.toPx()
                drawLine(c.sub, Offset(a, y), Offset(b, y), w, StrokeCap.Round, dots)
            }
        },
        style = style, onTextLayout = { laid = it; spot?.laid = it }, overflow = cut, maxLines = lines, color = color,
    )
}

/** 입력란에서도 링크는 페이지 이름으로 보인다. 글 자체는 `[[page:id]]` 그대로이고, 커서는 링크를 한 덩어리로 넘는다. */
internal class LinkLook(private val titleOf: (String) -> String?, private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if ("[[" !in text.text) return TransformedText(text, OffsetMapping.Identity)
        val pieces = piecesOf(text.text)
        val words = pieces.map { it.shown(titleOf) }
        val shown = buildAnnotatedString {
            pieces.forEachIndexed { i, p -> if (p.link == null) append(words[i]) else withStyle(SpanStyle(color = color, textDecoration = TextDecoration.Underline)) { append(words[i]) } }
        }
        return TransformedText(shown, LinkOffsets(pieces, words.map { it.length }))
    }
    override fun equals(other: Any?): Boolean = other is LinkLook && other.color == color && other.titleOf == titleOf
    override fun hashCode(): Int = color.hashCode()
}

/** 원문의 자리와 보이는 글의 자리. 링크 안의 자리는 가까운 끝으로 붙인다. */
internal class LinkOffsets(private val pieces: List<Piece>, private val widths: List<Int>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        var at = 0
        pieces.forEachIndexed { i, p ->
            if (offset < p.end) return at + if (p.link == null) offset - p.start else if (offset <= p.start) 0 else if (offset - p.start < p.end - offset) 0 else widths[i]
            at += widths[i]
        }
        return at
    }
    override fun transformedToOriginal(offset: Int): Int {
        var at = 0
        pieces.forEachIndexed { i, p ->
            if (offset < at + widths[i]) return if (p.link == null) p.start + offset - at else if ((offset - at) * 2 < widths[i]) p.start else p.end
            at += widths[i]
        }
        return pieces.lastOrNull()?.end ?: 0
    }
}
