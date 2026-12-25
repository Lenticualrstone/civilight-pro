package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvType
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.Reorder
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.reorderHandle
import app.civilight.pro.core.designsystem.reorderItem
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.Tones

/** 고른 면이 블록 밖으로 나가는 폭. 자리는 차지하지 않는다. */
private val FillX = 12.dp
private val FillY = 8.dp

/** 블록들이 함께 쓰는 것. 화면이 살아 있는 동안 같은 물건이다. */
@Stable
internal class BlockEnv(val store: ProjectStore, val draft: PageDraft, val ed: EditorState, val note: Boolean) {
    var onSpot: (String, Spot) -> Unit by mutableStateOf({ _, _ -> })
    var onMenu: (String) -> Unit by mutableStateOf({})
    /** 꾹 눌러 연 메뉴를 접는다: 떼지 않고 끌어 옮기기로 넘어갈 때. */
    var onPull: (String) -> Unit by mutableStateOf({})
    var onEnlarge: (String) -> Unit by mutableStateOf({})
    /** 그림이 없는 이미지 블록을 눌렀을 때. */
    var onImage: (String) -> Unit by mutableStateOf({})
    var onGraph: () -> Unit by mutableStateOf({})
    var onColor: (String) -> Unit by mutableStateOf({})
    var onUrl: (String) -> Unit by mutableStateOf({})
    /** 색을 고르는 동안 보일 색(블록 id → 색). 아직 저장하지 않은 것. */
    var preview by mutableStateOf<Pair<String, Long>?>(null)
}

/** 주소만 있는 글인지(메모에 붙여 넣은 주소는 링크 블록이 된다). */
internal val UrlOnly = Regex("""^https?://\S+$""")

/** 블록의 글을 고치는 길: 나누기 · 합치기 · 위아래 이웃으로. */
private class TextActs(val id: String, val env: BlockEnv) : FieldActs {
    private val blocks get() = env.draft.page?.blocks.orEmpty()
    override fun write(text: String) {
        val now = blocks.firstOrNull { it.id == id } ?: return
        if (env.note && now.text.isEmpty() && now.shownType == PageBlock.Paragraph && blocks.firstOrNull()?.id != id && UrlOnly.matches(text.trim())) {
            val below = textBlock()
            env.draft.blocks { l -> l.flatMap { if (it.id == id) listOf(PageBlock(id, PageBlock.Link, target = text.trim()), below) else listOf(it) } }
            env.ed.focus(below.id, 0)
        } else env.draft.block(id, id) { it.copy(text = text) }
    }

    override fun split(broken: Broken): String? {
        val cut = cutBlock(blocks, id, broken) ?: return null
        env.draft.blocks { cut.blocks }
        env.ed.focus(cut.focus, cut.at)
        return cut.blocks.firstOrNull { it.id == id }?.text
    }

    override fun join(): Boolean {
        val cut = joinUp(blocks, id) ?: return blocks.firstOrNull()?.id == id && toText()
        // 커서를 먼저 옮긴다: 쓰던 칸이 먼저 사라지면 키보드가 내려갔다 올라온다.
        cut.blocks.firstOrNull { it.id == cut.focus }?.let { env.ed.fields[cut.focus]?.land?.invoke(it.text, cut.at) }
        env.draft.blocks { cut.blocks }
        env.ed.focus(cut.focus, cut.at)
        return true
    }

    /** 첫 블록이 빈 제목 · 인용이면 지우기는 텍스트로 되돌린다. */
    private fun toText(): Boolean {
        val b = blocks.first()
        if (b.shownType == PageBlock.Paragraph || !b.isBare) return false
        env.draft.block(id) { it.copy(type = PageBlock.Paragraph, kind = null) }
        return true
    }

    override fun step(by: Int): Boolean {
        val i = blocks.indexOfFirst { it.id == id }
        val to = generateSequence(i + by) { it + by }.takeWhile { it in blocks.indices }.map { blocks[it] }.firstOrNull { it.isText } ?: return false
        env.ed.focus(to.id, if (by < 0) null else 0)
        return true
    }
}

/** 한 줄짜리 딸린 칸(이름 · 출처 · 설명). Enter를 누르면 다음 칸으로. */
private class LineActs(val id: String, val field: String, val env: BlockEnv, val put: (PageBlock, String) -> PageBlock) : FieldActs {
    override fun write(text: String) = env.draft.block(id, field) { put(it, text) }
    override val done: () -> Unit = { if (field.endsWith(":title")) env.ed.focus(id) else below() }

    /** 아래 글 블록의 맨 앞으로. 없으면 새 텍스트 블록. */
    private fun below() {
        val all = env.draft.page?.blocks.orEmpty()
        val i = all.indexOfFirst { it.id == id }
        val next = all.getOrNull(i + 1)?.takeIf { it.isText } ?: textBlock().also { n -> env.draft.blocks { l -> l.toMutableList().apply { add(i + 1, n) } } }
        env.ed.focus(next.id, 0)
    }

