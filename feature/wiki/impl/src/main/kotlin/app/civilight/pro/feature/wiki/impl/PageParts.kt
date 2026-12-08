package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Superscript
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.Section
import app.civilight.pro.core.model.WikiPage

/** 문서 세부의 각 부분이 함께 쓰는 것들. */
internal class PageEnv(
    val page: WikiPage,
    val pages: List<WikiPage>,
    val byId: Map<String, WikiPage>,
    val categories: List<Category>,
    val editing: Boolean,
    val draft: PageDraft,
    val open: (String) -> Unit,
    /** 프로필 그림을 읽을 저장소. */
    val store: app.civilight.pro.core.data.ProjectStore,
    /** 프로필 고르기 열기(읽기 전용이면 null). */
    val onEditPortrait: (() -> Unit)?,
)

// ─────────────────────────── 머리 ───────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PageHeader(env: PageEnv) {
    val p = env.page
    val cs = MaterialTheme.colorScheme
    if (!env.editing) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        // 프로필이 있을 때만 보인다(없으면 글만).
        if (p.portrait != null) HeaderPortrait(p, env.store, 72.dp, onEdit = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(p.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            val aff = p.affiliation?.let { env.byId[it] }
            if (aff != null) {
                // 누르는 동안에만 낱말 뒤에 옅은 남보라 면(나무위키식 링크). 회색 물결은 쓰지 않는다.
                val src = remember { MutableInteractionSource() }
                val pressed by src.collectIsPressedAsState()
                val focused by src.collectIsFocusedAsState()
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = "${aff.title} 문서 열기") { env.open(aff.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(CvIcons.category(env.categories.iconOf(aff.kind)), null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text("소속 ", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    // 다른 문서 링크: 남보라 글자 + 밑줄.
                    Text(
                        aff.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
                        color = Cv.colors.link,
                        modifier = Modifier
                            .background(if (pressed || focused) Cv.colors.linkContainer else Color.Transparent, RoundedCornerShape(3.dp))
                            .padding(horizontal = 2.dp),
                    )
                }
            }
            if (p.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.tags.forEach { TagChip(it) }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            env.onEditPortrait?.let { PortraitEditRow(p, env.store, it) }
            OutlinedTextField(
                colors = accentFieldColors(),
                value = p.title,
                onValueChange = { v -> env.draft.edit(typing = true) { it.copy(title = v) } },
                label = { Text("제목") }, singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                colors = accentFieldColors(),
                value = p.subtitle,
                onValueChange = { v -> env.draft.edit(typing = true) { it.copy(subtitle = v) } },
                label = { Text("한 줄 설명") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            // 쉼표를 치는 동안 칸이 지워지지 않게 칸 글은 따로 들고 있다.
            var tagsText by rememberSaveable(p.id) { mutableStateOf(p.tags.joinToString(", ")) }
            OutlinedTextField(
                colors = accentFieldColors(),
                value = tagsText,
                onValueChange = { v -> tagsText = v; env.draft.edit(typing = true) { it.copy(tags = parseTags(v)) } },
                label = { Text("태그") }, placeholder = { Text("쉼표로 나눠 적기 · 예: 주인공, 항해사") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            AffiliationField(
                current = p.affiliation?.let { env.byId[it] },
                candidates = remember(env.pages, p.id) { affiliationCandidates(env.pages, p.id) },
                onPick = { id -> env.draft.edit { it.copy(affiliation = id) } },
            )
        }
    }
}

@Composable
private fun TagChip(tag: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, Cv.colors.hairline),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text("#$tag", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

// ─────────────────────────── 인포박스 ───────────────────────────

/** 인포박스. 읽기 모드에서 값이 빈 행은 숨기고, 보일 행이 없으면 상자도 그리지 않는다. */
@Composable
internal fun Infobox(env: PageEnv, modifier: Modifier = Modifier, showHeader: Boolean = true) {
    val p = env.page
    val visible = p.infobox.filter { it.value.isNotBlank() }
    if (!env.editing && visible.isEmpty()) return
    // 머리 띠: 테마가 반대 색 띠로 정했으면 그 띠 + 띠 위 금, 아니면 금의 옅은 면 + 금 라벨.
    val headOnBand = Cv.surfaces.infoboxHeader == "inverse"
    val (headBg, headFg) = if (headOnBand) Cv.surfaceColors("infoboxHeader") else Cv.colors.markContainer to MaterialTheme.colorScheme.onSurface
    val headLabel = if (headOnBand) Cv.colors.markOnBand else Cv.colors.mark
    val markLine = Cv.colors.markLine
    val cs = MaterialTheme.colorScheme
    var linkFor by remember { mutableStateOf<Int?>(null) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        color = cs.surface,
        // 위쪽 2dp 금 머리카락 선: 테 위에 덧그려 테에 가리지 않게(머리 띠를 생략한 좁은 화면에서도 보인다).
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .drawWithContent {
                drawContent()
                drawRect(markLine, size = Size(size.width, 2.dp.toPx()))
            },
    ) {
        Column {
            // 좁은 화면은 바로 위 머리글에 제목이 있으므로 머리 띠를 생략한다.
            if (showHeader) Surface(color = headBg, contentColor = headFg, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(env.categories.iconOf(p.kind), 30.dp, tint = headLabel)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title.ifBlank { "제목 없음" }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            env.categories.nameOf(p.kind),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold),
                            color = headLabel,
                        )
                    }
                }
            }
            if (showHeader) Hairline()
            if (!env.editing) {
                visible.forEachIndexed { i, f ->
                    if (i > 0) Hairline(Modifier.padding(horizontal = 14.dp))
                    InfoRowView(f, env)
                }
            } else {
                p.infobox.forEachIndexed { i, f ->
                    if (i > 0) Hairline(Modifier.padding(horizontal = 14.dp))
                    InfoRowEdit(i, f, env, onLink = { linkFor = i })
                }
                TextButton(
                    onClick = { env.draft.edit { it.copy(infobox = it.infobox + InfoField("", "")) } },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp).heightIn(min = 48.dp),
                ) {
                    Icon(CvIcons.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("항목 추가")
                }
            }
        }
    }

    linkFor?.let { idx ->
        PagePickerDialog(
            title = "연결할 문서",
            pages = env.pages.filter { it.id != p.id },
            categories = env.categories,
            allowNone = true,
            onDismiss = { linkFor = null },
            onPick = { target ->
                linkFor = null
                env.draft.edit { page ->
                    page.copy(infobox = page.infobox.mapIndexed { j, f ->
                        if (j != idx) f
                        else if (target == null) f.copy(link = null)
                        else f.copy(link = target.id, value = f.value.ifBlank { target.title })
                    })
                }
            },
        )
    }
}

@Composable
private fun InfoRowView(f: InfoField, env: PageEnv) {
    val cs = MaterialTheme.colorScheme
    val target = f.link?.let { env.byId[it] }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (target != null) Modifier.clickable(role = Role.Button, onClickLabel = "${target.title} 문서 열기") { env.open(target.id) } else Modifier)
            .heightIn(min = if (target != null) 48.dp else 40.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(f.label, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(84.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            f.value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (target != null) FontWeight.SemiBold else FontWeight.Normal,
                textDecoration = if (target != null) TextDecoration.Underline else null,
            ),
            color = if (target != null) Cv.colors.link else cs.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoRowEdit(i: Int, f: InfoField, env: PageEnv, onLink: () -> Unit) {
    val size = env.page.infobox.size
    val target = f.link?.let { env.byId[it] }
    fun set(change: (InfoField) -> InfoField, typing: Boolean) =
        env.draft.edit(typing) { p -> p.copy(infobox = p.infobox.mapIndexed { j, x -> if (j == i) change(x) else x }) }
    Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 8.dp)) {
            OutlinedTextField(
                colors = accentFieldColors(),
                value = f.label, onValueChange = { v -> set({ it.copy(label = v) }, true) },
                label = { Text("항목") }, singleLine = true, modifier = Modifier.weight(0.42f),
            )
            OutlinedTextField(
                colors = accentFieldColors(),
                value = f.value, onValueChange = { v -> set({ it.copy(value = v) }, true) },
                label = { Text("내용") }, singleLine = true, modifier = Modifier.weight(0.58f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onLink, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Link, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(target?.let { "연결: ${it.title}" } ?: "문서 연결", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            MoveRemoveButtons(
                what = "항목 ${f.label.ifBlank { "${i + 1}" }}",
                canUp = i > 0, canDown = i < size - 1,
                onUp = { env.draft.edit { it.copy(infobox = it.infobox.moved(i, i - 1)) } },
                onDown = { env.draft.edit { it.copy(infobox = it.infobox.moved(i, i + 1)) } },
                onRemove = { env.draft.edit { p -> p.copy(infobox = p.infobox.filterIndexed { j, _ -> j != i }) } },
            )
        }
    }
}

/** 위로 · 아래로 · 지우기 버튼 묶음. */
@Composable
private fun MoveRemoveButtons(what: String, canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit) {
    IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Outlined.KeyboardArrowUp, "$what 위로") }
    IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Outlined.KeyboardArrowDown, "$what 아래로") }
    IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "$what 지우기") }
}

