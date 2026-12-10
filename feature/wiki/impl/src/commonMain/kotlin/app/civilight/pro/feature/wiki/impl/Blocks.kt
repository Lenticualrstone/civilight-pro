package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.NodeMap
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.ui.rememberProjectImage

/** 블록 하나를 그릴 때 필요한 것. */
internal class BlockCtx(
    val env: PageEnv,
    val editor: EditorState,
    val rich: RichCtx,
    /** 이 블록을 지금 고칠 수 있는지(풀린 문서이거나 잠긴 문서에서 「이 블록 고치기」). */
    val editable: (PageBlock) -> Boolean,
    val numbers: Map<String, String>,
    val revealed: Set<String>,
    val onReveal: (String) -> Unit,
    val onNote: (String) -> Unit,
    val onEnlarge: (String) -> Unit,
    val onOpenNodes: () -> Unit,
    val map: NodeMap?,
    /** 제목 아래 블록이 있는지(접기 단추). */
    val hasContent: (Int) -> Boolean,
    /** 블록 순서(전체 목록에서의 번호). */
    val indexOf: (String) -> Int,
    /** 그리지 않을 블록(잠근 사건 문서의 빈 섹션). */
    val hidden: Set<String> = emptySet(),
    /** 빈 문단에 흐리게 보일 템플릿 도움말(블록 id → 글). */
    val hints: Map<String, String> = emptyMap(),
    /** 조사 노트의 메모: 첫 블록이 제목(굵은 명조), 붙여 넣은 주소는 링크 줄로. */
    val noteMode: Boolean = false,
    /** 색 고르기 시트를 움직이는 동안 보일 시안지 색(블록 id → 색). 저장 전 미리보기. */
    val swatchPreview: Pair<String, Long>? = null,
    /** 시안지 칩 누름(고칠 수 있을 때): 색 고르기 시트 열기. */
    val onSwatchColor: (String) -> Unit = {},
)

internal fun PageDraft.editBlock(id: String, typing: Boolean = false, change: (PageBlock) -> PageBlock) =
    edit(typing) { p -> p.copy(blocks = p.blocks.map { if (it.id == id) change(it) else it }) }

internal fun PageDraft.editBlocks(change: (List<PageBlock>) -> List<PageBlock>) =
    edit { p -> p.copy(blocks = change(p.blocks)) }

/** 콜아웃 종류마다 색 · 아이콘 · 이름. 색은 왼쪽 선과 아이콘에만. */
@Composable
internal fun calloutLook(kind: String?): Triple<Color, ImageVector, String> {
    val copy = LocalAppCopy.current
    return when (kind) {
        PageBlock.Warn -> Triple(Cv.colors.markLine, Icons.Outlined.ErrorOutline, copy.calloutWarn)
        PageBlock.Todo -> Triple(Cv.colors.accent, Icons.Outlined.HelpOutline, copy.calloutOpen)
        else -> Triple(Cv.colors.link, Icons.Outlined.Info, copy.calloutNote)
    }
}

/** 블록 하나. 종류마다 읽기 모양 · 편집 모양. */
@Composable
internal fun BlockView(
    b: PageBlock,
    c: BlockCtx,
    actions: BlockActions,
    modifier: Modifier = Modifier,
    /** 시안지: 바로 위 · 아래도 시안지면 한 장처럼 붙인다(사이는 절취선). */
    joinTop: Boolean = false,
    joinBottom: Boolean = false,
) {
    val editable = c.editable(b)
    when (b.shownType) {
        PageBlock.Swatch -> SwatchBlock(b, c, editable, actions, joinTop, joinBottom, modifier)
        PageBlock.Section, PageBlock.Subsection -> HeadingBlock(b, c, editable, actions, modifier)
        PageBlock.Quote -> QuoteBlock(b, c, editable, actions, modifier)
        PageBlock.Callout -> CalloutBlock(b, c, editable, actions, modifier)
        PageBlock.Image -> ImageBlock(b, c, editable, actions, modifier)
        PageBlock.Node -> NodeBlock(b, c, actions, modifier)
        PageBlock.Link -> LinkBlock(b, actions, modifier)
        else -> ParagraphBlock(b, c, editable, actions, modifier)
    }
}

