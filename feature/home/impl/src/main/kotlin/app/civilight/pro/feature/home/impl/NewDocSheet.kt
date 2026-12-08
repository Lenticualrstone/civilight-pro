package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.delay

/** 새 문서 시트의 「장」 선택값(위키 분류 id와 겹치지 않는 값). */
internal const val KindChapter = "~chapter"

/**
 * 새 문서 시트: 이름 한 칸이면 끝(인물은 소속을 고를 수 있다).
 * - 개요에서([fixedKind] = null): 맨 위 분류 막대(장 · 인물 · 국가 · 세력 · 장소 · 용어 · 사용자 분류)로 고른다.
 * - 분류 페이지에서: 그 분류로 바로 만든다(막대 없음).
 * 만들면 [onCreated]로 새 장 또는 문서의 키를 넘긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewDocSheet(
    store: ProjectStore,
    fixedKind: String?,
    onDismiss: () -> Unit,
    onCreated: (NavKey) -> Unit,
) {
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val categories = meta?.categories.orEmpty()
    var kind by rememberSaveable { mutableStateOf(fixedKind ?: Category.Character) }
    var name by rememberSaveable { mutableStateOf("") }
    var affiliation by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val kindName = if (kind == KindChapter) "장" else categories.firstOrNull { it.id == kind }?.name ?: "문서"
    val isChapter = kind == KindChapter
    // ProjectStore.createChapter가 빈 제목에 붙이는 번호와 같게.
    val nextChapterNo = (chapters.maxOfOrNull { it.index } ?: -1) + 2
    val canCreate = isChapter || name.isNotBlank()

    fun submit() {
        if (!canCreate) return
        val key: NavKey = if (isChapter) {
            val c = store.createChapter(name)
            ChapterKey(store.projectId, c.id)
        } else {
            val p = store.createPage(kind, name, affiliation.takeIf { kind == Category.Character })
            PageKey(store.projectId, p.id)
        }
        onCreated(key)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, contentWindowInsets = { WindowInsets(0) }) {
        // 시트는 자기 창에 그려지므로, 글쇠판 · 포커스도 시트 안에서 다룬다.
        val keyboard = LocalSoftwareKeyboardController.current
        // 시트가 열리면 바로 이름 칸에 글쇠판을 올린다.
        LaunchedEffect(Unit) {
            delay(120)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(if (fixedKind == null) "새 문서" else "새 $kindName", style = MaterialTheme.typography.titleLarge)

            if (fixedKind == null) {
                // 맨 위 분류 막대.
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val options = listOf(Triple(KindChapter, "장", null as String?)) + categories.map { Triple(it.id, it.name, it.icon) }
                    options.forEach { (id, label, icon) ->
                        FilterChip(
                            selected = kind == id,
                            onClick = { kind = id },
                            label = { Text(label) },
                            leadingIcon = {
                                Icon(if (icon == null) Icons.Outlined.EditNote else CvIcons.category(icon), null, Modifier.size(18.dp))
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(if (isChapter) "장 제목" else "이름") },
                placeholder = { Text(if (isChapter) "비워 두면 「${nextChapterNo}장」" else "$kindName 이름") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canCreate) { keyboard?.hide(); submit() } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )

            if (kind == Category.Character) {
                AffiliationPicker(pages, affiliation) { affiliation = it }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
                Button(onClick = { keyboard?.hide(); submit() }, enabled = canCreate, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("만들기") }
            }
        }
    }
}

/** 소속으로 고를 수 있는 문서(국가 · 세력)와 보이는 이름(「북해 연합 › 등불조합」). */
internal fun affiliationOptions(pages: List<WikiPage>): List<Pair<WikiPage, String>> {
    val live = pages.filter { !it.archived }
    val byId = live.associateBy { it.id }
    val collator = koreanCollator()
    val nations = live.filter { it.kind == Category.Nation }.sortedWith(compareBy(collator) { it.title })
    val factions = live.filter { it.kind == Category.Faction }
    val out = mutableListOf<Pair<WikiPage, String>>()
    for (n in nations) {
        out += n to n.title
        factions.filter { it.affiliation == n.id }.sortedWith(compareBy(collator) { it.title })
            .forEach { out += it to "${n.title} › ${it.title}" }
    }
    factions.filter { f -> f.affiliation == null || byId[f.affiliation]?.kind != Category.Nation }
        .sortedWith(compareBy(collator) { it.title })
        .forEach { out += it to it.title }
    return out
}

/** 소속 고르기(선택). 국가와 세력 문서를 보여 준다. */
@Composable
internal fun AffiliationPicker(pages: List<WikiPage>, selected: String?, onSelect: (String?) -> Unit) {
    val options = remember(pages) { affiliationOptions(pages) }
    val label = options.firstOrNull { it.first.id == selected }?.second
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
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("소속 (선택)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        label ?: if (options.isEmpty()) "국가나 세력 문서가 아직 없어요" else "없음",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (label == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("없음") }, onClick = { onSelect(null); open = false })
            options.forEach { (p, text) ->
                DropdownMenuItem(
                    text = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(CvIcons.category(if (p.kind == Category.Nation) "flag" else "shield"), null) },
                    onClick = { onSelect(p.id); open = false },
                )
            }
        }
    }
}

internal fun koreanCollator(): java.text.Collator = java.text.Collator.getInstance(java.util.Locale.KOREAN)
