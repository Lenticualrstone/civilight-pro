package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.ui.AffiliationField
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.affiliationAllowed
import app.civilight.pro.core.ui.affiliationLabel
import app.civilight.pro.core.ui.affiliationOptions
import app.civilight.pro.core.ui.EventParentField
import app.civilight.pro.core.ui.EventTimeField
import app.civilight.pro.core.ui.displayText
import app.civilight.pro.core.ui.eventParentOptions
import app.civilight.pro.core.ui.parseEventYear
import app.civilight.pro.core.model.EventTime
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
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
import androidx.compose.material.icons.filled.Star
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
    /** 각주 · 관계를 제자리에서 고칠 수 있는지(풀린 문서). */
    val inline: Boolean = false,
    /** 머리 · 인포박스 시트 열기(고칠 수 없으면 null). */
    val onEditHead: (() -> Unit)? = null,
    /** 조사 노트의 메모(머리 · 인포박스 · 소속 · 관계 · 자물쇠 없음, `[[`로 만드는 새 문서 = 새 메모, 노드 블록 없음). */
    val note: Boolean = false,
) {
    /** 머리 · 인포박스 시트 안: 입력칸 모양. */
    fun forSheet() = PageEnv(page, pages, byId, categories, true, draft, open, store, onEditPortrait, inline, null, note)
}

