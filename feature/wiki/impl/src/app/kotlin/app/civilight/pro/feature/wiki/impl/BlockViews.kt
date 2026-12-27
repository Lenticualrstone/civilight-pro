package app.civilight.pro.feature.wiki.impl; import app.civilight.pro.core.jvm.*

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CardShape
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvPortal
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.ColorSwatchChip
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.plainTextClip
import app.civilight.pro.core.ui.rememberImageRatio
import app.civilight.pro.core.ui.rememberProjectImage
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlin.math.hypot

// ── 이미지 ──

@Composable
internal fun ImageBlock(b: PageBlock, env: BlockEnv, ctx: RichCtx, edit: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val c = Cv.colors
    val img = rememberProjectImage(env.store, b.image)
    // 읽어 주는 이름에도 링크의 원문이 아니라 이름.
    val name = remember(b.text, ctx) { WikiPlain(b.text, ctx.names::get) }.ifBlank { "이미지" }
    if (img != null) Image(
        img, name, Modifier.fillMaxWidth().clip(CardShape).tap(CardShape, { b.image?.let(env.onEnlarge) }, label = "크게 보기", onInk = true), contentScale = ContentScale.FillWidth,
    ) else Box(Modifier.fillMaxWidth().aspectRatio(rememberImageRatio(env.store, b.image) ?: (4f / 3f)).background(c.fill, CardShape).then(if (edit) Modifier.tap(CardShape, { env.onImage(b.id) }, label = "이미지 변경") else Modifier), contentAlignment = Alignment.Center) { Icon(Ic.Image, name, Modifier.size(iconSize()), tint = c.sub) }
    if (b.text.isNotEmpty() || (edit && env.ed.opened == b.id)) RichField(
        b.id, b.text, "이미지 설명", ctx, env.ed, env.draft.rewound, if (edit) env.lineActs(b.id, b.id) { x, v -> x.copy(text = v) } else null,
        Cv.type.caption, env.onSpot, Modifier.fillMaxWidth(), hint = "설명", color = c.sub,
    )
}

/** 그림 크게 보기: 검은 바탕 전체 화면. 아무 데나 누르면 닫힌다. */
@Composable
internal fun ImageViewer(path: String?, store: ProjectStore, onDismiss: () -> Unit) {
    val last = remember { arrayOf(path) }
    if (path != null) last[0] = path
    CvPortal(path != null) { p ->
        CvBack(path != null, onDismiss)
        val img = rememberProjectImage(store, last[0])
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = p.progress.coerceIn(0f, 1f) }.background(Color.Black)
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }.semantics { paneTitle = "이미지" },
        ) {
            if (img != null) Image(img, "이미지", Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentScale = ContentScale.Fit)
            IconBtn(Ic.Close, "닫기", onDismiss, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp), tint = Color.White)
        }
    }
}

// ── 링크 ──

@Composable
internal fun UrlBlock(b: PageBlock, env: BlockEnv) {
    val url = b.target.orEmpty()
    val short = url.removePrefix("https://").removePrefix("http://")
    CvRow(b.text.ifBlank { short }, onClick = { env.onUrl(url) }, lead = { RowIcon(Ic.Globe) }, desc = short.takeIf { b.text.isNotBlank() }, clickLabel = "링크 열기")
}

// ── 색상 ──

/** 색 하나에 블록 하나: 동그라미 40 · 이름 · 설명. 동그라미를 누르면 색 값(고칠 수 있으면 색 고르기). */
@Composable
internal fun SwatchBlock(b: PageBlock, env: BlockEnv, ctx: RichCtx, edit: Boolean) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val c = Cv.colors
    val color = env.preview?.takeIf { it.first == b.id }?.second ?: b.color
    val name = swatchName(b)
    Box(Modifier.size(40.dp).tap(CircleShape, { env.onColor(b.id) }, label = if (edit) "색 변경" else "색 값 보기", onInk = true).semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        if (color != null) ColorSwatchChip(color, 40.dp, 20.dp) else Box(Modifier.size(40.dp).border(1.dp, c.edge, CircleShape))
    }
    Column(Modifier.weight(1f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RichField(
                "${b.id}:title", b.title.orEmpty(), "색 이름", ctx, env.ed, env.draft.rewound, if (edit) env.lineActs(b.id, "${b.id}:title") { x, v -> x.copy(title = v.ifEmpty { null }) } else null,
                Cv.type.strong, env.onSpot, Modifier.weight(1f), hint = if (edit) "색 이름" else name, keepHint = true,
            )
            if (env.draft.page?.accent == b.id) Text("대표색", style = Cv.type.caption, color = c.sub, maxLines = 1)
        }
        if (b.text.isNotEmpty() || env.ed.active == "${b.id}:title" || env.ed.active == b.id) RichField(
            b.id, b.text, "색 설명", ctx, env.ed, env.draft.rewound, if (edit) env.lineActs(b.id, b.id) { x, v -> x.copy(text = v) } else null,
            Cv.type.caption, env.onSpot, Modifier.fillMaxWidth(), hint = "설명", color = c.sub,
        )
    }
}

