package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.model.PageBlock

/** 블록 메뉴에서 고른 것(화면이 처리: 사진 고르기 · 블록 넣기 판 · 지우기 확인). */
internal sealed interface BlockCommand {
    data class InsertBelow(val blockId: String) : BlockCommand
    data class ReplacePhoto(val blockId: String) : BlockCommand
    data class Recrop(val blockId: String) : BlockCommand
    data class ChangeScope(val blockId: String) : BlockCommand
    data class Delete(val blockId: String) : BlockCommand
    /** 시안지 색 고르기(칩을 누른 것과 같음 — 잠긴 문서에서도 바로). */
    data class ChangeColor(val blockId: String) : BlockCommand
    /** 대표색으로 정하기(블록 id) · 해제(null). */
    data class SetAccent(val blockId: String?) : BlockCommand
}

/**
 * 본문 블록 목록. 꾹 누르면 블록이 살짝 들리고(진동) 메뉴, 누른 채 움직이면 메뉴가 닫히고 끌기.
 * 섹션 제목을 들면 그 섹션(다음 같은 단계 제목 전까지)이 통째로 움직이고 섹션 사이에만 놓인다.
 * 밀기 · ⋮ 없음.
 */
@Composable
internal fun BlockList(c: BlockCtx, canEdit: Boolean, locked: Boolean, onCommand: (BlockCommand) -> Unit) {
    val all = c.env.page.blocks
    val shown = remember(all, c.hidden) { visibleBlocks(all).filter { it.id !in c.hidden } }
    val haptic = LocalHapticFeedback.current
    var menuFor by remember { mutableStateOf<String?>(null) }
    var changeOpen by remember { mutableStateOf(false) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val tops = remember { mutableStateMapOf<String, Float>() }
    val heights = remember { mutableStateMapOf<String, Int>() }
    val accent = Cv.colors.accent
    // 몸짓 콜백은 한 번 만들어 두므로 목록은 늘 최신 것을 읽는다.
    val allRef = androidx.compose.runtime.rememberUpdatedState(all)

    // 끄는 블록(제목이면 범위)의 id들
    val dragSet: Set<String> = remember(dragId, all) {
        val id = dragId ?: return@remember emptySet()
        val i = all.indexOfFirst { it.id == id }
        if (i < 0) emptySet() else headingRange(all, i).map { all[it].id }.toSet()
    }

    /** 끄는 블록 가운데 높이와 가장 가까운 놓을 자리(전체 목록 번호)와 그 선 높이. */
    fun dropTarget(): Pair<Int, Float>? {
        val all = allRef.value
        val id = dragId ?: return null
        val i = all.indexOfFirst { it.id == id }
        if (i < 0) return null
        val range = headingRange(all, i)
        val first = all[range.first].id
        val last = all[range.last].id
        val top = (tops[first] ?: return null) + dragDy
        val bottom = (tops[last] ?: return null) + (heights[last] ?: 0) + dragDy
        val center = (top + bottom) / 2f
        val slots = dropSlots(all, i).mapNotNull { s ->
            val y = if (s < all.size) tops[all[s].id] else all.lastOrNull()?.let { l -> tops[l.id]?.plus(heights[l.id] ?: 0) }
            y?.let { s to it }
        }
        return slots.minByOrNull { kotlin.math.abs(it.second - center) }
    }

    val target = if (dragId != null) dropTarget() else null

    Column(
        Modifier.fillMaxWidth().drawWithContent {
            drawContent()
            target?.let { (_, y) ->
                drawLine(accent, Offset(0f, y - 6.dp.toPx()), Offset(size.width, y - 6.dp.toPx()), strokeWidth = 3.dp.toPx())
            }
        },
    ) {
        shown.forEachIndexed { index, b ->
            // 이어진 시안지는 한 장처럼 붙는다(사이 틈 없음, 절취선). 그 밖의 블록 사이는 12dp.
            val prev = shown.getOrNull(index - 1)
            val next = shown.getOrNull(index + 1)
            val isSwatch = b.shownType == PageBlock.Swatch
            val joinTop = isSwatch && prev?.shownType == PageBlock.Swatch
            val joinBottom = isSwatch && next?.shownType == PageBlock.Swatch
            val lifted = menuFor == b.id || b.id in dragSet
            val actions = remember(b.id, canEdit) {
                BlockActions(
                    onLong = {
                        if (canEdit) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            changeOpen = false
                            menuFor = b.id
                        }
                    },
                    onDragStart = { if (canEdit) { menuFor = null; dragId = b.id; dragDy = 0f } },
                    onDrag = { dy -> if (dragId != null) dragDy += dy },
                    onRelease = { dragged ->
                        if (dragged && dragId != null) {
                            val t = dropTarget()
                            val id = dragId!!
                            dragId = null
                            dragDy = 0f
                            if (t != null) c.env.draft.editBlocks { l ->
                                val i = l.indexOfFirst { it.id == id }
                                if (i < 0) l else moveToSlot(l, i, t.first)
                            }
                        }
                    },
                )
            }
            Box(
                Modifier
                    .padding(top = if (index == 0 || joinTop) 0.dp else 12.dp)
                    .fillMaxWidth()
                    .onPlaced { tops[b.id] = it.positionInParent().y; heights[b.id] = it.size.height }
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        if (b.id in dragSet) translationY = dragDy
                        if (lifted) {
                            shadowElevation = 8.dp.toPx()
                            scaleX = 1.01f; scaleY = 1.01f
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                            clip = false
                        }
                    },
            ) {
                BlockView(b, c, actions, joinTop = joinTop, joinBottom = joinBottom)
                CvDropdownMenu(expanded = menuFor == b.id, onDismissRequest = { menuFor = null; changeOpen = false }) {
                    BlockMenuItems(
                        b = b, c = c, locked = locked, changeOpen = changeOpen,
                        onChange = { changeOpen = true },
                        close = { menuFor = null; changeOpen = false },
                        onCommand = onCommand,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockMenuItems(
    b: PageBlock,
    c: BlockCtx,
    locked: Boolean,
    changeOpen: Boolean,
    onChange: () -> Unit,
    close: () -> Unit,
    onCommand: (BlockCommand) -> Unit,
) {
    val copy = LocalAppCopy.current
    val all = c.env.page.blocks
    val i = all.indexOfFirst { it.id == b.id }
    val t = b.shownType
    if (changeOpen) {
        for (to in listOf(PageBlock.Paragraph, PageBlock.Section, PageBlock.Subsection, PageBlock.Quote, PageBlock.Callout)) {
            DropdownMenuItem(
                text = { Text(blockTypeName(to, copy)) },
                leadingIcon = { Icon(blockTypeIcon(to), null) },
                enabled = to != t,
                onClick = { close(); c.env.draft.editBlock(b.id) { changeType(it, to) } },
            )
        }
        return
    }
    if (locked && t != PageBlock.Node && t != PageBlock.Link) DropdownMenuItem(
        text = { Text("이 블록 편집") },
        leadingIcon = { Icon(Icons.Outlined.Edit, null) },
        onClick = {
            close()
            c.editor.lockedEdit = b.id
            // 시안지는 이름 칸부터.
            c.editor.focus(if (t == PageBlock.Swatch) "${b.id}:title" else b.id, null)
        },
    )
    when (t) {
        PageBlock.Image -> {
            DropdownMenuItem(text = { Text("이미지 변경") }, leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) }, onClick = { close(); onCommand(BlockCommand.ReplacePhoto(b.id)) })
            DropdownMenuItem(text = { Text("다시 자르기") }, leadingIcon = { Icon(Icons.Outlined.Crop, null) }, onClick = { close(); onCommand(BlockCommand.Recrop(b.id)) })
        }
        PageBlock.Node -> DropdownMenuItem(text = { Text("범위 변경") }, leadingIcon = { Icon(Icons.Outlined.Hub, null) }, onClick = { close(); onCommand(BlockCommand.ChangeScope(b.id)) })
        // 링크 줄은 글 블록으로 바꾸지 않는다(주소를 잃지 않게).
        PageBlock.Link -> Unit
        // 시안지: 색 변경 + (인물 · 국가 · 세력 문서) 대표색으로 정하기 / 대표색 해제. 글 블록으로 바꾸지 않는다(색을 잃지 않게).
        PageBlock.Swatch -> {
            DropdownMenuItem(text = { Text("색 변경") }, leadingIcon = { Icon(SwatchIcon, null) }, onClick = { close(); onCommand(BlockCommand.ChangeColor(b.id)) })
            if (accentAllowed(c.env.page, c.noteMode)) {
                if (c.env.page.accent == b.id) DropdownMenuItem(
                    text = { Text("대표색 해제") },
                    leadingIcon = { Icon(Icons.Outlined.StarOutline, null) },
                    onClick = { close(); onCommand(BlockCommand.SetAccent(null)) },
                ) else DropdownMenuItem(
                    text = { Text("대표색으로 정하기") },
                    leadingIcon = { Icon(Icons.Outlined.StarOutline, null, tint = Cv.colors.subtle) },
                    enabled = b.color != null,
                    onClick = { close(); onCommand(BlockCommand.SetAccent(b.id)) },
                )
            }
        }
        else -> DropdownMenuItem(text = { Text("유형 변경") }, leadingIcon = { Icon(Icons.Outlined.SwapHoriz, null) }, onClick = onChange)
    }
    val up = if (i >= 0) moveStep(all, i, up = true) else null
    val down = if (i >= 0) moveStep(all, i, up = false) else null
    DropdownMenuItem(text = { Text("위로") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) }, enabled = up != null,
        onClick = { close(); up?.let { l -> c.env.draft.editBlocks { l } } })
    DropdownMenuItem(text = { Text("아래로") }, leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) }, enabled = down != null,
        onClick = { close(); down?.let { l -> c.env.draft.editBlocks { l } } })
    DropdownMenuItem(text = { Text("아래에 블록 넣기") }, leadingIcon = { Icon(Icons.Outlined.AddBox, null) }, onClick = { close(); onCommand(BlockCommand.InsertBelow(b.id)) })
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
        onClick = { close(); onCommand(BlockCommand.Delete(b.id)) },
    )
}