// ─────────────────────────── 머리 ───────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PageHeader(env: PageEnv) {
    val p = env.page
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    if (!env.editing) Row(
        Modifier.then(env.onEditHead?.let { Modifier.clickable(onClickLabel = "기본 정보 · 인포박스 편집", onClick = it) } ?: Modifier),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top,
    ) {
        // 프로필이 있을 때만 보인다(없으면 글만).
        if (p.portrait != null) HeaderPortrait(p, env.store, 72.dp, onEdit = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // 사건: 제목 위에 때(금 — 장 번호와 같은 「번호 · 차례」 역할).
            if (p.isEvent) Text(
                p.time.displayText() ?: copy.timeUnknown,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (p.time.displayText() != null) Cv.colors.mark else cs.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f, fill = false).semantics { heading() })
                // 즐겨찾기: 제목 옆 작은 금 별.
                if (p.favorite) Icon(Icons.Filled.Star, copy.favorites, Modifier.padding(start = 6.dp).size(18.dp), tint = Cv.colors.mark)
            }
            if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            val aff = p.affiliation?.let { env.byId[it] }
            if (aff != null) {
                // 누르는 동안에만 낱말 뒤에 옅은 남보라 면(나무위키식 링크). 회색 물결은 쓰지 않는다.
                val src = remember { MutableInteractionSource() }
                val active = linkActive(src)
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = "${aff.title} 문서 열기") { env.open(aff.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(CvIcons.category(env.categories.iconOf(aff.kind)), null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(if (p.isEvent) "${copy.parentEvent} " else "소속 ", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    // 다른 문서 링크: 남보라 글자 + 밑줄.
                    Text(
                        aff.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
                        color = Cv.colors.link,
                        modifier = Modifier.linkTint(active),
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
            if (p.isEvent) {
                // 연도 칸 글은 따로 들고 있다(「-」만 친 동안에도 칸이 지워지지 않게).
                var yearText by rememberSaveable(p.id) { mutableStateOf(p.time?.year?.toString().orEmpty()) }
                val t = p.time ?: EventTime()
                EventTimeField(
                    yearText = yearText, approx = t.approx, text = t.text,
                    onYearText = { v -> yearText = v; env.draft.edit(typing = true) { it.copy(time = (it.time ?: EventTime()).copy(year = parseEventYear(v))) } },
                    onApprox = { v -> env.draft.edit { it.copy(time = (it.time ?: EventTime()).copy(approx = v)) } },
                    onText = { v -> env.draft.edit(typing = true) { it.copy(time = (it.time ?: EventTime()).copy(text = v)) } },
                )
                EventParentField(
                    current = p.affiliation?.let { env.byId[it] },
                    options = remember(env.pages, p.id) { eventParentOptions(env.pages, p.id) },
                    hasChildren = env.pages.any { it.isEvent && it.affiliation == p.id && !it.archived },
                    onPick = { id -> env.draft.edit { it.copy(affiliation = id) } },
                )
            } else if (affiliationAllowed(p.kind)) AffiliationField(
                current = p.affiliation?.let { env.byId[it] },
                options = remember(env.pages, p.id, p.kind) { affiliationOptions(env.pages, p.kind, p.id) },
                label = affiliationLabel(p.kind),
                onPick = { id -> env.draft.edit { it.copy(affiliation = id) } },
            )
        }
    }
}

@Composable
private fun TagChip(tag: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        // 태그 = 보조 정보: 라일락 글자 · 테(시안 10 「나」).
        border = BorderStroke(1.dp, Cv.colors.subtle.copy(alpha = 0.6f)),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Text("#$tag", style = MaterialTheme.typography.labelMedium, color = Cv.colors.subtle, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

// ─────────────────────────── 인포박스 ───────────────────────────

/**
 * 인포박스. 읽기 모드에서 값이 빈 행은 숨기고, 보일 행이 없으면 상자도 그리지 않는다.
 * 사건: 맨 위 「때」 행은 저장하지 않고 머리의 때를 그대로 보인다(둘이 어긋나지 않게). 풀린 사건 문서는
 * 템플릿이 깐 빈 행도 「비어 있음」으로 보여 채울 자리를 알린다(시안 16 2부).
 */
@Composable
internal fun Infobox(env: PageEnv, modifier: Modifier = Modifier, showHeader: Boolean = true) {
    val p = env.page
    val eventTime = if (p.isEvent) p.time.displayText() else null
    val showBlank = p.isEvent && env.inline
    val visible = p.infobox.filter { it.value.isNotBlank() || (showBlank && it.label.isNotBlank()) }
    if (!env.editing && visible.isEmpty() && eventTime == null) return
    // 머리 띠: 테마가 반대 색 띠로 정했으면 그 띠 + 띠 위 금, 아니면 금의 옅은 면 + 금 라벨.
    val headOnBand = Cv.surfaces.infoboxHeader == "inverse"
    val (headBg, headFg) = if (headOnBand) Cv.surfaceColors("infoboxHeader") else Cv.colors.markContainer to MaterialTheme.colorScheme.onSurface
    val headLabel = if (headOnBand) Cv.colors.markOnBand else Cv.colors.mark
    val markLine = Cv.colors.markLine
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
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
                if (eventTime != null) InfoRowView(InfoField(copy.time, eventTime), env, mark = true)
                visible.forEachIndexed { i, f ->
                    if (i > 0 || eventTime != null) Hairline(Modifier.padding(horizontal = 14.dp))
                    InfoRowView(f, env)
                }
            } else {
                if (p.isEvent) {
                    Text(
                        "${copy.time} · ${eventTime ?: copy.timeUnknown} — " +
                            copy.say("위 「${copy.time}」 칸을 따라가요", "위 「${copy.time}」 칸을 따른다"),
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                    Hairline(Modifier.padding(horizontal = 14.dp))
                }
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
private fun InfoRowView(f: InfoField, env: PageEnv, mark: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val target = f.link?.let { env.byId[it] }
    // 연결된 값은 누르는 동안에만 낱말 뒤에 옅은 남보라 면(회색 물결 대신).
    val src = remember { MutableInteractionSource() }
    val active = linkActive(src) && target != null
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (target != null) Modifier.clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = "${target.title} 문서 열기") { env.open(target.id) } else Modifier)
            .heightIn(min = if (target != null) 48.dp else 40.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 사건의 「관련 인물 · 세력」이 한 줄에 들어가게 조금 넓게.
        Text(f.label, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(if (env.page.isEvent) 104.dp else 84.dp))
        Spacer(Modifier.width(8.dp))
        val blank = f.value.isBlank()
        Text(
            if (blank) "비어 있음" else f.value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (target != null || mark) FontWeight.SemiBold else FontWeight.Normal,
                textDecoration = if (target != null) TextDecoration.Underline else null,
            ),
            color = when {
                blank -> cs.onSurfaceVariant
                target != null -> Cv.colors.link
                mark -> Cv.colors.mark
                else -> cs.onSurface
            },
            modifier = Modifier.weight(1f, fill = false).linkTint(active),
        )
    }
}

@Composable
private fun InfoRowEdit(i: Int, f: InfoField, env: PageEnv, onLink: () -> Unit) {
    val copy = LocalAppCopy.current
    val size = env.page.infobox.size
    val target = f.link?.let { env.byId[it] }
    var confirmRemove by remember { mutableStateOf(false) }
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
                onRemove = { confirmRemove = true },
            )
        }
    }
    if (confirmRemove) ConfirmDialog(
        title = "「${f.label.ifBlank { "항목 ${i + 1}" }}」 행을 " + copy.say("삭제할까요?", "지울까?"),
        body = copy.say("인포박스에서 이 행이 사라져요. 되돌릴 수 없어요.", "인포박스에서 이 행이 사라진다. 되돌릴 수 없다."),
        confirm = "삭제",
        onDismiss = { confirmRemove = false },
        onConfirm = { confirmRemove = false; env.draft.edit { p -> p.copy(infobox = p.infobox.filterIndexed { j, _ -> j != i }) } },
    )
}