internal fun swatchName(b: PageBlock): String = b.title?.trim()?.takeIf { it.isNotEmpty() } ?: "이름 없는 색"

/** 이 페이지에서 색상 블록을 대표색으로 삼을 수 있는지. */
internal fun accentAllowed(p: WikiPage): Boolean = p.kind in Category.AccentKinds

/** 고칠 수 없는 페이지에서 색을 누르면: 색 값과 복사. */
@Composable
internal fun ColorValueSheet(b: PageBlock?, onDismiss: () -> Unit) {
    val last = remember { arrayOf(b) }
    if (b != null) last[0] = b
    val shown = last[0]
    val clipboard = LocalClipboard.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val hex = shown?.color?.let(ColorValues::toHex).orEmpty()
    CvSheet(b != null, onDismiss, shown?.let(::swatchName) ?: "색상") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            shown?.color?.let { ColorSwatchChip(it, 48.dp, 24.dp) }
            Text(hex, Modifier.weight(1f).semantics { contentDescription = hex.toList().joinToString(" ") }, style = Cv.type.item, color = Cv.colors.on)
            SecondaryButton("복사", { scope.launch { runCatching { clipboard.setClipEntry(plainTextClip("색 값", hex)) } }; onDismiss(); notice.show("색 값 복사됨") }, icon = Ic.Copy)
        }
    }
}

// ── 관계도 ──

/** 관계도에서 이 블록이 보일 카드와 선. 좌표는 관계도의 dp 그대로. */
internal class MiniView(val cards: List<MiniCard>, val lines: List<MiniLine>)
internal class MiniCard(val id: String, val page: WikiPage?, val title: String, val x: Float, val y: Float)
internal class MiniLine(val from: String, val to: String, val label: String, val both: Boolean)

/** 범위에 맞는 카드 · 선. 이 페이지 둘레 = 이 페이지의 카드와 곧바로 이어진 카드. */
internal fun nodeView(map: NodeMap?, b: PageBlock, pageId: String, byId: Map<String, WikiPage>, chapter: (String) -> String?): MiniView {
    val none = MiniView(emptyList(), emptyList())
    val canvas = map?.canvas ?: return none
    val center = when (b.scope) {
        PageBlock.ScopeView -> null
        PageBlock.ScopeNode -> b.target?.takeIf { t -> canvas.nodes.any { it.id == t } } ?: return none
        else -> canvas.nodes.firstOrNull { map.sidecar.nodes[it.id]?.pageId == pageId }?.id ?: return none
    }
    val keep = if (center == null) canvas.nodes.map { it.id }.toSet()
    else canvas.edges.filter { it.fromNode == center || it.toNode == center }.flatMap { listOf(it.fromNode, it.toNode) }.toSet() + center
    val cards = canvas.nodes.filter { it.id in keep }.map { n ->
        val info = map.sidecar.nodes[n.id]
        val page = info?.pageId?.let(byId::get)
        MiniCard(n.id, page, page?.title ?: info?.chapterId?.let(chapter) ?: n.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(24) ?: "카드", n.x + n.width / 2f, n.y + n.height / 2f)
    }
    val lines = canvas.edges.filter { it.fromNode in keep && it.toNode in keep }.groupBy { setOf(it.fromNode, it.toNode) to it.label.orEmpty() }
        .map { (k, es) -> es.first().let { e -> MiniLine(e.fromNode, e.toNode, k.second, es.any { it.fromNode == e.toNode && it.toNode == e.fromNode }) } }
    return MiniView(cards, lines)
}

