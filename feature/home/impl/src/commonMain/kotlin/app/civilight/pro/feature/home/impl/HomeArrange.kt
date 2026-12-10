package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.HomeOrder
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * 홈 정리(탐정 시안 홈 「홈 정리」 · home.py `arrange`): 무대를 길게 누르면 줄 목록이 된다.
 * 줄 = 끌기 손잡이 · 썸네일 · 이름 · 메타 · ⋮. 손잡이를 끌거나 줄을 길게 눌러 끌면 순서가 바뀐다 — 든 줄은 먹 테, 놓일 자리는 점선 칸.
 * ⋮ 메뉴와 TalkBack 동작이 같다: 앞으로 옮기기 · 뒤로 옮기기 · 서재에서 보기 · 즐겨찾기에서 빼기. 빼면 「홈에서 뺐어요」 + 「되돌리기」.
 * 나가기 = 완료 · ✕ · 뒤로(바꾼 것은 바로 저장된다). 끝 칸은 흐리게 「늘 맨 끝」.
 */

private val RowH = 72.dp
private val Gap = 8.dp

@Composable
internal fun HomeArrange(items: List<ProjectMeta>, snackbar: SnackbarHostState, onClose: () -> Unit) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val reduced = Cv.reducedMotion
    val ids = items.map { it.id }
    val byId = items.associateBy { it.id }
    var announce by remember { mutableStateOf("") }

    /** 보이는 차례 [next]를 저장한다(가린 · 보관한 즐겨찾기 자리는 그대로 두고, 보이는 것끼리만 바꾼다). */
    fun save(next: List<String>) {
        val saved = app.settings.settings.value.homeOrder
        val shown = next.toSet()
        val slots = saved.withIndex().filter { it.value in shown }.map { it.index }
        val merged = if (slots.size == next.size) saved.toMutableList().also { m -> slots.forEachIndexed { i, at -> m[at] = next[i] } } else next
        app.settings.setHomeOrder(merged)
    }

    fun place(id: String, at: Int) {
        val name = byId[id]?.title ?: return
        announce = "「$name」 — ${at + 1}번째 자리로"
    }

    fun move(id: String, delta: Int) {
        val next = HomeOrder.move(ids, id, delta)
        if (next != ids) { save(next); place(id, next.indexOf(id)) }
    }

    fun remove(meta: ProjectMeta) {
        val before = app.settings.settings.value.homeOrder
        val at = before.indexOf(meta.id)
        scope.launch {
            // 읽기 전용이면 즐겨찾기를 바꿀 수 없다 — 홈 순서도 그대로 두고 안내만.
            if (!app.projects.setFavorite(meta.id, false)) { snackbar.showSnackbar(copy.readOnlyFavorite()); return@launch }
            app.settings.setHomeOrder(HomeOrder.remove(app.settings.settings.value.homeOrder, meta.id))
            val r = snackbar.showSnackbar(
                copy.say("${copy.home}에서 뺐어요", "${copy.home}에서 뺐다."),
                actionLabel = "되돌리기",
                duration = SnackbarDuration.Long,
            )
            if (r == SnackbarResult.ActionPerformed) {
                // 즐겨찾기를 먼저 켜고(홈 목록에 다시 들어옴) 같은 틈에 옛 자리로 돌려 놓는다.
                app.projects.setFavorite(meta.id, true)
                app.settings.setHomeOrder(HomeOrder.insert(app.settings.settings.value.homeOrder, meta.id, if (at < 0) Int.MAX_VALUE else at))
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CvTopBar(
            title = "${copy.home} 정리",
            subtitle = "${copy.favorites} ${items.size}개",
            navigation = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "닫기") } },
            actions = { Button(onClick = onClose, modifier = Modifier.padding(end = 8.dp)) { Text("완료") } },
        )
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 88.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(Gap),
        ) {
            Text(
                copy.say("끌어서 순서를 바꿔요. ${copy.home}에서 이 순서대로 넘겨요.", "끌어서 순서를 바꾸자. ${copy.home}에서 이 순서대로 넘긴다."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            DragList(
                items = items,
                reduced = reduced,
                onDropped = { from, to ->
                    val next = HomeOrder.moveTo(ids, from, to)
                    if (next != ids) { save(next); place(ids[from], to) }
                },
                onMove = ::move,
                onLibrary = { nav.toLibrary() },
                onRemove = ::remove,
            )
            // 끝 칸: 늘 맨 끝(옮길 수 없음).
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .dashedBorder(MaterialTheme.colorScheme.outlineVariant)
                    .semantics { contentDescription = "새 ${copy.project} 칸 — 늘 맨 끝" }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Add, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                Text("새 ${copy.project} 칸 · 늘 맨 끝", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            }
            Text(
                announce,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * 끌어 놓는 목록(줄 높이가 같아 자리 = 끈 거리 ÷ 한 줄). 즐겨찾기는 많지 않아 Lazy 없이 그린다.
 * 든 줄은 손가락을 따라 떠 있고(먹 테 · 그림자), 나머지 줄은 비켜서며, 놓일 자리에 점선 칸.
 */
@Composable
private fun DragList(
    items: List<ProjectMeta>,
    reduced: Boolean,
    onDropped: (from: Int, to: Int) -> Unit,
    onMove: (String, Int) -> Unit,
    onLibrary: () -> Unit,
    onRemove: (ProjectMeta) -> Unit,
) {
    val density = LocalDensity.current
    val stride = with(density) { (RowH + Gap).toPx() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val from = items.indexOfFirst { it.id == dragId }
    val target = if (from < 0) -1 else (from + (dy / stride).roundToInt()).coerceIn(0, items.lastIndex)

    // 끌기 처리는 한 번 만든 뒤 다시 만들지 않으므로 지금 목록 · 콜백은 늘 최신 값으로 읽는다.
    val latestItems by rememberUpdatedState(items)
    val latestDrop by rememberUpdatedState(onDropped)
    fun end() {
        val f = latestItems.indexOfFirst { it.id == dragId }
        if (f >= 0) latestDrop(f, (f + (dy / stride).roundToInt()).coerceIn(0, latestItems.lastIndex))
        dragId = null; dy = 0f
    }

    Box(Modifier.fillMaxWidth().height(RowH * items.size + Gap * (items.size - 1).coerceAtLeast(0))) {
        if (from >= 0) Box(
            Modifier
                .offset { IntOffset(0, (target * stride).roundToInt()) }
                .fillMaxWidth()
                .height(RowH)
                .dashedBorder(MaterialTheme.colorScheme.outline)
                .clearAndSetSemantics { },
        )
        items.forEachIndexed { i, meta ->
            val dragging = meta.id == dragId
            val slot = when {
                from < 0 || dragging -> i
                from < target && i in (from + 1)..target -> i - 1
                target < from && i in target until from -> i + 1
                else -> i
            }
            val y by animateDpAsState(RowH * slot + Gap * slot, if (reduced || dragId == null) snap() else tween(160), label = "줄 자리")
            val drag = Modifier.pointerInput(meta.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragId = meta.id; dy = 0f },
                    onDrag = { c, d -> c.consume(); dy += d.y },
                    onDragEnd = { end() },
                    onDragCancel = { dragId = null; dy = 0f },
                )
            }
            ArrangeRow(
                meta = meta,
                index = i,
                count = items.size,
                lifted = dragging,
                modifier = Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .offset { IntOffset(0, if (dragging) (i * stride + dy).roundToInt() else y.roundToPx()) }
                    .then(drag),
                gripModifier = Modifier.pointerInput(meta.id) {
                    detectDragGestures(
                        onDragStart = { dragId = meta.id; dy = 0f },
                        onDrag = { c, d -> c.consume(); dy += d.y },
                        onDragEnd = { end() },
                        onDragCancel = { dragId = null; dy = 0f },
                    )
                },
                onMove = { d -> onMove(meta.id, d) },
                onLibrary = onLibrary,
                onRemove = { onRemove(meta) },
            )
        }
    }
}

@Composable
private fun ArrangeRow(
    meta: ProjectMeta,
    index: Int,
    count: Int,
    lifted: Boolean,
    modifier: Modifier,
    gripModifier: Modifier,
    onMove: (Int) -> Unit,
    onLibrary: () -> Unit,
    onRemove: () -> Unit,
) {
    val copy = LocalAppCopy.current
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    var menu by remember { mutableStateOf(false) }
    val removeLabel = "${copy.favorites}에서 빼기"
    val actions = buildList {
        if (index > 0) add(CustomAccessibilityAction("앞으로 옮기기") { onMove(-1); true })
        if (index < count - 1) add(CustomAccessibilityAction("뒤로 옮기기") { onMove(1); true })
        add(CustomAccessibilityAction("서재에서 보기") { onLibrary(); true })
        add(CustomAccessibilityAction(removeLabel) { onRemove(); true })
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(RowH)
            .then(if (lifted) Modifier.shadow(6.dp, shape) else Modifier)
            .clip(shape)
            .background(if (lifted) cs.surface else cs.surfaceContainer)
            .border(if (lifted) 1.5.dp else 1.dp, if (lifted) cs.onSurface else Cv.colors.hairline, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = "${meta.title}, ${count}개 가운데 ${index + 1}번째"
                customActions = actions
            }
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(gripModifier.size(44.dp, RowH).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.DragIndicator, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        }
        FramedCover(meta, Modifier.size(40.dp, 54.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(meta.title, style = MaterialTheme.typography.titleSmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(meta.logline.takeIf { it.isNotBlank() }, formatWhen(maxOf(meta.updatedAt, meta.openedAt))).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.clearAndSetSemantics { }) { Icon(Icons.Outlined.MoreVert, null) }
            CvDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("앞으로 옮기기") }, enabled = index > 0, leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) }, onClick = { menu = false; onMove(-1) })
                DropdownMenuItem(text = { Text("뒤로 옮기기") }, enabled = index < count - 1, leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) }, onClick = { menu = false; onMove(1) })
                DropdownMenuItem(text = { Text("서재에서 보기") }, leadingIcon = { Icon(Icons.Outlined.AutoStories, null) }, onClick = { menu = false; onLibrary() })
                HorizontalDivider()
                DropdownMenuItem(text = { Text(removeLabel) }, leadingIcon = { Icon(Icons.Outlined.StarOutline, null) }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

/** 점선 칸(놓일 자리 · 끝 칸). */
private fun Modifier.dashedBorder(color: androidx.compose.ui.graphics.Color): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        cornerRadius = CornerRadius(14.dp.toPx()),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