// ─────────────────────────── 섹션 ───────────────────────────

/** 번호 섹션(1. 개요, 2. …). 읽기 모드에서 제목을 누르면 접고 편다(문서에 저장). */
@Composable
internal fun Sections(env: PageEnv, onNote: (String) -> Unit) {
    val p = env.page
    val noteIds = remember(p.footnotes) { p.footnotes.map { it.id }.toSet() }
    var removeAt by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(if (env.editing) 18.dp else 8.dp)) {
        p.sections.forEachIndexed { i, s ->
            if (!env.editing) SectionView(i, s, env, noteIds, onNote)
            else SectionEdit(
                i, s, env,
                onRemove = { if (s.body.isBlank()) env.draft.edit { it.copy(sections = it.sections.filterIndexed { j, _ -> j != i }) } else removeAt = i },
            )
        }
        if (env.editing) TextButton(
            onClick = { env.draft.edit { it.copy(sections = it.sections + Section("")) } },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(CvIcons.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("섹션 추가")
        }
    }
    removeAt?.let { idx ->
        val s = p.sections.getOrNull(idx)
        ConfirmDialog(
            title = "섹션을 지울까요?",
            body = "「${idx + 1}. ${s?.heading?.ifBlank { "제목 없음" } ?: ""}」의 본문도 함께 지워집니다. 되돌릴 수 없습니다.",
            confirm = "지우기",
            onDismiss = { removeAt = null },
            onConfirm = {
                removeAt = null
                env.draft.edit { it.copy(sections = it.sections.filterIndexed { j, _ -> j != idx }) }
            },
        )
    }
}

