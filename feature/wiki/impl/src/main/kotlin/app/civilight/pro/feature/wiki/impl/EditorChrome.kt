package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Superscript
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/** 팝업 높이는 정해져 있다(커서 띠가 흔들리지 않게). */
private val LinksHeight = 172.dp
private val RowH = 44.dp

/**
 * 글쇠판 바로 위 막대: 블록 · 링크 · 각주 · 바꾸기 · 글쇠판 내리기.
 * 글자를 고른 채 링크 · 각주를 누르면 고른 글자에 건다.
 */
@Composable
internal fun EditorToolbar(
    editor: EditorState,
    env: PageEnv,
    onBlocks: () -> Unit,
    onHideKeyboard: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(color = Cv.colors.hairline)
            Row(Modifier.fillMaxWidth().height(48.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Outlined.AddBox, "블록", onBlocks)
                ToolButton(Icons.Outlined.Link, "링크") { startLink(editor) }
                ToolButton(Icons.Outlined.Superscript, "각주") { insertNote(editor, env) }
                ToolButton(Icons.Outlined.SwapHoriz, "유형 변경") {
                    val id = editor.activeBlockId ?: return@ToolButton
                    // 시안지는 글 블록으로 바꾸지 않는다(색을 잃지 않게).
                    if (env.page.blocks.firstOrNull { it.id == id }?.shownType == PageBlock.Swatch) return@ToolButton
                    editor.popup = if (editor.popup is Popup.Change) null else Popup.Change(id)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onHideKeyboard) { Icon(Icons.Outlined.KeyboardHide, "키보드 내리기") }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).clip12().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

private fun Modifier.clip12() = this.then(Modifier.background(androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp)))

/** 링크: 고른 글이 있으면 그 글에, 없으면 커서 자리에 `[[`를 넣어 후보를 띄운다. */
private fun startLink(editor: EditorState) {
    val field = editor.activeField ?: return
    val h = editor.fields[field] ?: return
    val v = h.value()
    val sel = v.selection
    if (!sel.collapsed) {
        val q = v.text.substring(sel.min, sel.max)
        editor.popup = Popup.Links(field, sel.min, sel.max, WikiText.plain(q), WikiText.plain(q).ifBlank { null }, typed = false)
    } else {
        val next = v.text.substring(0, sel.end) + "[[" + v.text.substring(sel.end)
        h.set(TextFieldValue(next, TextRange(sel.end + 2)))
    }
}

/** 각주: 커서 자리(고른 글이 있으면 그 뒤)에 `[n]`을 넣고, 막대 위 한 줄 칸에서 내용을 쓴다. */
private fun insertNote(editor: EditorState, env: PageEnv) {
    val field = editor.activeField ?: return
    val h = editor.fields[field] ?: return
    val v = h.value()
    val id = nextFootnoteId(env.page)
    val at = v.selection.max
    val token = WikiText.noteToken(id)
    env.draft.edit { p -> p.copy(footnotes = p.footnotes + Footnote(id, "")) }
    h.set(TextFieldValue(v.text.substring(0, at) + token + v.text.substring(at), TextRange(at + token.length)))
    editor.popup = Popup.Note(field, id)
}

