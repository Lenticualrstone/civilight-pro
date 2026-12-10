package app.civilight.pro.feature.mindmap.impl

import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.CvModalBottomSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.ListRow
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.NodeRole
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.iGa

// 노드 화면의 대화상자 · 시트.

/** 글 노드(메모 · 각주 · 분기) 쓰기/수정. */
@Composable
internal fun TextNodeDialog(role: String, initial: String, editing: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val copy = LocalAppCopy.current
    val (title, label, placeholder) = when (role) {
        NodeRole.Footnote -> Triple(if (editing) "각주 수정" else "각주 달기", "각주 내용", "예: 3장에서 다시 나온다")
        NodeRole.Branch -> Triple(if (editing) "분기 수정" else "분기 추가", "갈림길 이름 (선택)", "예: 대답할까?")
        else -> Triple(if (editing) "메모 수정" else "메모", "메모", copy.say("떠오른 생각을 적어 두세요", "떠오른 생각을 적어 두자"))
    }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val can = role == NodeRole.Branch || value.text.isNotBlank()
    val focus = remember { FocusRequester() }
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // 칸이 붙은 뒤에 초점을 준다(대화상자 창 안에서).
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            OutlinedTextField(
                colors = accentFieldColors(),
                value = value, onValueChange = { value = it },
                label = { Text(label) }, placeholder = { Text(placeholder) },
                singleLine = role == NodeRole.Branch,
                minLines = if (role == NodeRole.Note) 3 else 1,
                maxLines = if (role == NodeRole.Note) 8 else 3,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(imeAction = if (role == NodeRole.Branch) ImeAction.Done else ImeAction.Default),
                keyboardActions = KeyboardActions(onDone = { if (can) onSave(value.text.trim()) }),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(value.text.trim()) }, enabled = can) { Text(if (editing) "저장" else "추가") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/**
 * 관계 이름 시트. 새 선이면 「이름 없이 연결」, 있던 선이면 「선 삭제」.
 * [isRelation] = 문서 노드 사이(위키 관계와 같은 데이터).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LabelSheet(
    fromTitle: String,
    toTitle: String,
    initial: String,
    isNew: Boolean,
    isRelation: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val copy = LocalAppCopy.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var label by rememberSaveable { mutableStateOf(initial) }
    CvModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (isNew) "관계 연결" else "관계 이름", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(fromTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(toTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            Text(
                "${fromTitle}에게 ${josa(toTitle, "은", "는")}…" +
                    if (isRelation) "\n" + copy.say("${copy.wiki} 문서의 「관계」에도 같이 저장돼요.", "${copy.wiki} 문서의 「관계」에도 함께 적힌다.") else "",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                colors = accentFieldColors(),
                value = label, onValueChange = { label = it },
                label = { Text("관계 이름 (선 위에 보여요)") }, placeholder = { Text("예: 스승") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(label.trim()) }),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RelationChips.forEach { s ->
                    FilterChip(
                        selected = label.trim() == s, onClick = { label = s }, label = { Text(s) },
                        colors = subtleChipColors(), border = subtleChipBorder(label.trim() == s),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isNew) TextButton(onClick = onDismiss) { Text("이름 없이 연결") }
                else TextButton(onClick = onDelete) { Text("선 삭제", color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onSave(label.trim()) }) { Text("저장") }
            }
        }
    }
}

/** 노드 노트(조사 노트) 이름 변경. */
@Composable
internal fun RenameMapDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val copy = LocalAppCopy.current
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${copy.noteMap} 이름") },
        text = {
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            OutlinedTextField(
                colors = accentFieldColors(),
                value = value, onValueChange = { value = it },
                label = { Text("이름") }, placeholder = { Text("예: 북쪽 항구 조사") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(value.text.trim()) }),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(value.text.trim()) }) { Text("저장") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 떠 있는 + : 무엇을 추가할지. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddSheet(available: Int, onDismiss: () -> Unit, onDocs: () -> Unit, onNote: () -> Unit, onBranch: () -> Unit, noteMode: Boolean = false) {
    val copy = LocalAppCopy.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    CvModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("노드 추가", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            if (noteMode) ListRow(
                "${copy.memo} 카드",
                supporting = if (available > 0) copy.say(
                    "${copy.notes}의 ${copy.memo.eulReul()} 카드로 추가해요 (추가할 수 있는 ${copy.memo} $available)",
                    "${copy.notes}의 ${copy.memo.eulReul()} 카드로 올려 두자 (추가할 수 있는 ${copy.memo} $available)",
                ) else copy.say("추가할 수 있는 ${copy.memo.iGa()} 없어요", "더 올릴 ${copy.memo.iGa()} 없군."),
                icon = Icons.Outlined.Description, onClick = if (available > 0) onDocs else null,
            ) else ListRow(
                "문서 노드",
                supporting = if (available > 0) copy.say(
                    "${copy.wiki} 문서 · 장을 노드로 추가해요 (추가할 수 있는 문서 $available)",
                    "${copy.wiki} 문서 · 장을 노드로 올려 두자 (추가할 수 있는 문서 $available)",
                ) else copy.say("추가할 수 있는 문서가 없어요", "더 올릴 문서가 없군."),
                icon = Icons.Outlined.Description, onClick = if (available > 0) onDocs else null,
            )
            ListRow("메모", supporting = "자유롭게 적는 글 상자", icon = Icons.Outlined.StickyNote2, onClick = onNote)
            ListRow("분기", supporting = "이야기가 갈라지는 자리", icon = Icons.Outlined.AccountTree, onClick = onBranch)
        }
    }
}

