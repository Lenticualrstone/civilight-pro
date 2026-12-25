package app.civilight.pro.feature.mindmap.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvType
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.ui.PageFace
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.kindIcon
import app.civilight.pro.core.ui.peekFrom
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private val Shape = RoundedCornerShape(CARD_R.dp)
private const val FACE = 32
private const val ICON = 20
private const val LINES = 8

/** 카드와 이름표의 크기. 글을 재어 정하므로 화면 밖의 카드도 자리를 셈할 수 있다. */
internal class CardSizer(private val measurer: TextMeasurer, type: CvType, private val density: Density) {
    val name = type.strong.copy(lineHeight = 20.sp)
    val desc = type.caption
    val text: TextStyle = type.plain
    val label = type.caption.copy(lineHeight = 20.sp)
    private val scale = density.fontScale.coerceIn(1f, 1.6f)
    private val icon = (ICON * density.fontScale).coerceIn(ICON.toFloat(), 28f)
    /** 글 카드의 폭과 그 안의 글 폭. */
    val wide = 200f * scale
    private val sizes = HashMap<String, Tile>()
    private val labels = HashMap<String, TextLayoutResult>()

    fun of(c: CardInfo): Tile = sizes.getOrPut("${c.kind}\n${c.page?.let(::faced)}\n${c.desc}\n${c.title}") { if (c.isText) paper(c) else pill(c) }

    /** 아직 놓지 않은 것의 크기(둘째 줄은 짐작). */
    fun guess(it: Item): Tile = when (it) {
        is Item.Page -> pill(CardInfo("", CardInfo.Kind.Page, 0f, 0f, it.page.title, it.page.subtitle, it.page))
        is Item.Ch -> pill(CardInfo("", CardInfo.Kind.Chapter, 0f, 0f, chapterLabel(it.chapter.index, it.chapter.title), "원고"))
        is Item.Text -> Tile(wide / 2, CARD_H / 2)
    }

    private fun pill(c: CardInfo): Tile {
        val a = line(c.title, name); val b = line(c.desc, desc)
        val lead = if (faced(c.page)) FACE.toFloat() else icon
        // 여백들을 픽셀로 맞추며 생기는 어긋남에 글이 잘리지 않게 1을 더 둔다.
        val w = (1 + 12 + lead + 12 + ceil(max(a.first, b.first)) + 1 + 16 + 1).coerceAtMost(wide)
        return Tile(w / 2, max(CARD_H, 2 + 8 + a.second + if (c.desc.isEmpty()) 0f else b.second) / 2)
    }

    private fun paper(c: CardInfo): Tile {
        val inner = with(density) { (wide - PAPER * 2).dp.roundToPx() }
        val t = measurer.measure(c.title.ifEmpty { PLACEHOLDER }, text, maxLines = LINES, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = inner))
        val top = if (c.desc.isEmpty()) 0f else line(c.desc, desc).second
        val w = with(density) { ceil(t.size.width.toDp().value) } + PAPER * 2 + 1
        return Tile(w.coerceIn(88f, wide) / 2, max(CARD_H, PAPER_Y * 2 + top + with(density) { t.size.height.toDp().value }) / 2)
    }

    private fun line(s: String, style: TextStyle): Pair<Float, Float> {
        val r = measurer.measure(s, style, maxLines = 1, softWrap = false)
        return with(density) { r.size.width.toDp().value to r.size.height.toDp().value }
    }

    /** 관계 이름. 아주 긴 것은 줄인다. */
    fun label(s: String, strong: Boolean = false): TextLayoutResult = labels.getOrPut(if (strong) "굵게 $s" else s) {
        measurer.measure(s, if (strong) label.copy(fontWeight = FontWeight.SemiBold) else label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = with(density) { (160 * scale).dp.roundToPx() }))
    }

    companion object { const val PAPER = 17f; const val PAPER_Y = 13f; const val PLACEHOLDER = "글 입력" }
}

/** 얼굴(초상 · 색 동그라미)로 보이는 페이지인지. 나머지는 종류의 아이콘. */
internal fun faced(p: app.civilight.pro.core.model.WikiPage?) = p != null && (p.kind == Category.Character || p.portrait != null)

@Composable
internal fun rememberCardSizer(): CardSizer {
    val m = rememberTextMeasurer(0)
    val type = Cv.type; val density = LocalDensity.current
    return remember(m, type, density) { CardSizer(m, type, density) }
}

/** 카드에서 바로 할 수 있는 일(읽어 주기의 「작업」). */
internal class CardDeed(val label: String, val act: () -> Unit)

/**
 * 판 위의 카드 한 장. 손가락은 판([graphTouches])이 맡고, 여기서는 모양과 읽어 주기만.
 * 자리 · 크기 · 그림자는 그리는 단계에서 [node]를 읽는다. [aimed] = 끌고 있는 선이 이 카드에 붙었음(고른 것과 같은 테두리).
 */