/** 주소만 있는 글인지(붙여 넣은 주소 → 링크 줄). */
private val UrlOnly = Regex("""^https?://\S+$""")

/**
 * 링크 줄(조사 노트 메모, 시안 17 2부): 지구 표시 · 이름 · 주소. 누르면 브라우저로, 꾹 = 블록 메뉴.
 * 이름이 없으면 주소만.
 */
@Composable
private fun LinkBlock(b: PageBlock, actions: BlockActions, modifier: Modifier) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val url = b.target.orEmpty()
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Cv.colors.hairline),
        color = cs.surface,
        // 누름 · 꾹 · 끌기를 한 곳에서 가른다(안쪽 clickable을 따로 두면 꾹 뒤 손을 뗄 때 브라우저도 열림).
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(actions, url) {
                blockGestures(
                    onTap = { runCatching { uri.openUri(url) } },
                    onLong = actions.onLong, onDragStart = actions.onDragStart, onDrag = actions.onDrag, onRelease = actions.onRelease,
                )
            }
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Button
                onClick(label = "링크 열기") { runCatching { uri.openUri(url) }; true }
            },
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Public, null, tint = cs.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                if (b.text.isNotBlank()) Text(b.text, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    url.removePrefix("https://").removePrefix("http://"),
                    style = MaterialTheme.typography.bodySmall, color = Cv.colors.link,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 읽기 모양 글(잠긴 문서): 링크 · 각주 · 스포일러를 누를 수 있다. 꾹 = 메뉴. */
@Composable
internal fun ReadText(b: PageBlock, text: String, c: BlockCtx, style: TextStyle, actions: BlockActions, modifier: Modifier = Modifier) {
    val revealed = remember(c.revealed, b.id) { c.revealed.filter { it.startsWith("${b.id}#") }.map { it.substringAfter('#').toInt() }.toSet() }
    val annotated = remember(text, c.rich, revealed) {
        readAnnotated(text, c.rich, revealed, onOpenPage = c.env.open, onNote = c.onNote, onSpoiler = { n -> c.onReveal("${b.id}#$n") })
    }
    Text(annotated, style = style, modifier = modifier.blockPress(actions))
}

internal fun Modifier.blockPress(actions: BlockActions): Modifier = pointerInput(actions) {
    blockGestures(onTap = null, onLong = actions.onLong, onDragStart = actions.onDragStart, onDrag = actions.onDrag, onRelease = actions.onRelease)
}

/** 다음 칸(엔터 · 다음)으로: 바로 아래가 문단이면 거기로, 아니면 빈 문단을 넣는다. */
internal fun nextParagraph(b: PageBlock, c: BlockCtx) {
    val blocks = c.env.page.blocks
    val i = blocks.indexOfFirst { it.id == b.id }
    val next = blocks.getOrNull(i + 1)
    if (next != null && next.shownType == PageBlock.Paragraph) { c.editor.focus(next.id, 0); return }
    val nb = PageBlock(app.civilight.pro.core.model.Ids.pageBlock(), PageBlock.Paragraph)
    c.env.draft.editBlocks { l -> l.toMutableList().apply { add(i + 1, nb) } }
    c.editor.focus(nb.id, 0)
}

/** 빈 문단에서 지우기: 문단을 빼고 앞 블록 끝으로(내용이 없어 확인 없이). */
private fun removeEmpty(b: PageBlock, c: BlockCtx) {
    val blocks = c.env.page.blocks
    val i = blocks.indexOfFirst { it.id == b.id }
    if (i <= 0 || blocks.size <= 1) return
    val prev = blocks.subList(0, i).lastOrNull { it.shownType in PageBlock.TextTypes }
    c.env.draft.editBlocks { l -> l.filter { it.id != b.id } }
    if (prev != null) c.editor.focus(prev.id, null) else c.editor.activeField = null
}

@Composable
private fun ParagraphBlock(b: PageBlock, c: BlockCtx, editable: Boolean, actions: BlockActions, modifier: Modifier) {
    // 메모의 첫 블록 = 제목(제목 칸 없음, 시안 17).
    val isTitle = c.noteMode && c.indexOf(b.id) == 0
    val style = if (isTitle) MaterialTheme.typography.headlineSmall.copy(fontFamily = app.civilight.pro.core.designsystem.SerifFamily, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    else MaterialTheme.typography.bodyLarge
    if (editable) BlockField(
        field = b.id, blockId = b.id, value = b.text,
        onValue = { v ->
            // 메모: 빈 문단에 주소만 붙여 넣으면 링크 줄로 바꾸고 아래 빈 문단에 커서(제목 줄은 그대로).
            if (c.noteMode && !isTitle && b.text.isEmpty() && UrlOnly.matches(v.trim())) {
                val nb = PageBlock(app.civilight.pro.core.model.Ids.pageBlock(), PageBlock.Paragraph)
                c.env.draft.editBlocks { l ->
                    val i = l.indexOfFirst { it.id == b.id }
                    l.toMutableList().apply {
                        if (i >= 0) { set(i, PageBlock(b.id, PageBlock.Link, target = v.trim())); add(i + 1, nb) }
                    }
                }
                c.editor.focus(nb.id, 0)
            } else c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v) }
        },
        ctx = c.rich, editor = c.editor, style = style,
        placeholder = when {
            isTitle -> "첫 줄이 제목"
            else -> c.hints[b.id] ?: if (c.env.page.blocks.size <= 2) (if (c.noteMode) "여기에 쓰기" else "여기에 쓰기 · [[로 링크") else null
        },
        onEmptyBackspace = { removeEmpty(b, c) },
        actions = actions,
        modifier = modifier.fillMaxWidth().heightIn(min = 28.dp),
    ) else ReadText(b, b.text, c, style, actions, modifier.fillMaxWidth())
}