/** 막대 위 팝업(높이 고정). */
@Composable
internal fun EditorPopup(editor: EditorState, env: PageEnv, ctx: RichCtx) {
    val p = editor.popup ?: return
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.surface,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        when (p) {
            is Popup.Links -> LinkSuggestions(p, editor, env)
            is Popup.Note -> NoteField(p, editor, env)
            is Popup.Change -> ChangeRow(p, editor, env)
            is Popup.CalloutKind -> CalloutKindRow(p, editor, env)
            is Popup.OpenLink -> Row(
                Modifier.fillMaxWidth().heightIn(min = RowH).clickable(role = Role.Button) { editor.popup = null; env.open(p.pageId) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp), tint = Cv.colors.link)
                Spacer(Modifier.width(8.dp))
                Text("「${p.title}」 열기", style = MaterialTheme.typography.labelLarge, color = Cv.colors.link, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LinkSuggestions(p: Popup.Links, editor: EditorState, env: PageEnv) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    // 메모 모드에서는 링크 대상이 메모(단서), 위키에서는 문서.
    val what = if (env.note) copy.memo else "문서"
    val q = p.query.trim()
    val matches = remember(q, env.pages) {
        env.pages.filter { it.id != env.page.id && !it.archived && (q.isEmpty() || it.title.contains(q, ignoreCase = true)) }
            .sortedWith(compareBy<WikiPage>({ !it.title.startsWith(q, ignoreCase = true) }).thenByDescending { it.updatedAt })
    }
    val exact = matches.any { it.title.equals(q, ignoreCase = true) }
    val showCreate = q.isNotEmpty() && !exact
    val rows = matches.take(if (showCreate) 2 else 3)
    Column(Modifier.fillMaxWidth().height(LinksHeight)) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (q.isEmpty()) "연결할 $what" else "연결할 $what · 「$q」",
                style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { editor.popup = null }) { Icon(Icons.Outlined.Close, "후보 닫기", Modifier.size(18.dp)) }
        }
        rows.forEachIndexed { i, page ->
            Row(
                Modifier.fillMaxWidth().height(RowH)
                    .background(if (i == 0) Cv.colors.subtleContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Button, onClickLabel = "${page.title} 링크") { applyLink(editor, p, page) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(CvIcons.category(env.categories.iconOf(page.kind)), null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(page.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(if (page.kind == Category.Note) copy.memo else env.categories.nameOf(page.kind), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        if (showCreate) Row(
            Modifier.fillMaxWidth().height(RowH)
                .clickable(role = Role.Button) {
                    // 새 문서는 「용어」로 만든다(분류는 그 문서의 ⋮ › 분류 바꾸기). 메모에서는 그 이름이 첫 줄인 새 메모.
                    val created = if (env.note) env.store.createNote(q) else env.store.createPage(Category.Term, q)
                    applyLink(editor, p, created)
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(CvIcons.Add, null, Modifier.size(18.dp), tint = Cv.colors.accent)
            Spacer(Modifier.width(10.dp))
            Text("「$q」 ${"새 $what".ro()} 만들기", style = MaterialTheme.typography.bodyMedium, color = Cv.colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (rows.isEmpty() && !showCreate) Text(
            copy.say(
                "연결할 ${what.iGa()} 아직 없어요. 이름을 입력하면 ${"새 $what".ro()} 만들 수 있어요.",
                "이어 줄 ${what.iGa()} 아직 없군. 이름을 적으면 ${"새 $what".ro()} 바로 만든다.",
            ),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

private fun applyLink(editor: EditorState, p: Popup.Links, target: WikiPage) {
    val h = editor.fields[p.field] ?: run { editor.popup = null; return }
    val v = h.value()
    val start = p.start.coerceIn(0, v.text.length)
    val end = p.end.coerceIn(start, v.text.length)
    val token = WikiText.linkToken(target.id, p.label)
    editor.popup = null
    h.set(TextFieldValue(v.text.replaceRange(start, end, token), TextRange(start + token.length)))
    editor.popup = null
    h.focus()
}

@Composable
private fun NoteField(p: Popup.Note, editor: EditorState, env: PageEnv) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val note = env.page.footnotes.firstOrNull { it.id == p.noteId }
    var text by remember(p.noteId) { mutableStateOf(TextFieldValue(note?.body.orEmpty())) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(p.noteId) { runCatching { focus.requestFocus() } }
    fun done() { editor.popup = null; editor.fields[p.field]?.focus?.invoke() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("각주 ${p.noteId}", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Text(copy.say("커서 자리에 [${p.noteId}] 표시를 넣었어요", "커서 자리에 [${p.noteId}] 표시를 넣었다"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).heightIn(min = RowH)
                    .background(cs.surface, RoundedCornerShape(10.dp))
                    .then(Modifier.padding(0.dp)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Surface(shape = RoundedCornerShape(10.dp), border = BorderStroke(2.dp, Cv.colors.accent), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.heightIn(min = RowH).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.text.isEmpty()) Text("각주 내용", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        BasicTextField(
                            value = text,
                            onValueChange = { v ->
                                val changed = v.text != text.text
                                text = v
                                if (changed) env.draft.edit(typing = true) { pg -> pg.copy(footnotes = pg.footnotes.map { if (it.id == p.noteId) it.copy(body = v.text) else it }) }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                            cursorBrush = SolidColor(Cv.colors.accent),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { done() }),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { done() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("넣기") }
        }
    }
}

/** 유형 변경: 문단 · 소제목 · 인용 · 콜아웃(+ 섹션 제목). 글은 그대로 옮긴다. */
@Composable
private fun ChangeRow(p: Popup.Change, editor: EditorState, env: PageEnv) {
    val b = env.page.blocks.firstOrNull { it.id == p.blockId }?.takeIf { it.shownType != PageBlock.Swatch } ?: return
    val copy = LocalAppCopy.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in listOf(PageBlock.Paragraph, PageBlock.Subsection, PageBlock.Quote, PageBlock.Callout, PageBlock.Section)) {
            FilterChip(
                selected = b.shownType == t,
                onClick = {
                    editor.popup = null
                    env.draft.editBlock(b.id) { changeType(it, t) }
                    editor.focus(b.id, null)
                },
                label = { Text(blockTypeName(t, copy)) },
                leadingIcon = { Icon(blockTypeIcon(t), null, Modifier.size(18.dp)) },
                colors = subtleChipColors(), border = subtleChipBorder(b.shownType == t),
            )
        }
    }
}

/** 블록 종류 바꾸기(글은 남긴다). 제목은 한 줄로. */
internal fun changeType(b: PageBlock, t: String): PageBlock = when (t) {
    PageBlock.Section, PageBlock.Subsection -> b.copy(type = t, text = b.text.replace('\n', ' '))
    PageBlock.Callout -> b.copy(type = t, kind = b.kind ?: PageBlock.Memo)
    else -> b.copy(type = t)
}

@Composable
private fun CalloutKindRow(p: Popup.CalloutKind, editor: EditorState, env: PageEnv) {
    val b = env.page.blocks.firstOrNull { it.id == p.blockId } ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (k in listOf(PageBlock.Memo, PageBlock.Warn, PageBlock.Todo)) {
                val (color, icon, name) = calloutLook(k)
                FilterChip(
                    selected = (b.kind ?: PageBlock.Memo) == k,
                    onClick = { env.draft.editBlock(b.id) { it.copy(kind = k) } },
                    label = { Text(name) },
                    leadingIcon = { Icon(icon, null, Modifier.size(18.dp), tint = color) },
                    colors = subtleChipColors(), border = subtleChipBorder((b.kind ?: PageBlock.Memo) == k),
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { editor.popup = null }) { Icon(Icons.Outlined.Close, "닫기", Modifier.size(18.dp)) }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Switch) { env.draft.editBlock(b.id) { it.copy(folded = !it.folded) } }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("읽을 때 접어 두기", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = b.folded, onCheckedChange = { on -> env.draft.editBlock(b.id) { it.copy(folded = on) } })
        }
    }
}

/**
 * 「블록 넣기」 판: 글쇠판 자리에 같은 높이로 열린다(화면이 튀지 않게). 4칸 타일.
 * 노드를 고르면 같은 자리에서 범위를 고른다.
 */
@Composable
internal fun BlockSheet(
    height: Dp,
    env: PageEnv,
    belowCursor: Boolean,
    onClose: () -> Unit,
    onPick: (type: String, scope: String?, target: String?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    var nodeStage by rememberSaveable { mutableStateOf(false) }
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth().height(height)) {
        Column {
            HorizontalDivider(color = Cv.colors.hairline)
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (nodeStage) "${copy.nodes} 넣기" else if (belowCursor) "블록 넣기 · 커서 아래에" else "블록 넣기 · 이 블록 아래에", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { if (nodeStage) nodeStage = false else onClose() }) { Icon(Icons.Outlined.Close, if (nodeStage) "뒤로" else "닫기") }
            }
            if (!nodeStage) {
                val tiles = listOf(
                    PageBlock.Paragraph to "본문 글", PageBlock.Section to "1. 2.", PageBlock.Subsection to "2.1",
                    PageBlock.Quote to "출처 한 줄", PageBlock.Callout to "${copy.calloutNote} · ${copy.calloutWarn} · ${copy.calloutOpen}", PageBlock.Image to "자르고 캡션",
                    PageBlock.Node to "읽기 전용 창", PageBlock.Swatch to "색 · 이름",
                ).filter { (t, _) -> !(env.note && t == PageBlock.Node) } // 메모에는 노드 블록이 없다(이을 프로젝트 노드가 없음).
                Column(Modifier.padding(horizontal = 12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiles.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (t, sub) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Cv.colors.hairline),
                                    color = cs.surface,
                                    modifier = Modifier.weight(1f).heightIn(min = 84.dp)
                                        .clickable(role = Role.Button, onClickLabel = "${blockTypeName(t, copy)} 넣기") {
                                            if (t == PageBlock.Node) nodeStage = true else onPick(t, null, null)
                                        },
                                ) {
                                    Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(blockTypeIcon(t), null, Modifier.size(22.dp))
                                        Text(blockTypeName(t, copy), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 2)
                                    }
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            } else NodeScopePicker(env, onPick = { scope, target -> nodeStage = false; onPick(PageBlock.Node, scope, target) })
        }
    }
}

/** 노드 창 범위: 이 문서 둘레 / 다른 노드 둘레(노드 고르기) / 노드(추리 보드) 전체. */
@Composable
internal fun NodeScopePicker(env: PageEnv, current: String? = null, onPick: (scope: String, target: String?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val map by env.store.map.collectAsState()
    var scope by rememberSaveable { mutableStateOf(current ?: PageBlock.ScopePage) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
        listOf(
            PageBlock.ScopePage to "이 문서 둘레",
            PageBlock.ScopeNode to "다른 노드 둘레",
            PageBlock.ScopeView to "${copy.nodes} 전체",
        ).forEach { (s, name) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton) { scope = s },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = scope == s, onClick = { scope = s })
                Text(name, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (scope == PageBlock.ScopeNode) {
            val nodes = map?.canvas?.nodes.orEmpty()
            if (nodes.isEmpty()) Text(copy.say("${copy.nodes.iGa()} 아직 비어 있어요.", "${copy.nodes.iGa()} 아직 비어 있군."), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            nodes.forEach { n ->
                val name = map?.sidecar?.nodes?.get(n.id)?.pageId?.let { env.byId[it]?.title } ?: n.text?.lineSequence()?.firstOrNull() ?: "노드"
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.RadioButton) { target = n.id }.padding(start = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = target == n.id, onClick = { target = n.id })
                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        TextButton(
            onClick = { onPick(scope, if (scope == PageBlock.ScopeNode) target else null) },
            enabled = scope != PageBlock.ScopeNode || target != null,
            modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
        ) { Text("넣기") }
    }
}

/** 글쇠판 높이(px → dp). 판을 같은 높이로 열 때 쓴다. */
@Composable
internal fun pxToDp(px: Int): Dp = with(LocalDensity.current) { px.toDp() }