@Composable
internal fun CardView(node: CardNode, picked: Boolean, sizer: CardSizer, store: ProjectStore, tones: Tones, onPick: (String) -> Unit, deeds: (CardInfo) -> List<CardDeed>, draft: Draft?, aimed: Boolean = false) {
    val c = Cv.colors
    val card = node.info
    val pick by animateFloatAsState(if (picked || aimed) 1f else 0f, tween(if (Cv.reducedMotion) 0 else 100), label = "고름")
    val lost = card.kind == CardInfo.Kind.Lost
    // 가만히 있는 카드는 그림자를 셈하지도 않는다.
    val lifted by remember(node) { derivedStateOf { node.up > 0f } }
    Box(
        Modifier.zIndex(node.z.toFloat()).layout { m, _ ->
            val w = (node.hw * 2 * density).roundToInt(); val h = (node.hh * 2 * density).roundToInt()
            val p = m.measure(Constraints.fixed(w, h))
            layout(0, 0) {
                p.placeWithLayer(-w / 2, -h / 2) {
                    translationX = node.x * density; translationY = node.y * density
                    val s = (1 + 0.04f * node.up) * (0.92f + 0.08f * node.seen)
                    scaleX = s; scaleY = s; alpha = node.seen * node.dim
                }
            }
        }
            .landingLight(node.landed, Shape, node.landAt, DpSize(1.dp, 1.dp), node.landPower)
            .then(if (lifted) Modifier.dropShadow(Shape) { radius = 24.dp.toPx(); offset = Offset(0f, 4.dp.toPx()); color = Color.Black; alpha = 0.18f * node.up } else Modifier)
            .background(c.bg, Shape)
            .drawWithContent {
                val r = CornerRadius(CARD_R.dp.toPx())
                if (node.pressed) drawRoundRect(c.on, cornerRadius = r, alpha = 0.075f)
                drawContent()
                val w = (1 + pick).dp.toPx()
                drawRoundRect(
                    lerp(c.edge, c.accent, pick), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r.x - w / 2),
                    style = Stroke(w, pathEffect = if (lost && pick == 0f) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null),
                )
            }
            .then(
                if (draft != null) Modifier else Modifier.semantics(mergeDescendants = true) {
                    role = Role.Button; selected = picked
                    onClick(if (picked) "고름 풀기" else "고르기") { onPick(card.id); true }
                    if (card.isText && card.title.isBlank()) contentDescription = card.name
                    customActions = deeds(card).map { d -> CustomAccessibilityAction(d.label) { d.act(); true } }
                },
            ),
    ) {
        if (card.isText) Column(Modifier.fillMaxSize().padding(horizontal = CardSizer.PAPER.dp, vertical = CardSizer.PAPER_Y.dp), verticalArrangement = Arrangement.Center) {
            if (card.desc.isNotEmpty()) Text(card.desc, style = sizer.desc, color = c.sub, maxLines = 1)
            if (draft != null) DraftField(draft, sizer.text)
            else Text(card.title.ifEmpty { CardSizer.PLACEHOLDER }, style = sizer.text, color = if (card.title.isEmpty()) c.sub else c.on, maxLines = LINES, overflow = TextOverflow.Ellipsis)
        } else Row(Modifier.fillMaxSize().padding(start = 13.dp, end = 17.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Lead(card, store, tones)
            Column(Modifier.weight(1f)) {
                Text(card.title, if (card.page != null) Modifier.peekFrom("name-${card.page.id}") else Modifier, style = sizer.name, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (card.desc.isNotEmpty()) Text(card.desc, style = sizer.desc, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Lead(card: CardInfo, store: ProjectStore, tones: Tones) {
    val p = card.page
    if (p != null && faced(p)) PageFace(p, store, tones, Modifier.peekFrom("face-${p.id}"), FACE.dp)
    else Icon(cardIcon(card), null, Modifier.size(iconSize(ICON.dp)), tint = Cv.colors.sub)
}

internal fun cardIcon(card: CardInfo) = when (card.kind) {
    CardInfo.Kind.Page -> if (card.page?.kind == Category.Note) Ic.Note else card.sort?.let(::kindIcon) ?: Ic.Page
    CardInfo.Kind.Chapter -> Ic.Pen
    CardInfo.Kind.Text -> Ic.Text
    CardInfo.Kind.Lost -> Ic.Close
}

/** 목록 · 검색의 줄 앞자리(32). 얼굴이 없는 것은 옅은 동그라미 안의 아이콘. */
@Composable
internal fun CardMark(card: CardInfo, store: ProjectStore, tones: Tones, modifier: Modifier = Modifier) {
    val p = card.page
    if (p != null && faced(p)) PageFace(p, store, tones, modifier, FACE.dp)
    else Box(modifier.size(FACE.dp).background(Cv.colors.fill, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { Icon(cardIcon(card), null, Modifier.size(ICON.dp), tint = Cv.colors.sub) }
}

/** 카드 안에서 쓰는 중인 글. */
internal class Draft(val value: TextFieldValue, val onChange: (TextFieldValue) -> Unit)

@Composable
private fun DraftField(draft: Draft, style: TextStyle) {
    val c = Cv.colors
    val focus = remember { FocusRequester() }; val overlay = LocalOverlay.current
    LaunchedEffect(Unit) { focus.take(overlay) }
    BasicTextField(
        draft.value, draft.onChange, Modifier.focusRequester(focus).semantics { contentDescription = "글 카드" },
        textStyle = style.copy(color = c.on), cursorBrush = SolidColor(c.accent), maxLines = LINES,
        decorationBox = { inner -> Box { if (draft.value.text.isEmpty()) Text(CardSizer.PLACEHOLDER, style = style, color = c.sub); inner() } },
    )
}