@Composable
private fun SectionView(i: Int, s: Section, env: PageEnv, noteIds: Set<String>, onNote: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val hasBody = s.body.isNotBlank()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(
                    if (hasBody) Modifier.clickable(role = Role.Button, onClickLabel = if (s.folded) "펼치기" else "접기") {
                        env.draft.edit { p -> p.copy(sections = p.sections.mapIndexed { j, x -> if (j == i) x.copy(folded = !x.folded) else x }) }
                    } else Modifier,
                )
                .semantics { heading(); if (hasBody) stateDescription = if (s.folded) "접힘" else "펼침" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${i + 1}. ${s.heading.ifBlank { "제목 없음" }}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (hasBody) Icon(if (s.folded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess, null, tint = cs.onSurfaceVariant)
        }
        Hairline()
        if (hasBody && !s.folded) {
            Spacer(Modifier.size(10.dp))
            RichBody(s.body, env.pages, noteIds, onOpenPage = env.open, onNote = onNote)
        }
    }
}

@Composable
private fun SectionEdit(i: Int, s: Section, env: PageEnv, onRemove: () -> Unit) {
    val size = env.page.sections.size
    fun set(typing: Boolean, change: (Section) -> Section) =
        env.draft.edit(typing) { p -> p.copy(sections = p.sections.mapIndexed { j, x -> if (j == i) change(x) else x }) }

    // 커서 자리에 링크 · 각주를 넣으려고 선택 범위를 함께 들고 있다.
    var tfv by remember { mutableStateOf(TextFieldValue(s.body)) }
    if (tfv.text != s.body) tfv = TextFieldValue(s.body, TextRange(s.body.length))
    var pickLink by remember { mutableStateOf(false) }

    fun insert(token: String): String {
        val sel = tfv.selection
        val start = minOf(sel.start, sel.end).coerceIn(0, tfv.text.length)
        val end = maxOf(sel.start, sel.end).coerceIn(0, tfv.text.length)
        val next = tfv.text.substring(0, start) + token + tfv.text.substring(end)
        tfv = TextFieldValue(next, TextRange(start + token.length))
        return next
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}.", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 8.dp))
            OutlinedTextField(
                colors = accentFieldColors(),
                value = s.heading, onValueChange = { v -> set(true) { it.copy(heading = v) } },
                label = { Text("섹션 제목") }, singleLine = true, modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            colors = accentFieldColors(),
            value = tfv,
            onValueChange = { v ->
                val changed = v.text != tfv.text
                tfv = v
                if (changed) set(true) { it.copy(body = v.text) }
            },
            label = { Text("본문") },
            placeholder = { Text("[[문서 이름]]은 링크, [^1]은 각주") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { pickLink = true }) { Icon(Icons.Outlined.Link, "${i + 1}번 섹션에 문서 링크 넣기") }
            IconButton(onClick = {
                val id = nextFootnoteId(env.page)
                val body = insert("[^$id]")
                env.draft.edit { p ->
                    p.copy(
                        sections = p.sections.mapIndexed { j, x -> if (j == i) x.copy(body = body) else x },
                        footnotes = p.footnotes + Footnote(id, ""),
                    )
                }
            }) { Icon(Icons.Outlined.Superscript, "${i + 1}번 섹션에 각주 넣기") }
            Spacer(Modifier.weight(1f))
            MoveRemoveButtons(
                what = "${i + 1}번 섹션",
                canUp = i > 0, canDown = i < size - 1,
                onUp = { env.draft.edit { it.copy(sections = it.sections.moved(i, i - 1)) } },
                onDown = { env.draft.edit { it.copy(sections = it.sections.moved(i, i + 1)) } },
                onRemove = onRemove,
            )
        }
    }

    if (pickLink) PagePickerDialog(
        title = "링크할 문서",
        pages = env.pages.filter { it.id != env.page.id },
        categories = env.categories,
        onDismiss = { pickLink = false },
        onPick = { target ->
            pickLink = false
            if (target != null) {
                val body = insert("[[${target.title}]]")
                set(false) { it.copy(body = body) }
            }
        },
    )
}