/** 관계도의 한 조각. 누르면 관계도로 간다(여기서는 고치지 않는다). */
@Composable
internal fun GraphBlock(b: PageBlock, env: BlockEnv, tones: Tones) {
    val c = Cv.colors
    val copy = LocalAppCopy.current
    val map by env.store.map.collectAsState()
    val pages by env.store.pages.collectAsState()
    val chapters by env.store.chapters.collectAsState()
    val pageId = env.draft.page?.id.orEmpty()
    val view = remember(map, pages, chapters, b.scope, b.target, pageId) {
        val byId = pages.associateBy { it.id }
        // 장 번호는 보관한 장을 세지 않는다.
        val live = chapters.filter { !it.archived }
        nodeView(map, b, pageId, byId) { id -> live.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { chapterLabel(it, live[it].title) } ?: chapters.firstOrNull { it.id == id }?.title }
    }
    Box(
        Modifier.fillMaxWidth().background(c.side, CardShape).clip(CardShape).tap(CardShape, env.onGraph, label = "${copy.nodes}에서 보기", onInk = true)
            .semantics(mergeDescendants = true) { contentDescription = "${copy.nodes}: ${view.cards.joinToString { it.title }}" },
        contentAlignment = Alignment.Center,
    ) {
        if (view.cards.isEmpty()) Row(Modifier.padding(horizontal = 20.dp, vertical = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RowIcon(Ic.Board)
            Text("${copy.nodes}에 이 페이지 없음", style = Cv.type.note, color = c.sub)
        } else MiniMap(view, env.store, tones)
    }
}

/** 카드를 제 크기로 놓은 다음 폭에 맞게 통째로 줄인다: 서로의 자리와 틈이 관계도와 같다. */
@Composable
private fun MiniMap(view: MiniView, store: ProjectStore, tones: Tones) {
    val c = Cv.colors
    val at = remember(view) { view.cards.withIndex().associate { (i, x) -> x.id to i } }
    var boxes by remember(view) { mutableStateOf<List<Rect>>(emptyList()) }
    val lines = view.lines.filter { it.from in at && it.to in at }
    Layout(
        content = {
            for (x in view.cards) MiniPill(x, store, tones)
            for (l in lines) Text(l.label, Modifier.background(if (l.label.isEmpty()) Color.Transparent else c.side).padding(horizontal = 8.dp).widthIn(max = 160.dp), style = Cv.type.caption, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        modifier = Modifier.clearAndSetSemantics {}.fillMaxWidth().drawBehind {
            if (boxes.size == view.cards.size) for (l in lines) link(boxes[at.getValue(l.from)], boxes[at.getValue(l.to)], l.both, c.edge)
        },
    ) { ms, cons ->
        val loose = Constraints()
        val cards = ms.take(view.cards.size).map { it.measure(loose) }
        val names = ms.drop(view.cards.size).map { it.measure(loose) }
        val pad = 20.dp.toPx()
        val l = view.cards.indices.minOf { view.cards[it].x.dp.toPx() - cards[it].width / 2f }
        val t = view.cards.indices.minOf { view.cards[it].y.dp.toPx() - cards[it].height / 2f }
        val r = view.cards.indices.maxOf { view.cards[it].x.dp.toPx() + cards[it].width / 2f }
        val u = view.cards.indices.maxOf { view.cards[it].y.dp.toPx() + cards[it].height / 2f }
        val wide = cons.maxWidth.toFloat()
        val k = minOf(1f, (wide - pad * 2) / (r - l).coerceAtLeast(1f), (320.dp.toPx() - pad * 2) / (u - t).coerceAtLeast(1f))
        val h = ((u - t) * k + pad * 2).toInt()
        val left = (wide - (r - l) * k) / 2
        fun mid(i: Int) = Offset(left + (view.cards[i].x.dp.toPx() - l) * k, pad + (view.cards[i].y.dp.toPx() - t) * k)
        val now = view.cards.indices.map { i -> mid(i).let { m -> Rect(m.x - cards[i].width * k / 2, m.y - cards[i].height * k / 2, m.x + cards[i].width * k / 2, m.y + cards[i].height * k / 2) } }
        boxes = now
        layout(cons.maxWidth, h) {
            cards.forEachIndexed { i, p -> now[i].let { b -> p.placeWithLayer(b.left.toInt(), b.top.toInt(), 1f) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) } } }
            names.forEachIndexed { j, p ->
                val m = (mid(at.getValue(lines[j].from)) + mid(at.getValue(lines[j].to))) / 2f
                p.placeWithLayer((m.x - p.width * k / 2).toInt(), (m.y - p.height * k / 2).toInt(), 1f) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }
            }
        }
    }
}

@Composable
private fun MiniPill(x: MiniCard, store: ProjectStore, tones: Tones) {
    val c = Cv.colors
    val shape = RoundedCornerShape(28.dp)
    val face = x.page != null && (x.page.kind == Category.Character || x.page.portrait != null)
    Row(
        Modifier.background(c.bg, shape).border(1.dp, c.edge, shape).heightIn(min = 56.dp).widthIn(max = 200.dp).padding(start = 13.dp, end = 17.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (x.page != null) PageMark(x.page, store, tones, size = if (face) 32.dp else 20.dp)
        Column {
            Text(x.title, style = Cv.type.strong, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (x.page != null && x.page.subtitle.isNotBlank()) Text(x.page.subtitle, style = Cv.type.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 두 카드의 가장자리를 잇는 선과 화살표. */
private fun DrawScope.link(a: Rect, b: Rect, both: Boolean, color: Color) {
    val d = b.center - a.center
    val len = hypot(d.x, d.y)
    if (len < 1f) return
    fun rim(r: Rect): Float = minOf(if (d.x == 0f) 1f else r.width / 2 / abs(d.x), if (d.y == 0f) 1f else r.height / 2 / abs(d.y))
    val from = rim(a) + 4.dp.toPx() / len
    val to = 1f - rim(b) - 4.dp.toPx() / len
    if (to <= from) return
    val p = a.center + d * from
    val q = a.center + d * to
    val w = 1.5.dp.toPx()
    drawLine(color, p, q, w, StrokeCap.Round)
    val u = d / len
    val h = 6.dp.toPx()
    fun head(tip: Offset, way: Float) {
        val back = tip - u * (h * way)
        val side = Offset(-u.y, u.x) * (h * 0.6f)
        drawLine(color, tip, back + side, w, StrokeCap.Round)
        drawLine(color, tip, back - side, w, StrokeCap.Round)
    }
    head(q, 1f)
    if (both) head(p, -1f)
}