@Composable
private fun HeadingBlock(b: PageBlock, c: BlockCtx, editable: Boolean, actions: BlockActions, modifier: Modifier) {
    val section = b.shownType == PageBlock.Section
    val style = if (section) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium
    val no = c.numbers[b.id].orEmpty()
    val idx = c.indexOf(b.id)
    val canFold = c.hasContent(idx)
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(top = if (section) 10.dp else 4.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { heading(); if (canFold) stateDescription = if (b.folded) "접힘" else "펼침" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$no.", style = style, color = if (section) cs.onSurface else cs.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
            if (editable) BlockField(
                field = b.id, blockId = b.id, value = b.text,
                onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v.replace('\n', ' ')) } },
                ctx = c.rich, editor = c.editor, style = style, singleLine = true,
                placeholder = if (section) "섹션 제목" else "소제목",
                onNext = { nextParagraph(b, c) },
                actions = actions, formatting = false,
                modifier = Modifier.weight(1f),
            ) else ReadText(b, b.text.ifBlank { "제목 없음" }, c, style, actions, Modifier.weight(1f))
            if (canFold) IconButton(onClick = { c.env.draft.editBlock(b.id) { it.copy(folded = !it.folded) } }) {
                Icon(if (b.folded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess, if (b.folded) "펼치기" else "접기", tint = cs.onSurfaceVariant)
            }
        }
        if (section) Hairline()
    }
}

@Composable
private fun QuoteBlock(b: PageBlock, c: BlockCtx, editable: Boolean, actions: BlockActions, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = SerifFamily)
    val small = MaterialTheme.typography.bodyMedium
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).blockPressIf(!editable, actions)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(cs.onSurfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (editable) {
                BlockField(
                    field = b.id, blockId = b.id, value = b.text,
                    onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v) } },
                    ctx = c.rich, editor = c.editor, style = style, placeholder = "인용할 글", actions = actions,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("— ", style = small, color = cs.onSurfaceVariant)
                    BlockField(
                        field = "${b.id}:source", blockId = b.id, value = b.source.orEmpty(),
                        onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(source = v.ifBlank { null }) } },
                        ctx = c.rich, editor = c.editor, style = small.copy(color = cs.onSurfaceVariant), singleLine = true,
                        placeholder = "출처 (선택)", actions = actions, formatting = false, modifier = Modifier.weight(1f),
                    )
                }
            } else {
                ReadText(b, b.text, c, style, actions)
                b.source?.takeIf { it.isNotBlank() }?.let { Text("— $it", style = small, color = cs.onSurfaceVariant) }
            }
        }
    }
}

