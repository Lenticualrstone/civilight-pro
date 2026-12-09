package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import app.civilight.pro.core.ui.ColorSwatchChip
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.NodeRole
import kotlin.math.roundToInt

// 화면보다 큰 캔버스. 패턴 참고(코드 의존 없음): React Flow · Obsidian Canvas의
// 「빈 곳 끌기 = 이동, 오므리기 = 확대, 고른 노드 끌기 = 옮기기」.

/**
 * 보는 자리: 화면(px) = 캔버스(dp) × 밀도 × [scale] + ([tx], [ty]).
 * 끌기 · 오므리기는 이 세 값만 바꾸고, 그림은 graphicsLayer · draw 단계에서만 읽는다(다시 구성하지 않음).
 */
@Stable
internal class Viewport(scale: Float = 1f, tx: Float = 0f, ty: Float = 0f) {
    var scale by mutableFloatStateOf(scale)
    var tx by mutableFloatStateOf(tx)
    var ty by mutableFloatStateOf(ty)

    /** 화면 점 ([cx], [cy])을 기준으로 배율을 바꾼다. */
    fun zoomAt(factor: Float, cx: Float, cy: Float) {
        val ns = (scale * factor).coerceIn(MinScale, MaxScale)
        val f = ns / scale
        tx = cx - (cx - tx) * f
        ty = cy - (cy - ty) * f
        scale = ns
    }

    fun set(s: Float, x: Float, y: Float) { scale = s; tx = x; ty = y }

    /** 캔버스 점 ([wx], [wy])을 화면 가운데에 둔다. */
    fun centerOn(wx: Float, wy: Float, view: IntSize, density: Float, s: Float = scale) {
        set(s, view.width / 2f - wx * density * s, view.height / 2f - wy * density * s)
    }

    fun toWorld(sx: Float, sy: Float, density: Float) = Offset((sx - tx) / (density * scale), (sy - ty) / (density * scale))

    companion object {
        val Saver = listSaver<Viewport, Float>(save = { listOf(it.scale, it.tx, it.ty) }, restore = { Viewport(it[0], it[1], it[2]) })
    }
}

/** 그릴 선 하나. */
internal data class MapEdge(
    val id: String,
    val from: String,
    val to: String,
    val label: String?,
    /** 각주 · 분기에 붙은 선은 점선. */
    val dashed: Boolean,
    val fromSide: String?,
    val toSide: String?,
    /** 같은 두 노드 사이 선이 여럿일 때 휘는 정도(dp). */
    val bend: Float = 0f,
)

private const val Tap = 0
private const val Move = 1
private const val Multi = 2
private const val LongPress = 3

/**
 * 캔버스. 누름은 캔버스 전체에서 한 번에 받아 캔버스 좌표로 판정한다
 * (노드마다 따로 받으면 이동 · 확대와 다툰다).
 * - 고른 노드를 끌면 옮긴다(8dp 격자). 그 밖의 끌기는 이동, 두 손가락은 확대(0.4–2배).
 * - 노드 · 선 가운데를 누르면 고르기, 빈 곳을 누르면 고르기 해제, 빈 곳을 길게 누르면 메모.
 */
