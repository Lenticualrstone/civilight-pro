package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage

/** 분류 아이콘을 머리카락 선 상자에 담는다(분류는 색이 아니라 모양 · 아이콘으로 가른다). */
@Composable
internal fun CategoryBadge(icon: String, size: Dp = 36.dp, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Box(
        Modifier
            .size(size)
            .border(BorderStroke(1.dp, Cv.colors.hairline), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(CvIcons.category(icon), null, Modifier.size(size * 0.55f), tint = tint)
    }
}

internal fun List<Category>.iconOf(kind: String): String = firstOrNull { it.id == kind }?.icon ?: app.civilight.pro.core.model.CategoryIcon.Generic
internal fun List<Category>.nameOf(kind: String): String = firstOrNull { it.id == kind }?.name ?: "분류 없음"

/** 소속이 될 수 있는 문서: 국가 · 세력(보관하지 않은 것). */
internal fun affiliationCandidates(pages: List<WikiPage>, excludeId: String? = null): List<WikiPage> =
    pages.filter { !it.archived && it.id != excludeId && (it.kind == Category.Nation || it.kind == Category.Faction) }
        .sortedWith(compareBy({ if (it.kind == Category.Nation) 0 else 1 }, { it.title }))

/**
 * 새 문서 대화상자. [fixedKind]가 있으면 그 분류로 바로 만들고, 없으면 맨 위에서 분류를 고른다.
 * 인물이면 소속(국가 · 세력)을 고를 수 있다(선택).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewPageDialog(
    categories: List<Category>,
    fixedKind: String?,
    pages: List<WikiPage>,
    onDismiss: () -> Unit,
    onCreate: (kind: String, title: String, subtitle: String, affiliation: String?) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(fixedKind ?: categories.firstOrNull()?.id ?: Category.Character) }
    var name by rememberSaveable { mutableStateOf("") }
    var subtitle by rememberSaveable { mutableStateOf("") }
    var affiliation by rememberSaveable { mutableStateOf<String?>(null) }
    val candidates = remember(pages) { affiliationCandidates(pages) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val canCreate = name.isNotBlank()
    val create = {
        if (canCreate) onCreate(kind, name.trim(), subtitle.trim(), affiliation.takeIf { kind == Category.Character })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (fixedKind != null) "새 ${categories.nameOf(fixedKind)} 문서" else "새 문서") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (fixedKind == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        categories.forEach { c ->
                            FilterChip(
                                selected = kind == c.id,
                                onClick = { kind = c.id },
                                label = { Text(c.name) },
                                leadingIcon = { Icon(CvIcons.category(c.icon), null, Modifier.size(18.dp)) },
                                colors = subtleChipColors(), border = subtleChipBorder(kind == c.id),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = name, onValueChange = { name = it },
                    label = { Text("이름") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = subtitle, onValueChange = { subtitle = it },
                    label = { Text("한 줄 설명 (선택)") }, placeholder = { Text("예: 견습 항해사") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { create() }),
                )
                if (kind == Category.Character) {
                    AffiliationField(
                        current = affiliation?.let { id -> pages.firstOrNull { it.id == id } },
                        candidates = candidates,
                        onPick = { affiliation = it },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = create, enabled = canCreate) { Text("만들기") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 소속 고르기 칸(펼침 메뉴). 국가 · 세력 문서만 나온다. */
@Composable
internal fun AffiliationField(current: WikiPage?, candidates: List<WikiPage>, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.DropdownList, onClickLabel = "소속 고르기") { open = true },
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("소속 (선택)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        current?.title ?: if (candidates.isEmpty()) "국가 · 세력 문서가 아직 없습니다" else "없음",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (current != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            DropdownMenuItem(text = { Text("없음") }, onClick = { onPick(null); open = false })
            candidates.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(CvIcons.category(if (p.kind == Category.Nation) "flag" else "shield"), null) },
                    onClick = { onPick(p.id); open = false },
                )
            }
        }
    }
}

/**
 * 문서 고르기(찾기 + 목록). [allowNone]이면 맨 위에 「연결 없음」.
 * 인포박스 연결 · 소속 · 본문 링크 넣기에 쓴다.
 */
@Composable
internal fun PagePickerDialog(
    title: String,
    pages: List<WikiPage>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onPick: (WikiPage?) -> Unit,
    allowNone: Boolean = false,
    noneLabel: String = "연결 없음",
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(pages, query) {
        pages.filter { !it.archived && (query.isBlank() || it.title.contains(query.trim(), true) || it.subtitle.contains(query.trim(), true)) }
            .sortedBy { it.title }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            Column(Modifier.padding(vertical = 20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.size(12.dp))
                SearchField(query, { query = it }, "문서 이름으로 찾기", Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    if (allowNone) item {
                        PickRow(onClick = { onPick(null) }) {
                            Icon(Icons.Outlined.LinkOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(noneLabel, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    items(shown, key = { it.id }) { p ->
                        PickRow(onClick = { onPick(p) }) {
                            CategoryBadge(categories.iconOf(p.kind), 32.dp)
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = listOf(categories.nameOf(p.kind), p.subtitle).filter { it.isNotBlank() }.joinToString(" · ")
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (shown.isEmpty()) item {
                        Text(
                            if (query.isBlank()) "고를 문서가 없습니다. 위키에서 먼저 문서를 만드세요." else "「${query.trim()}」에 맞는 문서가 없습니다.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("취소") }
                }
            }
        }
    }
}

@Composable
private fun PickRow(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** 분류 바꾸기. */
@Composable
internal fun CategoryDialog(categories: List<Category>, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("분류 바꾸기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                categories.forEach { c ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(selected = c.id == current, role = Role.RadioButton) { onPick(c.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = c.id == current, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Cv.colors.accent))
                        Spacer(Modifier.width(12.dp))
                        Icon(CvIcons.category(c.icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(c.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

/**
 * 관계 추가: 대상 문서 고르기 + 관계 이름(추천 칩).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RelationDialog(
    selfId: String,
    pages: List<WikiPage>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onAdd: (to: String, label: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    var label by rememberSaveable { mutableStateOf("") }
    val shown = remember(pages, query) {
        pages.filter { it.id != selfId && !it.archived && (query.isBlank() || it.title.contains(query.trim(), true)) }.sortedBy { it.title }
    }
    val can = target != null && label.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("관계 추가") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("대상 문서", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SearchField(query, { query = it }, "문서 이름으로 찾기")
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                    items(shown, key = { it.id }) { p ->
                        val sel = p.id == target
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = sel, role = Role.RadioButton) { target = p.id }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RadioButton(selected = sel, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = Cv.colors.accent))
                            Icon(CvIcons.category(categories.iconOf(p.kind)), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (shown.isEmpty()) item {
                        Text("이을 문서가 없습니다.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                    }
                }
                OutlinedTextField(
                    colors = accentFieldColors(),
                    value = label, onValueChange = { label = it }, label = { Text("관계 이름") },
                    placeholder = { Text("예: 스승") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (can) onAdd(target!!, label.trim()) }),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RelationSuggestions.forEach { s ->
                        FilterChip(
                            selected = label == s, onClick = { label = s }, label = { Text(s) },
                            colors = subtleChipColors(), border = subtleChipBorder(label == s),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (can) onAdd(target!!, label.trim()) }, enabled = can) { Text("추가") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 되돌릴 수 없는 일 확인. */
@Composable
internal fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