    /** 빈 출처에서 지우기: 칸을 접고 본문의 끝으로. */
    override fun join(): Boolean {
        if (field == id) return false
        env.ed.opened = null
        env.ed.focus(id)
        return true
    }
}

@Composable
internal fun BlockEnv.textActs(id: String): FieldActs = remember(id, this) { TextActs(id, this) }

@Composable
internal fun BlockEnv.lineActs(id: String, field: String, put: (PageBlock, String) -> PageBlock): FieldActs = remember(id, field, this) { LineActs(id, field, this, put) }

/**
 * 본문의 블록 한 줄. 누르면 그 자리에 커서, 꾹 누르면 메뉴, 꾹 눌러 끌면 옮긴다.
 * 위 틈([gap])은 이 줄 안에 있다 — 옮기는 동안 틈도 함께 간다. [held] = 메뉴가 열려 있음(옅은 면으로 알린다).
 */
@Composable
internal fun LazyItemScope.BlockItem(
    b: PageBlock, first: Boolean, gap: Dp, env: BlockEnv, ctx: RichCtx, r: Reorder, edit: Boolean, picked: Boolean, hint: String?, tones: Tones, onStep: (String, Int) -> Unit, menu: @Composable BoxScope.() -> Unit,
) {
    val c = Cv.colors
    val held = r.moving(b.id)
    val face by animateColorAsState(if (held) c.menu else if (picked) c.fill else c.fill.copy(alpha = 0f), tween(if (picked || held) CvMotion.IN else CvMotion.OUT), label = "고른 블록")
    val writing = env.ed.block == b.id
    val shape = remember(gap) { LiftShape(gap - FillY) }
    val section = b.shownType == PageBlock.Section
    Box(
        Modifier.zIndex(if (held) 1f else if (picked) -1f else 0f).then(reorderItem(r, b.id, shape)).padding(top = gap)
            // 제목 1은 묶음 제목과 같은 모습: 위에 짙은 선.
            .then(if (section) Modifier.then(if (held) Modifier else Modifier.lineAbove(c.edge)).padding(top = 8.dp) else Modifier),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .landingLight(if (r.landed == b.id) r.landings else null, RoundedCornerShape(16.dp), pad = DpSize(FillX, FillY))
                .drawBehind {
                    if (face.alpha == 0f) return@drawBehind
                    val x = FillX.toPx(); val y = FillY.toPx()
                    drawRoundRect(face, Offset(-x, -y), Size(size.width + x * 2, size.height + y * 2), CornerRadius(16.dp.toPx()))
                }
                // 쓰는 중인 블록은 꾹 누르기가 글 고르기다.
                .reorderHandle(r, b.id, hold = true, enabled = edit && !writing, onHold = { env.onMenu(b.id) }, onStep = { onStep(b.id, it) }, onPull = { env.onPull(b.id) }),
        ) {
            when {
                b.isText -> TextBlock(b, env, ctx, edit, hint, first)
                b.shownType == PageBlock.Image -> ImageBlock(b, env, ctx, edit)
                b.shownType == PageBlock.Node -> GraphBlock(b, env, tones)
                b.shownType == PageBlock.Swatch -> SwatchBlock(b, env, ctx, edit)
                b.shownType == PageBlock.Link -> UrlBlock(b, env)
                else -> TextBlock(b, env, ctx, edit, hint, first)
            }
            menu()
        }
    }
}