/**
 * 문서 노드 선택(여럿). 캔버스에 아직 없는, 보관하지 않은 문서와 장만.
 * [noteMode] = 조사 노트의 메모 카드 고르기(분류 이름 「메모」는 화면에서 copy.memo로).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DocPickerSheet(
    pages: List<WikiPage>,
    chapters: List<Chapter>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    title: String = "문서 노드",
    noteMode: Boolean = false,
    onAdd: (List<Doc>) -> Unit,
) {
    val copy = LocalAppCopy.current
    val item = if (noteMode) copy.memo else "문서"
    fun catName(c: Category) = if (c.id == Category.Note) copy.memo else c.name
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    val q = query.trim()
    val shownChapters = remember(chapters, q) { chapters.filter { q.isEmpty() || it.title.contains(q, true) } }
    val groups = remember(pages, categories, q) {
        val live = pages.filter { q.isEmpty() || it.title.contains(q, true) }
        val known = categories.map { it.id }.toSet()
        categories.map { c -> c to live.filter { it.kind == c.id }.sortedBy { it.title } }.filter { it.second.isNotEmpty() } +
            listOfNotNull(live.filter { it.kind !in known }.takeIf { it.isNotEmpty() }?.let { Category("", "기타") to it })
    }
    val allIds = remember(shownChapters, groups) { shownChapters.map { "c:" + it.id } + groups.flatMap { g -> g.second.map { "p:" + it.id } } }
    CvModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (allIds.isNotEmpty()) TextButton(onClick = {
                    if (allIds.all { it in picked }) picked.removeAll(allIds.toSet()) else allIds.forEach { if (it !in picked) picked += it }
                }) { Text(if (allIds.all { it in picked }) "선택 해제" else "전체 선택") }
            }
            SearchField(query, { query = it }, "${item} 이름 검색", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).weight(1f, fill = false)) {
                if (allIds.isEmpty()) item {
                    Text(
                        if (q.isEmpty()) copy.say("추가할 수 있는 ${item.iGa()} 없어요.", "더 올릴 ${item.iGa()} 없군.")
                        else copy.say("「$q」에 맞는 ${item.iGa()} 없어요.", "「$q」에 걸리는 ${item.iGa()} 없군."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
                if (shownChapters.isNotEmpty()) item(key = "h-ch") { SectionLabel(copy.manuscript) }
                items(shownChapters, key = { "c:" + it.id }) { c ->
                    PickRow(c.title, "장", Icons.Outlined.HistoryEdu, "c:" + c.id in picked) { on -> if (on) picked += "c:" + c.id else picked -= "c:" + c.id }
                }
                groups.forEach { (cat, list) ->
                    item(key = "h-" + cat.id) { SectionLabel(catName(cat)) }
                    items(list, key = { "p:" + it.id }) { p ->
                        PickRow(p.title, p.subtitle.ifBlank { catName(cat) }, CvIcons.category(cat.icon), "p:" + p.id in picked) { on ->
                            if (on) picked += "p:" + p.id else picked -= "p:" + p.id
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("취소") }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = picked.isNotEmpty(),
                    onClick = {
                        val pageById = pages.associateBy { it.id }
                        val chById = chapters.associateBy { it.id }
                        val docs = picked.mapNotNull { k ->
                            when {
                                k.startsWith("p:") -> pageById[k.removePrefix("p:")]?.let { Doc.Page(it) }
                                k.startsWith("c:") -> chById[k.removePrefix("c:")]?.let { Doc.Ch(it) }
                                else -> null
                            }
                        }
                        onAdd(docs)
                    },
                ) { Text(if (picked.isEmpty()) "추가" else "${picked.size}개 추가") }
            }
        }
    }
}

@Composable
private fun PickRow(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Cv.colors.accent, checkmarkColor = Cv.colors.onAccent))
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 확인 대화상자(삭제 등). */
@Composable
internal fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
