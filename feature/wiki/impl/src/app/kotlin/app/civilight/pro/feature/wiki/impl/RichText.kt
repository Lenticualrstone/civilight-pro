package app.civilight.pro.feature.wiki.impl; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvColors
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.format.WikiText.Ref
import app.civilight.pro.core.format.WikiText.Seg
import app.civilight.pro.core.model.WikiPage

/** 글에서 누를 수 있는 자리: 페이지 링크 · 각주 번호 · 가린 글. [range] = 보이는 글에서의 자리. */
internal sealed interface Spot {
    val range: IntRange
    class Page(override val range: IntRange, val id: String) : Spot
    /** [digits] = 나란한 각주를 가르는 쉼표를 뺀 번호만(뒤의 옅은 면). [nth] = 이 글에서 같은 각주가 몇 번째로 나온 것인지. */
    class Note(override val range: IntRange, val id: String, val nth: Int = 0, val digits: IntRange = range) : Spot
    class Spoiler(override val range: IntRange, val no: Int) : Spot
}

/**
 * 본문의 글을 그릴 때 함께 쓰는 것. 이름 · 각주 번호 · 색이 그대로면 같은 물건으로 남아,
 * 글자를 칠 때마다 저장되어도 다른 블록을 다시 해석하지 않는다.
 */
@Stable
internal class RichCtx(val names: Map<String, String>, val notes: Map<String, Int>, val colors: CvColors, private val byTitle: (String) -> WikiPage?) {
    fun target(ref: Ref): String? = when (ref) {
        is Ref.ById -> ref.id.takeIf { it in names }
        is Ref.ByTitle -> byTitle(ref.title)?.id
    }

    fun label(s: Seg.Link): String = s.label ?: when (val r = s.ref) {
        is Ref.ById -> names[r.id] ?: "(삭제된 페이지)"
        is Ref.ByTitle -> r.title
    }

    fun note(id: String): String = notes[id]?.toString() ?: "?"
}

@Composable
internal fun rememberRichCtx(pages: List<WikiPage>, notes: Map<String, Int>): RichCtx {
    val names = remember(pages) { pages.associate { it.id to it.title } }
    val now = rememberUpdatedState(pages)
    val colors = Cv.colors
    return remember(names, notes, colors) { RichCtx(names, notes, colors) { WikiText.resolveTitle(it, now.value) } }
}

internal fun SpanStyle.withMarks(marks: Set<Mark>): SpanStyle {
    var st = this
    if (Mark.Bold in marks) st = st.copy(fontWeight = FontWeight.Bold)
    if (Mark.Italic in marks) st = st.copy(fontStyle = FontStyle.Italic)
    if (Mark.Strike in marks) st = st.copy(textDecoration = TextDecoration.combine(listOfNotNull(st.textDecoration, TextDecoration.LineThrough)))
    return st
}

/** 각주 번호: 작은 위첨자(17에 13), 대괄호 없음. 앞 글자에 붙고, 글자 위로 거의 넘지 않아 줄의 밑선을 밀지 않는다. */
private val NoteSup = SpanStyle(fontSize = 0.76.em, baselineShift = BaselineShift(0.33f), fontWeight = FontWeight.SemiBold)

/** 보이는 글 하나. 서식 기호를 숨기고, 링크는 이름으로, 각주는 번호로 바꾼 것과 원문 자리를 잇는 표. [spoken] = 읽어 주기에 줄 글(가린 글은 읽지 않는다). */
internal class RichView(val text: AnnotatedString, val mapping: OffsetMapping, val spots: List<Spot>, val spoken: String) {
    fun spotAt(offset: Int): Spot? = spots.firstOrNull { offset in it.range }
}

/** 누를 수 있는 자리 하나가 차지한 네모들(줄이 바뀌면 둘 이상). */
internal class SpotBox(val spot: Spot, val boxes: List<Rect>)

/**
 * [p]를 누르면 눌리는 것. 각주 번호는 작으므로 좌우로 [side]까지 — 위아래로는 넓히지 않아 옆 줄의 글자를 빼앗지 않는다.
 * 링크와 가린 글은 사방으로 [edge]. 겹치면 가장 가까운 것.
 */
internal fun pickSpot(all: List<SpotBox>, p: Offset, side: Float, edge: Float): Spot? {
    fun Rect.far(): Float = maxOf(left - p.x, p.x - right, 0f).let { x -> maxOf(top - p.y, p.y - bottom, 0f).let { y -> x * x + y * y } }
    var best: Spot? = null
    var least = Float.MAX_VALUE
    for (s in all) for (b in s.boxes) {
        val reach = if (s.spot is Spot.Note) Rect(b.left - side, b.top, b.right + side, b.bottom) else b.inflate(edge)
        if (reach.contains(p) && b.far() < least) { best = s.spot; least = b.far() }
    }
    return best
}

/**
 * [text]를 보이는 모습으로.
 * [shown] = 보이게 한 스포일러의 번호. null이면 모두 보인다(그 칸을 고치는 중 — 옅은 면으로만 알린다).
 * [onSpot]을 주면 누를 수 있는 글이 된다(읽기 전용 · 잠근 페이지). 입력란에서는 누른 자리를 [RichView.spotAt]로 찾는다.
 *
 * 나란한 각주는 쉼표로 가른다(「¹,²」). 쉼표는 보이는 글에만 있고 뒤 번호의 것이다.
 *
 * 커서 자리: 숨긴 기호의 자리는 앞쪽(서식 밖) 끝으로, 링크 · 각주 한 덩어리의 안쪽은 가까운 끝으로.
 */