/** 글 블록 다섯(텍스트 · 제목 1 · 제목 2 · 인용 · 콜아웃). 종류를 바꿔도 같은 칸이 남아 커서와 키보드가 이어지고 글자 크기만 따라간다. */
@Composable
private fun TextBlock(b: PageBlock, env: BlockEnv, ctx: RichCtx, edit: Boolean, hint: String?, first: Boolean) {
    val c = Cv.colors
    val type = Cv.type
    val copy = LocalAppCopy.current
    val kind = b.shownType
    val title = env.note && first
    val quote = kind == PageBlock.Quote
    val callout = kind == PageBlock.Callout
    val style = easedStyle(if (title) type.title else textStyle(kind, type))
    val writing = env.ed.block == b.id
    val rewound = env.draft.rewound
    val acts = if (edit) env.textActs(b.id) else null
    val onSpot = env.onSpot
    Row(
        Modifier.fillMaxWidth()
            .then(if (callout) Modifier.drawBehind { drawRoundRect(c.fill, cornerRadius = CornerRadius(24.dp.toPx())) }.padding(horizontal = 20.dp, vertical = 16.dp) else Modifier)
            .then(if (quote) Modifier.drawBehind { drawRoundRect(c.on, size = Size(3.dp.toPx(), size.height), cornerRadius = CornerRadius(2.dp.toPx())) }.padding(start = 15.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (callout) Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) { RowIcon(calloutIcon(b.kind)) }
        Column(Modifier.weight(1f)) {
            if (callout) {
                val name = calloutName(b.kind, copy)
                // 이름을 따로 적지 않으면 종류가 이름이다.
                RichField(
                    "${b.id}:title", b.title.orEmpty(), "콜아웃 이름", ctx, env.ed, rewound, if (edit) env.lineActs(b.id, "${b.id}:title") { x, v -> x.copy(title = v.ifEmpty { null }) } else null,
                    type.strong, onSpot, Modifier.fillMaxWidth(), hint = name, keepHint = true, hintColor = c.on,
                )
            }
            Box(Modifier.padding(vertical = if (kind == PageBlock.Section) 4.dp else 0.dp).then(if (kind == PageBlock.Section || kind == PageBlock.Subsection || title) Modifier.semantics { heading() } else Modifier)) {
                RichField(
                    b.id, b.text, if (title) "제목" else blockName(kind, copy), ctx, env.ed, rewound, acts, style, onSpot, Modifier.fillMaxWidth(),
                    hint = if (title) "제목" else hint ?: typeHint(kind).takeIf { kind != PageBlock.Paragraph || writing },
                )
            }
            if (quote && (!b.source.isNullOrEmpty() || (edit && env.ed.opened == "${b.id}:source"))) RichField(
                "${b.id}:source", b.source.orEmpty(), "출처", ctx, env.ed, rewound, if (edit) env.lineActs(b.id, "${b.id}:source") { x, v -> x.copy(source = v.ifEmpty { null }) } else null,
                type.caption, onSpot, Modifier.fillMaxWidth().padding(top = 2.dp), hint = "출처", color = c.sub,
            )
        }
    }
}

internal fun textStyle(kind: String, type: CvType): TextStyle = when (kind) {
    PageBlock.Section -> type.section
    PageBlock.Subsection -> type.body.copy(fontWeight = FontWeight.Bold)
    PageBlock.Callout -> type.direction
    else -> type.body
}

/** 종류를 바꾸면 글은 그대로 두고 크기만 이어서 바꾼다. */
@Composable
private fun easedStyle(target: TextStyle): TextStyle {
    // 도중에 또 바꾸면 보이던 크기에서 이어 간다.
    val shown = remember { arrayOf(target) }
    val from = remember(target) { shown[0] }
    val t = remember(target) { Animatable(if (from == target) 1f else 0f) }
    if (Cv.reducedMotion) return target.also { shown[0] = it }
    LaunchedEffect(t) { t.animateTo(1f, CvMotion.quick(0.001f)) }
    return (if (t.value >= 1f) target else lerp(from, target, t.value)).also { shown[0] = it }
}

private fun typeHint(kind: String): String = when (kind) {
    PageBlock.Section -> "제목 1"
    PageBlock.Subsection -> "제목 2"
    PageBlock.Quote -> "인용"
    else -> "내용 입력"
}

internal fun calloutIcon(kind: String?) = when (kind) { PageBlock.Warn -> Ic.Alert; PageBlock.Todo -> Ic.Clock; else -> Ic.Callout }

internal fun calloutName(kind: String?, copy: AppCopy): String = when (kind) { PageBlock.Warn -> copy.calloutWarn; PageBlock.Todo -> copy.calloutOpen; else -> copy.calloutNote }

internal fun blockName(type: String, copy: AppCopy): String = when (type) {
    PageBlock.Section -> "제목 1"
    PageBlock.Subsection -> "제목 2"
    PageBlock.Quote -> "인용"
    PageBlock.Callout -> "콜아웃"
    PageBlock.Image -> "이미지"
    PageBlock.Node -> copy.nodes
    PageBlock.Swatch -> "색상"
    PageBlock.Link -> "링크"
    else -> "텍스트"
}

internal fun blockIcon(type: String) = when (type) {
    PageBlock.Quote -> Ic.Quote
    PageBlock.Callout -> Ic.Callout
    PageBlock.Image -> Ic.Image
    PageBlock.Node -> Ic.Board
    PageBlock.Swatch -> Ic.Drop
    PageBlock.Link -> Ic.Globe
    else -> Ic.Text
}

/** 블록 위의 틈. 제목 1 위에는 선이 있으므로 선까지의 틈이다. */
internal fun blockGap(prev: PageBlock?, b: PageBlock, note: Boolean, wide: Boolean): Dp {
    if (prev == null) return 0.dp
    val base = if (note) 16.dp else 12.dp
    return when {
        b.shownType == PageBlock.Section -> if (wide) 24.dp else 16.dp
        b.shownType == PageBlock.Subsection -> 16.dp
        prev.shownType == PageBlock.Section && b.isText && b.shownType == PageBlock.Paragraph -> 0.dp
        prev.shownType == PageBlock.Subsection && b.isText && b.shownType == PageBlock.Paragraph -> 0.dp
        prev.shownType == PageBlock.Section || prev.shownType == PageBlock.Subsection -> 8.dp
        else -> base
    }
}

/** 들린 블록의 그림자: 고른 면과 같은 자리. */
private class LiftShape(private val top: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        Outline.Rounded(RoundRect(Rect(-FillX.toPx(), top.toPx(), size.width + FillX.toPx(), size.height + FillY.toPx()), CornerRadius(16.dp.toPx())))
    }
    override fun equals(other: Any?) = other is LiftShape && other.top == top
    override fun hashCode() = top.hashCode()
}