@Composable
internal fun MapCanvas(
    nodes: List<MapNode>,
    edges: List<MapEdge>,
    viewport: Viewport,
    selectedId: String?,
    linking: Boolean,
    canEdit: Boolean,
    onViewSize: (IntSize) -> Unit,
    onTapNode: (String) -> Unit,
    onTapEdge: (String) -> Unit,
    onTapEmpty: () -> Unit,
    onLongPressEmpty: (Float, Float) -> Unit,
    onMoveNode: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 화면 이름(copy.nodes · copy.noteMap) — 캔버스 contentDescription에. */
    boardName: String = "노드",
    /** 연결선 굵기 배수(설정 › 화면 효과 › 연결 줄 두께, 보통 = 1). */
    edgeScale: Float = 1f,
    /** 아직 그리지 않을 선(연결 성공 순간 효과가 끝 상태를 보이기 전까지). */
    hiddenEdgeId: String? = null,
) {
    val density = LocalDensity.current.density
    val cs = MaterialTheme.colorScheme
    // 끄는 중이거나 저장을 기다리는 자리(dp). 저장된 자리와 같아지면 지운다.
    val overrides = remember { mutableStateMapOf<String, IntOffset>() }
    LaunchedEffect(nodes) {
        val byId = nodes.associateBy { it.id }
        overrides.keys.toList().forEach { id ->
            val n = byId[id]
            val o = overrides[id]
            if (n == null || o == null || (n.x == o.x && n.y == o.y)) overrides.remove(id)
        }
    }
    val nodesState = rememberUpdatedState(nodes)
    val edgesState = rememberUpdatedState(edges)
    val selState = rememberUpdatedState(selectedId)
    val linkState = rememberUpdatedState(linking)
    val tapNode = rememberUpdatedState(onTapNode)
    val tapEdge = rememberUpdatedState(onTapEdge)
    val tapEmpty = rememberUpdatedState(onTapEmpty)
    val longEmpty = rememberUpdatedState(onLongPressEmpty)
    val moveNode = rememberUpdatedState(onMoveNode)
    val nodeById = remember(nodes) { nodes.associateBy { it.id } }

    fun boxOf(n: MapNode): Box = overrides[n.id]?.let { Box(it.x, it.y, n.w, n.h) } ?: n.rect

    fun curveOf(e: MapEdge, byId: Map<String, MapNode>): Curve? {
        val a = byId[e.from] ?: return null
        val b = byId[e.to] ?: return null
        return curveBetween(boxOf(a), boxOf(b), e.fromSide, e.toSide, e.bend)
    }

    var viewSize by remember { mutableStateOf(IntSize.Zero) }

    // 화면 근처 노드만 그린다(200개 안팎에서도 가볍게). 집합이 바뀔 때만 다시 구성한다.
    val visible by remember(density) {
        derivedStateOf {
            val k = density * viewport.scale
            val l = -viewport.tx / k
            val t = -viewport.ty / k
            val r = l + viewSize.width / k
            val b = t + viewSize.height / k
            val m = 160f
            nodesState.value.filter { n ->
                val bx = boxOf(n)
                bx.x + bx.w >= l - m && bx.x <= r + m && bx.y + bx.h >= t - m && bx.y <= b + m
            }.mapTo(HashSet()) { it.id }
        }
    }

    val gridColor = cs.outlineVariant
    // 잇는 선 · 화살촉 = 라일락(보조). 관계 이름은 남보라([EdgePill]).
    val edgeColor = Cv.colors.subtle
    val path = remember { Path() }
    val arrow = remember { Path() }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { viewSize = it; onViewSize(it) }
            .clearAndSetSemantics { contentDescription = "$boardName 캔버스. 상단 바의 「목록으로 보기」에서 노드와 연결을 읽고 열 수 있어요." }
            .drawBehind {
                val s = viewport.scale
                val tx = viewport.tx
                val ty = viewport.ty
                val k = density * s
                // 점 격자: 화면 좌표로 그려 점 크기는 그대로, 축소하면 간격을 넓힌다.
                var sp = 24f * k
                val minSp = 16.dp.toPx()
                while (sp < minSp) sp *= 2f
                val ox = ((tx % sp) + sp) % sp
                val oy = ((ty % sp) + sp) % sp
                val pts = ArrayList<Offset>()
                var x = ox
                while (x < size.width) {
                    var y = oy
                    while (y < size.height) { pts += Offset(x, y); y += sp }
                    x += sp
                }
                drawPoints(pts, PointMode.Points, gridColor, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)

                // 선: 곡선 하나씩, 굵기는 배율과 상관없이 같게.
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                val thin = Stroke(1.5.dp.toPx() * edgeScale, cap = StrokeCap.Round)
                val thick = Stroke(2.5.dp.toPx() * edgeScale, cap = StrokeCap.Round)
                val thinDash = Stroke(1.5.dp.toPx() * edgeScale, cap = StrokeCap.Round, pathEffect = dash)
                val thickDash = Stroke(2.5.dp.toPx() * edgeScale, cap = StrokeCap.Round, pathEffect = dash)
                val head = 7.dp.toPx()
                val sel = selState.value
                val byId = nodeById
                for (e in edgesState.value) {
                    if (e.id == hiddenEdgeId) continue
                    val c = curveOf(e, byId) ?: continue
                    val q0 = Offset(c.p0.x * k + tx, c.p0.y * k + ty)
                    val q1 = Offset(c.p1.x * k + tx, c.p1.y * k + ty)
                    val q2 = Offset(c.p2.x * k + tx, c.p2.y * k + ty)
                    val q3 = Offset(c.p3.x * k + tx, c.p3.y * k + ty)
                    val minX = minOf(q0.x, q1.x, q2.x, q3.x)
                    val maxX = maxOf(q0.x, q1.x, q2.x, q3.x)
                    val minY = minOf(q0.y, q1.y, q2.y, q3.y)
                    val maxY = maxOf(q0.y, q1.y, q2.y, q3.y)
                    if (maxX < 0 || minX > size.width || maxY < 0 || minY > size.height) continue
                    val strong = sel != null && (e.from == sel || e.to == sel)
                    path.rewind()
                    path.moveTo(q0.x, q0.y)
                    path.cubicTo(q1.x, q1.y, q2.x, q2.y, q3.x, q3.y)
                    drawPath(path, edgeColor, style = if (e.dashed) (if (strong) thickDash else thinDash) else (if (strong) thick else thin))
                    if (!e.dashed) {
                        // 받는 쪽 화살촉(관계의 방향).
                        var d = q3 - q2
                        if (d.getDistance() < 0.01f) d = q3 - q0
                        val len = d.getDistance()
                        if (len > 0.01f) {
                            val u = d / len
                            val pnorm = Offset(-u.y, u.x)
                            val base = q3 - u * head
                            arrow.rewind()
                            arrow.moveTo(q3.x, q3.y)
                            arrow.lineTo(base.x + pnorm.x * head * 0.55f, base.y + pnorm.y * head * 0.55f)
                            arrow.lineTo(base.x - pnorm.x * head * 0.55f, base.y - pnorm.y * head * 0.55f)
                            arrow.close()
                            drawPath(arrow, edgeColor)
                        }
                    }
                }
            }
            .pointerInput(canEdit, density) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val s0 = viewport.scale
                    val w = viewport.toWorld(down.position.x, down.position.y, density)
                    val nodesNow = nodesState.value
                    val hit = hitNode(nodesNow, ::boxOf, w.x, w.y, s0)
                    val byId = nodesNow.associateBy { it.id }
                    val edgeHit = if (hit != null) null else edgesState.value.lastOrNull { e ->
                        val c = curveOf(e, byId)
                        c != null && hitEdgeMid(c.mid, e.label, w.x, w.y, s0)
                    }
                    val dragNode = hit?.takeIf { canEdit && !linkState.value && it.id == selState.value }
                    val slop = viewConfiguration.touchSlop
                    var moved = Offset.Zero

                    // 1단계: 떼기 · 움직이기 · 여러 손가락 · 길게 누르기 중 무엇인지.
                    val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        var r = Tap
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.count { it.pressed } > 1) { ev.changes.forEach { it.consume() }; r = Multi; break }
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) { c?.consume(); r = Tap; break }
                            moved += c.positionChange()
                            // 셸의 서랍(사이드 패널) 끌기 등 바깥이 같은 끌기를 가져가지 않게 먹는다.
                            if (c.positionChanged()) c.consume()
                            if (moved.getDistance() > slop) { r = Move; break }
                        }
                        r
                    } ?: LongPress

                    fun tap() {
                        when {
                            hit != null -> tapNode.value(hit.id)
                            edgeHit != null -> tapEdge.value(edgeHit.id)
                            else -> tapEmpty.value()
                        }
                    }

                    if (first == Tap) { tap(); return@awaitEachGesture }
                    if (first == LongPress && hit == null && edgeHit == null) {
                        if (canEdit && !linkState.value) longEmpty.value(w.x, w.y)
                        // 손을 뗄 때까지 나머지 움직임은 버린다.
                        while (true) {
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { it.consume() }
                            if (ev.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                    }

                    // 2단계: 노드 끌기, 또는 이동 · 확대.
                    var any = first == Move || first == Multi
                    val start = dragNode?.let(::boxOf)
                    var total = Offset.Zero
                    if (dragNode != null && start != null && first == Move) {
                        total = moved / (density * viewport.scale)
                        overrides[dragNode.id] = IntOffset(snap(start.x + total.x), snap(start.y + total.y))
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        if (dragNode != null && start != null) {
                            val c = ev.changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                            val d = c.positionChange()
                            if (d != Offset.Zero) {
                                any = true
                                total += d / (density * viewport.scale)
                                overrides[dragNode.id] = IntOffset(snap(start.x + total.x), snap(start.y + total.y))
                            }
                            c.consume()
                        } else {
                            val zoom = ev.calculateZoom()
                            val pan = ev.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) {
                                any = true
                                viewport.tx += pan.x
                                viewport.ty += pan.y
                                val centroid = ev.calculateCentroid(useCurrent = true)
                                if (zoom != 1f && centroid.isSpecified) viewport.zoomAt(zoom, centroid.x, centroid.y)
                            }
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    }
                    if (dragNode != null && start != null) {
                        val o = overrides[dragNode.id]
                        if (o != null && (o.x != start.x || o.y != start.y)) moveNode.value(dragNode.id, o.x, o.y)
                        else if (o != null && o.x == dragNode.x && o.y == dragNode.y) overrides.remove(dragNode.id)
                        if (!any) tap()
                    } else if (!any) tap()
                }
            },
    ) {
        // 노드 · 이름표 층: 캔버스 좌표 그대로 놓고 층 전체를 옮기고 키운다.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = viewport.tx
                    translationY = viewport.ty
                    scaleX = viewport.scale
                    scaleY = viewport.scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            val shown = visible
            val sel = selectedId
            for (e in edges) {
                if (e.label.isNullOrBlank()) continue
                if (e.from !in shown && e.to !in shown) continue
                key("e-" + e.id) {
                    val strong = sel != null && (e.from == sel || e.to == sel)
                    EdgePill(
                        e.label, strong,
                        Modifier.layout { m, _ ->
                            val p = m.measure(Constraints())
                            layout(p.width, p.height) {
                                val c = curveOf(e, nodeById)
                                if (c != null) p.place((c.mid.x * density - p.width / 2f).roundToInt(), (c.mid.y * density - p.height / 2f).roundToInt())
                            }
                        },
                    )
                }
            }
            for (n in nodes) {
                if (n.id !in shown && n.id != sel && n.id !in overrides) continue
                key(n.id) {
                    NodeView(
                        n, selected = n.id == sel,
                        modifier = Modifier
                            .offset {
                                val o = overrides[n.id]
                                IntOffset(((o?.x ?: n.x) * density).roundToInt(), ((o?.y ?: n.y) * density).roundToInt())
                            }
                            .requiredSize(n.w.dp, n.h.dp),
                    )
                }
            }
        }
    }
}