private fun Modifier.blockPressIf(on: Boolean, actions: BlockActions) = if (on) blockPress(actions) else this

@Composable
private fun CalloutBlock(b: PageBlock, c: BlockCtx, editable: Boolean, actions: BlockActions, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val (color, icon, kindName) = calloutLook(b.kind)
    // 읽을 때 접어 둔 콜아웃: 제목만, 누르면 편다(이 화면에서만, 저장하지 않음).
    var open by rememberSaveable(b.id) { mutableStateOf(false) }
    val folded = !editable && b.folded && !open
    Surface(
        color = cs.surfaceContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(color))
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 36.dp)) {
                    // 표식(아이콘): 편집 중이면 누르면 막대 위에 종류 칸.
                    Box(
                        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                            .then(if (editable) Modifier.clickable(role = Role.Button, onClickLabel = "콜아웃 종류 변경") { c.editor.popup = Popup.CalloutKind(b.id) } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, kindName, tint = color, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(4.dp))
                    if (editable) BlockField(
                        field = "${b.id}:title", blockId = b.id, value = b.title.orEmpty(),
                        onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(title = v.ifBlank { null }) } },
                        ctx = c.rich, editor = c.editor, style = MaterialTheme.typography.titleSmall, singleLine = true,
                        placeholder = "$kindName · 제목 (선택)", actions = actions, formatting = false,
                        onNext = { c.editor.focus(b.id, null) },
                        modifier = Modifier.weight(1f),
                    ) else Row(
                        Modifier.weight(1f).heightIn(min = 36.dp)
                            .then(if (b.folded) Modifier.clickable(role = Role.Button, onClickLabel = if (open) "접기" else "펼치기") { open = !open } else Modifier)
                            .blockPress(actions),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(b.title?.takeIf { it.isNotBlank() } ?: kindName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (b.folded) Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = cs.onSurfaceVariant)
                    }
                }
                if (!folded) {
                    if (editable) BlockField(
                        field = b.id, blockId = b.id, value = b.text,
                        onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v) } },
                        ctx = c.rich, editor = c.editor, style = MaterialTheme.typography.bodyMedium, placeholder = "내용", actions = actions,
                        modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
                    ) else ReadText(b, b.text, c, MaterialTheme.typography.bodyMedium, actions, Modifier.fillMaxWidth().padding(start = 40.dp))
                }
            }
        }
    }
}