internal fun richView(text: String, ctx: RichCtx, shown: Set<Int>? = emptySet(), onSpot: ((Spot) -> Unit)? = null): RichView {
    val c = ctx.colors
    val segs = WikiText.parse(text)
    val n = text.length
    val o2t = IntArray(n + 1)
    val t2o = ArrayList<Int>(n + 1)
    fun seat(t: Int, o: Int) { while (t2o.size <= t) t2o += -1; if (t2o[t] == -1) t2o[t] = o }
    val spots = mutableListOf<Spot>()
    var at = 0
    var no = -1
    var inside = false
    var afterNote = false
    val spoken = StringBuilder()
    var said = -1
    val annotated = buildAnnotatedString {
        fun put(words: String, look: SpanStyle, spot: Spot?) {
            if (spot != null) spots += spot
            if (spot != null && onSpot != null) withLink(LinkAnnotation.Clickable("spot", TextLinkStyles(look)) { onSpot(spot) }) { append(words) }
            else withStyle(look) { append(words) }
        }
        for (s in segs) {
            if (s is Seg.Hidden) {
                if (s.mark == Mark.Spoiler) { inside = !inside; if (inside) no++ }
                for (i in s.srcStart until s.srcEnd) o2t[i] = at
                seat(at, s.srcStart)
                continue
            }
            val marks = when (s) { is Seg.Plain -> s.marks; is Seg.Link -> s.marks; is Seg.Note -> s.marks; is Seg.Hidden -> emptySet() }
            val spoiler = Mark.Spoiler in marks
            val covered = spoiler && shown != null && no !in shown
            val look = SpanStyle(background = if (spoiler && !covered) c.fill else Color.Unspecified).withMarks(marks)
            val comma = if (s is Seg.Note && afterNote) 1 else 0
            val words = when (s) {
                is Seg.Plain -> s.text
                is Seg.Link -> ctx.label(s).ifEmpty { " " }
                is Seg.Note -> (if (comma > 0) "," else "") + ctx.note(s.id)
                is Seg.Hidden -> ""
            }
            afterNote = s is Seg.Note
            if (covered) { if (said != no) { said = no; spoken.append(" 가린 글 ") } }
            else if (s is Seg.Note) spoken.append(" 각주 ${ctx.note(s.id)} ") else spoken.append(words)
            val range = at until at + words.length
            if (s is Seg.Plain) for (i in s.srcStart until s.srcEnd) { o2t[i] = at + (i - s.srcStart); seat(at + (i - s.srcStart), i) }
            else {
                o2t[s.srcStart] = at
                for (i in s.srcStart + 1 until s.srcEnd) o2t[i] = if (i - s.srcStart <= s.srcEnd - i) at else at + words.length
                seat(at, s.srcStart)
                for (j in 1 until words.length) seat(at + j, if (j <= words.length / 2) s.srcStart else s.srcEnd)
            }
            when {
                // 먹 막대: 글자와 같은 색으로 덮는다. 눌러야 보인다.
                covered -> put(words, look.copy(color = c.on, background = c.on), Spot.Spoiler(range, no))
                s is Seg.Link -> {
                    val to = ctx.target(s.ref)
                    if (to == null) put(words, look.copy(color = c.sub), null)
                    else put(words, look.copy(color = c.link, textDecoration = TextDecoration.combine(listOfNotNull(look.textDecoration, TextDecoration.Underline))), Spot.Page(range, to))
                }
                s is Seg.Note -> put(words, NoteSup.merge(SpanStyle(color = c.link, background = look.background)), Spot.Note(range, s.id, spots.count { it is Spot.Note && it.id == s.id }, range.first + comma..range.last))
                else -> put(words, look, null)
            }
            at += words.length
        }
    }
    o2t[n] = at
    seat(at, n)
    val back = IntArray(at + 1)
    for (t in 0..at) back[t] = t2o.getOrElse(t) { -1 }.let { if (it >= 0) it else if (t == 0) 0 else back[t - 1] }
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = o2t[offset.coerceIn(0, n)]
        override fun transformedToOriginal(offset: Int): Int = back[offset.coerceIn(0, at)]
    }
    return RichView(annotated, mapping, spots, spoken.toString().replace("  ", " ").trim())
}

/** 입력란에 끼우는 변환. 글 · 보인 스포일러가 그대로면 다시 해석하지 않는다. */
internal class RichTransformation(private val ctx: RichCtx, private val shown: Set<Int>?) : VisualTransformation {
    private var last: Pair<String, RichView>? = null
    fun view(text: String): RichView = last?.takeIf { it.first == text }?.second ?: richView(text, ctx, shown).also { last = text to it }
    override fun filter(text: AnnotatedString): TransformedText = view(text.text).let { TransformedText(it.text, it.mapping) }
    override fun equals(other: Any?) = other is RichTransformation && other.ctx === ctx && other.shown == shown
    override fun hashCode() = shown.hashCode()
}
