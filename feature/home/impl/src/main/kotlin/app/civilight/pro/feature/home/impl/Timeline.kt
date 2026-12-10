package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eventComparator
import app.civilight.pro.core.ui.eventYearLabel

/*
 * 연표 = 사건 분류 페이지(시안 16 3부). 따로 만드는 연표 없이 사건 문서의 「때」를 모아 세로 목록으로.
 * 왼쪽 금빛 연도(같은 해는 한 번만), 가운데 가는 선과 점(큰 사건 금 점 · 속한 사건 회색 점),
 * 오른쪽 이름 · 대신 보일 글(금 작은 글) · 한 줄 · 「속한 사건 · ○○」. 연도가 없는 사건은 맨 아래 「때 모름」.
 * 순서는 같은 해(또는 「때 모름」) 안에서만 꾹 눌러 끌어 바꾼다. 다른 해로 옮기려면 문서의 때를 고친다.
 */

private val YearColumn = 76.dp
private val LineColumn = 20.dp

/** 연표 한 묶음: 같은 연도(null = 때 모름)의 사건들(순서대로). */
private class YearGroup(val year: Int?, val items: List<WikiPage>)

@Composable
internal fun Timeline(
    items: List<WikiPage>,
    all: List<WikiPage>,
    selectedId: String?,
    canReorder: Boolean,
    contentPadding: PaddingValues,
    onOpen: (WikiPage) -> Unit,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val byId = remember(all) { all.associateBy { it.id } }
    val groups = remember(items) {
        items.sortedWith(eventComparator()).groupBy { it.time?.year }.map { (y, l) -> YearGroup(y, l) }
    }
    val haptic = LocalHapticFeedback.current
    val copy = LocalAppCopy.current
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    // 꾹 눌러 끈 뒤 손을 뗄 때 문서가 열리지 않게: 끌기가 끝난 때를 기억한다.
    var dragEndedAt by remember { mutableLongStateOf(0L) }
    val tops = remember { mutableStateMapOf<String, Float>() }
    val heights = remember { mutableStateMapOf<String, Int>() }
    val groupsRef = rememberUpdatedState(groups)
    val onReorderRef = rememberUpdatedState(onReorder)

    /** 끈 사건을 같은 묶음 안 새 자리에 놓는다. 가운데 높이가 다른 줄 가운데보다 아래면 그 뒤로. */
    fun drop() {
        val id = dragId ?: return
        val dy = dragDy
        dragEndedAt = android.os.SystemClock.uptimeMillis()
        dragId = null
        dragDy = 0f
        val g = groupsRef.value.firstOrNull { gr -> gr.items.any { it.id == id } } ?: return
        val ids = g.items.map { it.id }
        val center = (tops[id] ?: return) + (heights[id] ?: 0) / 2f + dy
        val others = ids.filter { it != id }
        val index = others.count { o -> ((tops[o] ?: 0f) + (heights[o] ?: 0) / 2f) < center }
        val next = others.toMutableList().apply { add(index, id) }
        if (next != ids) onReorderRef.value(next)
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(contentPadding)) {
        groups.forEachIndexed { gi, g ->
            if (g.year == null) UnknownHeader(first = gi == 0)
            val reorderable = canReorder && g.items.size > 1
            g.items.forEachIndexed { i, e ->
                val lifted = dragId == e.id
                TimelineRow(
                    page = e,
                    yearText = if (i == 0 && g.year != null) eventYearLabel(g.year, g.items.first().time?.approx == true) else null,
                    parent = e.affiliation?.let(byId::get)?.takeIf { it.kind == e.kind },
                    selected = e.id == selectedId,
                    lifted = lifted,
                    lastInList = gi == groups.lastIndex && i == g.items.lastIndex,
                    modifier = Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) dragDy else 0f }
                        .onGloballyPositioned { c ->
                            if (!lifted) tops[e.id] = c.positionInRoot().y
                            heights[e.id] = c.size.height
                        }
                        .then(
                            if (reorderable) Modifier.pointerInput(e.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        dragId = e.id
                                        dragDy = 0f
                                    },
                                    onDrag = { change, amount -> change.consume(); dragDy += amount.y },
                                    onDragEnd = { drop() },
                                    onDragCancel = { dragId = null; dragDy = 0f; dragEndedAt = android.os.SystemClock.uptimeMillis() },
                                )
                            } else Modifier,
                        ),
                    onClick = { if (dragId == null && android.os.SystemClock.uptimeMillis() - dragEndedAt > 300) onOpen(e) },
                )
            }
        }
        if (canReorder && groups.any { it.items.size > 1 }) Text(
            copy.say(
                "같은 해 안의 순서는 길게 눌러 끌어 바꿔요. 다른 해로 옮기려면 문서의 ${copy.time.eulReul()} 편집하세요.",
                "같은 해 안의 순서는 길게 눌러 끌어 맞춘다. 다른 해로 옮기려면 문서의 ${copy.time.eulReul()} 고쳐 보자.",
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun UnknownHeader(first: Boolean) {
    val copy = LocalAppCopy.current
    Column(Modifier.padding(top = if (first) 4.dp else 20.dp, bottom = 4.dp)) {
        Text(
            copy.timeUnknown,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp).semantics { heading() },
        )
        HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun TimelineRow(
    page: WikiPage,
    yearText: String?,
    parent: WikiPage?,
    selected: Boolean,
    lifted: Boolean,
    lastInList: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val mark = Cv.colors.mark
    val line = Cv.colors.hairline
    val dot = if (parent == null) mark else cs.onSurfaceVariant
    val known = page.time?.year != null
    Row(
        modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .then(if (lifted) Modifier.shadow(6.dp, RoundedCornerShape(12.dp)).background(cs.surface, RoundedCornerShape(12.dp)) else Modifier)
            .then(if (selected) Modifier.background(Cv.colors.accentContainer, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "${page.title} 문서 열기", onClick = onClick)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 왼쪽: 연도(같은 해는 첫 줄에만). 금 = 「번호 · 차례」 역할.
        Box(Modifier.width(YearColumn).padding(top = 14.dp, end = 6.dp), contentAlignment = Alignment.TopEnd) {
            if (yearText != null) Text(
                yearText,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = mark, maxLines = 1, softWrap = false,
            )
        }
        // 가운데: 가는 선과 점. 「때 모름」은 선 없이 점만.
        Canvas(Modifier.width(LineColumn).fillMaxHeight()) {
            val x = size.width / 2f
            val cy = 22.dp.toPx()
            if (known) drawLine(line, Offset(x, 0f), Offset(x, if (lastInList) cy else size.height), strokeWidth = 1.5.dp.toPx())
            drawCircle(dot, radius = if (parent == null) 5.dp.toPx() else 4.dp.toPx(), center = Offset(x, cy))
        }
        // 오른쪽: 이름 · 대신 보일 글 · 한 줄 · 속한 사건.
        Column(
            Modifier.weight(1f).padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(page.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            page.time?.text?.trim()?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = mark, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (page.subtitle.isNotBlank()) Text(
                page.subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (parent != null) Text(
                "${copy.parentEvent} · ${parent.title}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