// ─────────────────────────── 각주 ───────────────────────────

@Composable
internal fun Footnotes(env: PageEnv) {
    val p = env.page
    val notes = p.sortedFootnotes()
    if (!env.editing && notes.none { it.body.isNotBlank() }) return
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("각주", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Hairline()
        Spacer(Modifier.size(4.dp))
        notes.forEach { n ->
            if (!env.editing) {
                if (n.body.isNotBlank()) Row(Modifier.padding(vertical = 4.dp)) {
                    Text("[${n.id}]", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Cv.colors.link, modifier = Modifier.width(40.dp))
                    Text(n.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Text("[^${n.id}]", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(48.dp))
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = n.body,
                    onValueChange = { v -> env.draft.edit(typing = true) { pg -> pg.copy(footnotes = pg.footnotes.map { if (it.id == n.id) it.copy(body = v) else it }) } },
                    label = { Text("각주 ${n.id}") }, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { env.draft.edit { pg -> pg.copy(footnotes = pg.footnotes.filter { it.id != n.id }) } }) {
                    Icon(Icons.Outlined.Delete, "각주 ${n.id} 지우기")
                }
            }
        }
        if (env.editing) {
            TextButton(
                onClick = { env.draft.edit { pg -> pg.copy(footnotes = pg.footnotes + Footnote(nextFootnoteId(pg), "")) } },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(CvIcons.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("각주 추가")
            }
            Text(
                "본문에 [^번호]를 쓰면 그 각주로 이어집니다. 섹션 아래 각주 버튼을 누르면 커서 자리에 바로 넣습니다.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}

// ─────────────────────────── 관계 ───────────────────────────

/** 관계(이 문서 → 다른 문서)와 이 문서를 가리키는 관계(다른 문서 → 이 문서). 이름이 보이는 행으로. */
@Composable
internal fun Relations(env: PageEnv, incoming: List<IncomingRelation>) {
    val p = env.page
    val out = p.relations.mapIndexedNotNull { i, r -> env.byId[r.to]?.let { Triple(i, r, it) } }
    var adding by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    if (env.editing || out.isNotEmpty()) Column {
        Text("관계", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp))
        if (out.isEmpty()) Text("아직 이은 문서가 없습니다.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
        out.forEach { (i, r, target) ->
            Hairline()
            if (!env.editing) RelationRow(target.title, r.label) { env.open(target.id) }
            else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.45f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = r.label,
                    onValueChange = { v -> env.draft.edit(typing = true) { pg -> pg.copy(relations = pg.relations.mapIndexed { j, x -> if (j == i) x.copy(label = v) else x }) } },
                    label = { Text("관계 이름") }, singleLine = true, modifier = Modifier.weight(0.55f),
                )
                IconButton(onClick = { env.draft.edit { pg -> pg.copy(relations = pg.relations.filterIndexed { j, _ -> j != i }) } }) {
                    Icon(Icons.Outlined.Delete, "${target.title} 관계 지우기")
                }
            }
        }
        if (env.editing) TextButton(onClick = { adding = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(CvIcons.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("관계 추가")
        }
    }

    if (incoming.isNotEmpty()) Column(Modifier.padding(top = 8.dp)) {
        Text("이 문서를 가리키는 관계", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant, modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp))
        incoming.forEach { r ->
            Hairline()
            RelationRow(r.from.title, r.label) { env.open(r.from.id) }
        }
    }

    if (adding) RelationDialog(
        selfId = p.id,
        pages = env.pages,
        categories = env.categories,
        onDismiss = { adding = false },
        onAdd = { to, label ->
            adding = false
            env.draft.edit { pg -> pg.copy(relations = pg.relations + Relation(to, label)) }
        },
    )
}

@Composable
private fun RelationRow(name: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "$name 문서 열기", onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        // 관계 이름 = 남보라.
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Cv.colors.link, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