// ─────────────────────────── 모양 ───────────────────────────

/** 분기 = 마름모. */
internal val Diamond: Shape = GenericShape { s, _ ->
    moveTo(s.width / 2f, 0f)
    lineTo(s.width, s.height / 2f)
    lineTo(s.width / 2f, s.height)
    lineTo(0f, s.height / 2f)
    close()
}

/** 점선 테(내용 위에 그린다). */
internal fun Modifier.dashedBorder(color: Color, width: Dp, shape: Shape) = drawWithContent {
    drawContent()
    val o = shape.createOutline(size, layoutDirection, this)
    drawOutline(o, color, style = Stroke(width.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
}

/**
 * 노드 하나. 역할은 색이 아니라 모양으로 가른다.
 * 문서 = 둥근 카드(분류 아이콘 · 명조 제목) · 장 = 각진 카드(원고 아이콘) · 메모 = 테 없는 글 상자 ·
 * 각주 = 작은 점선 상자 · 분기 = 마름모. 고르면 보라 2dp 테 + 옅은 보라 면.
 */
@Composable
internal fun NodeView(n: MapNode, selected: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val ring = if (selected) Cv.colors.accent else cs.outline
    val ringW = if (selected) 2.dp else 1.dp
    val fill = if (selected) Cv.colors.accentContainer else cs.surface
    when (n.role) {
        NodeRole.Page, NodeRole.Chapter -> {
            val shape = RoundedCornerShape(if (n.role == NodeRole.Chapter) 4.dp else 12.dp)
            val edge = if (n.missing && !selected) Modifier.dashedBorder(cs.outline, 1.dp, shape) else Modifier.border(ringW, ring, shape)
            Row(
                modifier.then(edge).clip(shape).background(fill).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val icon = when {
                    n.missing -> Icons.Outlined.LinkOff
                    n.role == NodeRole.Chapter -> Icons.Outlined.HistoryEdu
                    else -> CvIcons.category(n.iconKey.orEmpty())
                }
                Icon(icon, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 대표색 점 10dp(시안 19 8-2부, 규칙 예외): 칩과 같은 테 규칙. 꺼져 있거나 대표색이 없으면 없음.
                        n.accent?.let { a ->
                            ColorSwatchChip(a, 10.dp, corner = 5.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            n.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp),
                            color = if (n.missing) cs.onSurfaceVariant else cs.onSurface,
                        )
                    }
                    Text(n.sub, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        NodeRole.Footnote -> {
            val shape = RoundedCornerShape(6.dp)
            Box(
                modifier.dashedBorder(ring, if (selected) 2.dp else 1.dp, shape).clip(shape).background(fill).padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(n.title.ifBlank { "빈 각주" }, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = cs.onSurface)
            }
        }
        NodeRole.Branch -> {
            Box(
                modifier.clip(Diamond).background(fill).border(if (selected) 2.dp else 1.5.dp, ring, Diamond),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    n.title.ifBlank { "분기" }, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 34.dp),
                )
            }
        }
        else -> {
            val shape = RoundedCornerShape(8.dp)
            Box(
                modifier.then(if (selected) Modifier.border(2.dp, ring, shape) else Modifier)
                    .clip(shape).background(if (selected) fill else cs.surfaceContainer).padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    n.title.ifBlank { "빈 메모" }, style = MaterialTheme.typography.bodyMedium, overflow = TextOverflow.Ellipsis,
                    color = if (n.title.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                )
            }
        }
    }
}

/** 선 가운데 관계 이름표. */
@Composable
private fun EdgePill(label: String, strong: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(999.dp)
    Text(
        label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium),
        color = Cv.colors.link, maxLines = 1,
        modifier = modifier.background(cs.surface, shape).border(1.dp, Cv.colors.hairline, shape).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