/** 위로 · 아래로 · 삭제 버튼 묶음. */
@Composable
private fun MoveRemoveButtons(what: String, canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit) {
    IconButton(onClick = onUp, enabled = canUp) { Icon(Icons.Outlined.KeyboardArrowUp, "$what 위로") }
    IconButton(onClick = onDown, enabled = canDown) { Icon(Icons.Outlined.KeyboardArrowDown, "$what 아래로") }
    IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "$what 삭제") }
}

// ─────────────────────────── 각주 ───────────────────────────

@Composable
internal fun Footnotes(env: PageEnv) {
    val p = env.page
    val notes = p.sortedFootnotes()
    if (!env.inline && notes.none { it.body.isNotBlank() }) return
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    var removeNote by remember { mutableStateOf<String?>(null) }
    removeNote?.let { id ->
        ConfirmDialog(
            title = copy.say("각주 ${id}번을 삭제할까요?", "각주 ${id}번을 지울까?"),
            body = copy.say("각주 내용과 본문의 [$id] 표시가 함께 삭제돼요. 되돌릴 수 없어요.", "각주 내용과 본문의 [$id] 표시가 함께 지워진다. 되돌릴 수 없다."),
            confirm = "삭제",
            onDismiss = { removeNote = null },
            onConfirm = {
                removeNote = null
                val tok = app.civilight.pro.core.format.WikiText.noteToken(id)
                env.draft.edit { pg ->
                    pg.copy(
                        footnotes = pg.footnotes.filter { it.id != id },
                        blocks = pg.blocks.map { b -> if (tok in b.text) b.copy(text = b.text.replace(tok, "")) else b },
                    )
                }
            },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("각주", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Hairline()
        Spacer(Modifier.size(4.dp))
        notes.forEach { n ->
            if (!env.inline) {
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
                IconButton(onClick = { removeNote = n.id }) {
                    Icon(Icons.Outlined.Delete, "각주 ${n.id} 삭제")
                }
            }
        }
        if (env.inline) {
            TextButton(
                onClick = { env.draft.edit { pg -> pg.copy(footnotes = pg.footnotes + Footnote(nextFootnoteId(pg), "")) } },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(CvIcons.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("각주 추가")
            }
            Text(
                copy.say(
                    "본문을 쓰다가 키보드 위 「각주」를 누르면 커서 자리에 바로 넣어요.",
                    "본문을 적다 키보드 위 「각주」를 누르면 커서 자리에 바로 꽂힌다.",
                ),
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
    var removeRel by remember { mutableStateOf<Int?>(null) }
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    removeRel?.let { idx ->
        val name = p.relations.getOrNull(idx)?.let { env.byId[it.to]?.title }.orEmpty()
        ConfirmDialog(
            title = copy.say("「$name」 관계를 삭제할까요?", "「$name」 관계를 지울까?"),
            body = copy.say(
                "이 문서와 「$name」 사이의 관계가 사라져요(두 문서는 그대로). 되돌릴 수 없어요.",
                "이 문서와 「$name」 사이의 관계가 사라진다. 두 문서는 그대로다. 되돌릴 수 없다.",
            ),
            confirm = "삭제",
            onDismiss = { removeRel = null },
            onConfirm = { removeRel = null; env.draft.edit { pg -> pg.copy(relations = pg.relations.filterIndexed { j, _ -> j != idx }) } },
        )
    }

    if (env.inline || out.isNotEmpty()) Column {
        Text("관계", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp))
        if (out.isEmpty()) Text(copy.say("아직 연결된 문서가 없어요.", "아직 연결된 문서가 없군."), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
        out.forEach { (i, r, target) ->
            Hairline()
            if (!env.inline) RelationRow(target.title, r.label) { env.open(target.id) }
            else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.45f))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = r.label,
                    onValueChange = { v -> env.draft.edit(typing = true) { pg -> pg.copy(relations = pg.relations.mapIndexed { j, x -> if (j == i) x.copy(label = v) else x }) } },
                    label = { Text("관계 이름") }, singleLine = true, modifier = Modifier.weight(0.55f),
                )
                IconButton(onClick = { removeRel = i }) {
                    Icon(Icons.Outlined.Delete, "${target.title} 관계 삭제")
                }
            }
        }
        if (env.inline) TextButton(onClick = { adding = true }, modifier = Modifier.heightIn(min = 48.dp)) {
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