@Composable
private fun ImageBlock(b: PageBlock, c: BlockCtx, editable: Boolean, actions: BlockActions, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val img = rememberProjectImage(c.env.store, b.image)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .pointerInput(b.id, b.image, actions) {
                    // 누르면 크게 보기(고치지 않음), 꾹 = 메뉴.
                    blockGestures(
                        onTap = { b.image?.let(c.onEnlarge) },
                        onLong = actions.onLong, onDragStart = actions.onDragStart, onDrag = actions.onDrag, onRelease = actions.onRelease,
                    )
                },
        ) {
            if (img != null) Image(img, b.text.ifBlank { "이미지" }, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
            else Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(cs.surfaceContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Image, "이미지를 찾을 수 없음", tint = cs.onSurfaceVariant)
            }
        }
        if (editable) BlockField(
            field = b.id, blockId = b.id, value = b.text,
            onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v.replace('\n', ' ')) } },
            ctx = c.rich, editor = c.editor, style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center),
            singleLine = true, placeholder = "캡션 (한 줄)", actions = actions, formatting = false,
            modifier = Modifier.fillMaxWidth(),
        ) else if (b.text.isNotBlank()) Text(b.text, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ─────────────────────────── 노드 창 ───────────────────────────

/** 노드 블록: 읽기 전용 창 + 「노드 화면에서 열기」. 누르거나 끌어도 맵은 바뀌지 않는다. */
@Composable
private fun NodeBlock(b: PageBlock, c: BlockCtx, actions: BlockActions, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val view = remember(c.map, b.scope, b.target, c.env.page.id, c.env.byId) { nodeView(c.map, b, c.env.page.id, c.env.byId) }
    val scopeName = when (b.scope) { PageBlock.ScopeNode -> "다른 노드 둘레"; PageBlock.ScopeView -> "${copy.nodes} 전체"; else -> "이 문서 둘레" }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, Cv.colors.hairline),
        modifier = modifier.fillMaxWidth().blockPress(actions),
    ) {
        Column {
            Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Hub, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("${copy.nodes} · $scopeName", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
            if (view == null || view.nodes.isEmpty()) {
                Text(
                    if (b.scope == PageBlock.ScopeNode) copy.say("선택한 노드를 찾을 수 없어요.", "선택한 노드가 보이지 않는군.")
                    else copy.say("${copy.nodes}에 아직 이 문서가 없어요.", "${copy.nodes}에 아직 이 문서가 올라와 있지 않다."),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                )
            } else MiniMap(view, Modifier.fillMaxWidth().height(180.dp).padding(8.dp))
            Hairline()
            TextButton(onClick = c.onOpenNodes, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("${copy.nodes}에서 열기")
            }
        }
    }
}

internal class MiniNode(val id: String, val x: Float, val y: Float, val w: Float, val h: Float, val label: String, val focus: Boolean)
internal class MiniEdge(val from: String, val to: String, val label: String?)
internal class MiniView(val nodes: List<MiniNode>, val edges: List<MiniEdge>)

/** 범위에 맞는 노드 · 연결을 고른다. 이 문서 둘레 = 이 문서 노드와 한 칸 이웃. */
internal fun nodeView(map: NodeMap?, b: PageBlock, pageId: String, byId: Map<String, app.civilight.pro.core.model.WikiPage>): MiniView? {
    map ?: return null
    val canvas = map.canvas
    fun label(n: app.civilight.pro.core.model.CanvasNode): String {
        val info = map.sidecar.nodes[n.id]
        return info?.pageId?.let { byId[it]?.title } ?: n.text?.lineSequence()?.firstOrNull()?.take(16) ?: "노드"
    }
    val center: String? = when (b.scope) {
        PageBlock.ScopeView -> null
        PageBlock.ScopeNode -> b.target?.takeIf { t -> canvas.nodes.any { it.id == t } } ?: return MiniView(emptyList(), emptyList())
        else -> map.sidecar.nodes.entries.firstOrNull { it.value.pageId == pageId }?.key ?: return MiniView(emptyList(), emptyList())
    }
    val keep: Set<String> = if (center == null) canvas.nodes.map { it.id }.toSet() else {
        val near = canvas.edges.filter { it.fromNode == center || it.toNode == center }.flatMap { listOf(it.fromNode, it.toNode) }
        (near + center).toSet()
    }
    val nodes = canvas.nodes.filter { it.id in keep }.map {
        MiniNode(it.id, it.x.toFloat(), it.y.toFloat(), it.width.toFloat(), it.height.toFloat(), label(it), it.id == center)
    }
    val edges = canvas.edges.filter { it.fromNode in keep && it.toNode in keep }.map { MiniEdge(it.fromNode, it.toNode, it.label) }
    return MiniView(nodes, edges)
}

