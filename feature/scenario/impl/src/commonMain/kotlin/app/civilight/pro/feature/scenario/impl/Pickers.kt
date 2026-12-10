package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.CvDropdownMenu
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.ListRow
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy

/**
 * 화자 고르기(프로필 자리에서 열리는 작은 메뉴).
 * 이 장에서 최근 쓴 화자 → 나머지 인물 → 「이름 없음」 · 「새 인물…」.
 */
@Composable
internal fun SpeakerMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    recent: List<WikiPage>,
    others: List<WikiPage>,
    current: String?,
    onPick: (String?) -> Unit,
    onNew: () -> Unit,
) {
    CvDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 420.dp),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        @Composable
        fun person(p: WikiPage) = DropdownMenuItem(
            text = { Text(p.title, maxLines = 1) },
            leadingIcon = { SpeakerAvatar(p.id, p.title, size = 32.dp, selected = p.id == current) },
            trailingIcon = if (p.id == current) ({ Icon(Icons.Outlined.Check, "지금 화자", tint = Cv.colors.accent) }) else null,
            onClick = { onPick(p.id) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        if (recent.isNotEmpty()) {
            MenuLabel("이 장의 화자 · 최근 쓴 순")
            recent.forEach { person(it) }
        }
        if (others.isNotEmpty()) {
            if (recent.isNotEmpty()) HorizontalDivider(color = Cv.colors.hairline)
            MenuLabel("인물")
            others.forEach { person(it) }
        }
        HorizontalDivider(color = Cv.colors.hairline)
        DropdownMenuItem(
            text = { Text(NoName) },
            leadingIcon = { Icon(Icons.Outlined.PersonOff, null) },
            trailingIcon = if (current == null) ({ Icon(Icons.Outlined.Check, "지금 화자", tint = Cv.colors.accent) }) else null,
            onClick = { onPick(null) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        DropdownMenuItem(
            text = { Text("새 인물…") },
            leadingIcon = { Icon(Icons.Outlined.PersonAdd, null) },
            onClick = onNew,
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
}

@Composable
private fun MenuLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** 이름 한 칸 대화상자(장 제목 바꾸기 · 새 인물). */
@Composable
internal fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ok = value.text.isNotBlank()
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                colors = accentFieldColors(),
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (ok) onConfirm(value.text.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value.text.trim()) }, enabled = ok) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

/**
 * 문서 연결: 프로젝트의 위키 문서와 장을 골라 입력란 커서 자리에 `[[문서 이름]]`을 넣는다.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun DocumentPickerSheet(
    pages: List<WikiPage>,
    chapters: List<Chapter>,
    categories: List<Category>,
    currentChapterId: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val copy = LocalAppCopy.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var query by remember { mutableStateOf("") }
    val catNames = remember(categories) { categories.associate { it.id to it.name } }
    val catIcons = remember(categories) { categories.associate { it.id to it.icon } }
    val q = query.trim()
    val livePages = remember(pages, q) { pages.filter { !it.archived && (q.isEmpty() || it.title.contains(q, true)) }.sortedBy { it.title } }
    val liveChapters = remember(chapters, q) { chapters.filter { !it.archived && it.id != currentChapterId && (q.isEmpty() || it.title.contains(q, true)) } }
    CvModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Text("문서 연결", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                copy.say("선택한 문서 이름이 [[이름]]으로 들어가요. 블록에서 누르면 그 문서가 열려요.", "선택한 문서 이름이 [[이름]]으로 들어간다. 블록에서 누르면 그 문서가 열린다."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            SearchField(query, { query = it }, "문서 이름 검색", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                if (livePages.isEmpty() && liveChapters.isEmpty()) item {
                    Text(
                        if (q.isEmpty()) copy.say("아직 연결할 문서가 없어요. ${copy.wiki} 문서나 다른 장을 만들면 여기에 나와요.", "아직 이어 줄 문서가 없군. ${copy.wiki} 문서나 다른 장을 만들면 여기에 나타난다.")
                        else copy.say("「$q」에 맞는 문서가 없어요.", "「$q」에 걸리는 문서가 없군."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
                if (livePages.isNotEmpty()) item(key = "h-pages") { SectionLabel(copy.wiki) }
                items(livePages, key = { "p-" + it.id }) { p ->
                    ListRow(
                        title = p.title,
                        supporting = listOfNotNull(catNames[p.kind], p.subtitle.takeIf { it.isNotBlank() }).joinToString(" · "),
                        icon = CvIcons.category(catIcons[p.kind] ?: ""),
                        onClick = { onPick(p.title) },
                    )
                }
                if (liveChapters.isNotEmpty()) item(key = "h-chapters") { SectionLabel(copy.manuscript) }
                items(liveChapters, key = { "c-" + it.id }) { c ->
                    ListRow(
                        title = c.title,
                        supporting = "장 · 블록 ${c.order.size}",
                        icon = CvIcons.category("book"),
                        onClick = { onPick(c.title) },
                    )
                }
            }
        }
    }
}