@Composable
private fun MiniMap(view: MiniView, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = Cv.colors.hairline
    val accent = Cv.colors.accent
    val surface = MaterialTheme.colorScheme.surface
    val label = TextStyle(fontSize = 11.sp, color = ink)
    val edgeLabel = TextStyle(fontSize = 10.sp, color = muted, fontStyle = FontStyle.Normal)
    Canvas(modifier) {
        val minX = view.nodes.minOf { it.x }
        val minY = view.nodes.minOf { it.y }
        val maxX = view.nodes.maxOf { it.x + it.w }
        val maxY = view.nodes.maxOf { it.y + it.h }
        val sw = (maxX - minX).coerceAtLeast(1f)
        val shh = (maxY - minY).coerceAtLeast(1f)
        val k = minOf(size.width / sw, size.height / shh, 1.2f)
        val ox = (size.width - sw * k) / 2f
        val oy = (size.height - shh * k) / 2f
        fun place(n: MiniNode) = Offset(ox + (n.x - minX) * k, oy + (n.y - minY) * k)
        val byId = view.nodes.associateBy { it.id }
        for (e in view.edges) {
            val a = byId[e.from] ?: continue
            val z = byId[e.to] ?: continue
            val pa = place(a) + Offset(a.w * k / 2, a.h * k / 2)
            val pz = place(z) + Offset(z.w * k / 2, z.h * k / 2)
            drawLine(line, pa, pz, strokeWidth = 1.5.dp.toPx())
            e.label?.takeIf { it.isNotBlank() }?.let { t ->
                val m = measurer.measure(t, edgeLabel)
                val mid = (pa + pz) / 2f
                drawRect(surface, mid - Offset(m.size.width / 2f + 2, m.size.height / 2f), Size(m.size.width + 4f, m.size.height.toFloat()))
                drawText(m, topLeft = mid - Offset(m.size.width / 2f, m.size.height / 2f))
            }
        }
        for (n in view.nodes) {
            val p = place(n)
            val m = measurer.measure(n.label, label, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = 120.dp.roundToPx()))
            val w = (m.size.width + 16.dp.toPx())
            val h = (m.size.height + 10.dp.toPx())
            val c = p + Offset(n.w * k / 2, n.h * k / 2)
            val tl = c - Offset(w / 2, h / 2)
            drawRoundRect(surface, tl, Size(w, h), CornerRadius(8.dp.toPx()))
            drawRoundRect(if (n.focus) accent else line, tl, Size(w, h), CornerRadius(8.dp.toPx()), style = Stroke(if (n.focus) 2.dp.toPx() else 1.dp.toPx()))
            drawText(m, topLeft = tl + Offset(8.dp.toPx(), 5.dp.toPx()))
        }
    }
}

/** 크게 보기(전체 화면, 누르면 닫힘). */
@Composable
internal fun ImageViewer(path: String, store: app.civilight.pro.core.data.ProjectStore, onDismiss: () -> Unit) {
    val img = rememberProjectImage(store, path)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = "닫기", onClick = onDismiss), contentAlignment = Alignment.Center) {
            if (img != null) Image(img, "이미지 크게 보기", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun blockTypeIcon(type: String): ImageVector = when (type) {
    PageBlock.Quote -> Icons.Outlined.FormatQuote
    PageBlock.Callout -> Icons.Outlined.Info
    PageBlock.Image -> Icons.Outlined.Image
    PageBlock.Node -> Icons.Outlined.Hub
    PageBlock.Link -> Icons.Outlined.Public
    PageBlock.Swatch -> SwatchIcon
    PageBlock.Section -> Icons.Outlined.Title
    PageBlock.Subsection -> Icons.Outlined.TextFields
    else -> Icons.AutoMirrored.Outlined.Notes
}

/** 블록 종류 이름(화면용). 노드 블록은 용어 설정의 [AppCopy.nodes]. */
internal fun blockTypeName(type: String, copy: AppCopy): String = when (type) {
    PageBlock.Section -> "섹션 제목"
    PageBlock.Subsection -> "소제목"
    PageBlock.Quote -> "인용"
    PageBlock.Callout -> "콜아웃"
    PageBlock.Image -> "이미지"
    PageBlock.Node -> copy.nodes
    PageBlock.Link -> "링크"
    PageBlock.Swatch -> "색상 시안지"
    else -> "문단"
}
