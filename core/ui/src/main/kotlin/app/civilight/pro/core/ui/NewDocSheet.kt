package app.civilight.pro.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.delay

/*
 * 새 문서 시트 하나(시안 15 · 1부). 개요의 +, 분류 페이지의 +, 위키 목록의 + 가 모두 이 시트를 연다.
 * 긴 캡슐(장 · 인물 · 국가 · 세력 · 장소 · 용어 · 사건 · 「그 밖 ▾」) → 이름 → 한 줄 설명(선택) → (사건이면 때) → 소속(분류에 따라).
 * 소속 위계: 1단 국가(또는 나라에 속하지 않은 국가급 세력), 2단 그 나라의 세력.
 * 인물 · 사용자 분류는 「국가 › 세력」 중에서, 세력은 「속한 국가」만, 국가 · 장소 · 용어는 소속 칸 없음.
 * 사건(시안 16)은 소속 칸이 「속한 사건」(큰 사건만, 두 단까지)이고, 「때」 칸이 더해진다.
 */

/** 새 문서 시트의 「장」 선택값(위키 분류 id와 겹치지 않는 값). */
const val KindChapter = "~chapter"

/** 소속 후보 한 줄. [parent]가 있으면 2단(그 국가에 속한 세력) — 「국가 › 세력」. */
class AffOption(val page: WikiPage, val parent: WikiPage?)

/** 소속 칸이 있는 분류: 국가 · 장소 · 용어는 없음, 세력은 「속한 국가」, 인물 · 사용자 분류는 국가 › 세력. */
fun affiliationAllowed(kind: String) = kind != Category.Nation && kind != Category.Place && kind != Category.Term && kind != KindChapter

fun affiliationLabel(kind: String) = when (kind) {
    Category.Faction -> "속한 국가 (선택)"
    Category.Event -> "상위 사건 (선택)"
    else -> "소속 (선택)"
}

/**
 * 소속 후보(단계). 1단 = 국가 또는 국가급 세력(속한 국가가 없는 세력), 2단 = 그 국가에 속한 세력.
 * 세력은 국가만 고른다(위아래가 뒤집히지 않게). 새 문서 시트와 머리 시트가 같은 목록을 쓴다.
 */
fun affiliationOptions(pages: List<WikiPage>, kind: String, selfId: String? = null): List<AffOption> {
    val collator = java.text.Collator.getInstance(java.util.Locale.KOREAN)
    val live = pages.filter { !it.archived && it.id != selfId }
    val nations = live.filter { it.kind == Category.Nation }.sortedWith(compareBy(collator) { it.title })
    if (kind == Category.Faction) return nations.map { AffOption(it, null) }
    val factions = live.filter { it.kind == Category.Faction }.sortedWith(compareBy(collator) { it.title })
    val nationIds = nations.map { it.id }.toSet()
    val nested = nations.flatMap { n -> listOf(AffOption(n, null)) + factions.filter { it.affiliation == n.id }.map { AffOption(it, n) } }
    val loose = factions.filter { it.affiliation !in nationIds }.map { AffOption(it, null) }
    return nested + loose
}

/** 시트 · 입력란의 초점 색 = 강조(보라). */
@Composable
fun accentTextFieldColors(): TextFieldColors {
    val a = Cv.colors.accent
    return OutlinedTextFieldDefaults.colors(
        cursorColor = a,
        focusedBorderColor = a,
        focusedLabelColor = a,
        selectionColors = TextSelectionColors(handleColor = a, backgroundColor = a.copy(alpha = 0.3f)),
    )
}

/**
 * 소속 고르기 칸(펼침 메뉴). 「국가 › 그 나라의 세력」 묶음과 「나라에 속하지 않은 세력(국가급)」 묶음,
 * 2단은 들여 쓰고, 고른 줄에는 체크.
 */
@Composable
fun AffiliationField(current: WikiPage?, options: List<AffOption>, label: String = "소속 (선택)", onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    val parentOf = options.firstOrNull { it.page.id == current?.id }?.parent
    Box {
        Surface(
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, cs.outline),
            color = cs.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.DropdownList, onClickLabel = "소속 선택") { open = true },
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    Text(
                        current?.let { c -> parentOf?.let { "${it.title} › ${c.title}" } ?: c.title }
                            ?: if (options.isEmpty()) copy.say("선택할 국가 · 세력 문서가 아직 없어요", "고를 국가 · 세력 문서가 아직 없군") else "없음",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (current != null) cs.onSurface else cs.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Outlined.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 400.dp)) {
            DropdownMenuItem(text = { Text("없음") }, onClick = { onPick(null); open = false },
                trailingIcon = if (current == null) ({ Icon(Icons.Outlined.Check, null) }) else null)
            val nested = options.filter { it.parent != null || it.page.kind == Category.Nation }
            val loose = options.filter { it.parent == null && it.page.kind != Category.Nation }
            @Composable
            fun header(t: String) = Text(
                t, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
            )
            @Composable
            fun row(o: AffOption) {
                val nation = o.page.kind == Category.Nation
                val sel = current?.id == o.page.id
                DropdownMenuItem(
                    text = { Text(o.page.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(CvIcons.category(if (nation) "flag" else "shield"), null, tint = cs.onSurfaceVariant) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (nation) "국가" else "세력", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            if (sel) { Spacer(Modifier.width(6.dp)); Icon(Icons.Outlined.Check, null) }
                        }
                    },
                    modifier = Modifier
                        .then(if (sel) Modifier.background(Cv.colors.accentContainer) else Modifier)
                        .padding(start = if (o.parent != null) 22.dp else 0.dp),
                    onClick = { onPick(o.page.id); open = false },
                )
            }
            if (nested.isNotEmpty()) {
                if (nested.any { it.parent != null }) header("국가 › 그 나라의 세력") else header("국가")
                nested.forEach { row(it) }
            }
            if (loose.isNotEmpty()) {
                header("나라에 속하지 않은 세력(국가급)")
                loose.forEach { row(it) }
            }
        }
    }
}

/**
 * 새 문서 시트.
 * - [fixedKind]가 null이면 맨 위 긴 캡슐로 분류를 고른다. 있으면 캡슐 없이 그 분류로(분류 페이지 · 위키 목록 칩).
 * - [allowChapter]면 캡슐 첫 칸이 「장」.
 * - 사용자 분류는 캡슐 끝 「그 밖 ▾」 한 칸에 모은다. [onAddCategory]가 있으면 그 메뉴 끝에 「분류 추가」.
 * 만들면 [onCreated]에 (분류, 새 id)를 넘긴다. 장이면 분류 = [KindChapter].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewDocSheet(
    store: ProjectStore,
    fixedKind: String?,
    allowChapter: Boolean,
    onDismiss: () -> Unit,
    onCreated: (kind: String, id: String) -> Unit,
    onAddCategory: (() -> Unit)? = null,
) {
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val categories = meta?.categories.orEmpty()
    val defaultKind = fixedKind ?: Category.Character
    var kind by rememberSaveable { mutableStateOf(defaultKind) }
    var name by rememberSaveable { mutableStateOf("") }
    var subtitle by rememberSaveable { mutableStateOf("") }
    var affiliation by rememberSaveable { mutableStateOf<String?>(null) }
    var yearText by rememberSaveable { mutableStateOf("") }
    var approx by rememberSaveable { mutableStateOf(false) }
    var timeText by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val copy = LocalAppCopy.current

    val isChapter = kind == KindChapter
    val kindName = if (isChapter) "장" else categories.firstOrNull { it.id == kind }?.name ?: "문서"
    // ProjectStore.createChapter가 빈 제목에 붙이는 번호와 같게.
    val nextChapterNo = (chapters.maxOfOrNull { it.index } ?: -1) + 2
    val canCreate = isChapter || name.isNotBlank()

    fun submit() {
        if (!canCreate) return
        if (isChapter) {
            val c = store.createChapter(name.trim())
            onCreated(KindChapter, c.id)
        } else {
            val time = if (kind == Category.Event) EventTime(parseEventYear(yearText), approx, timeText.trim()) else null
            val p = store.createPage(kind, name.trim(), affiliation.takeIf { affiliationAllowed(kind) }, subtitle.trim(), time)
            onCreated(kind, p.id)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, contentWindowInsets = { WindowInsets(0) }) {
        // 시트는 자기 창에 그려지므로, 글쇠판 · 포커스도 시트 안에서 다룬다.
        val keyboard = LocalSoftwareKeyboardController.current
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
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(if (fixedKind == null) "새 문서" else "새 $kindName", style = MaterialTheme.typography.titleLarge)

            if (fixedKind == null) KindCapsule(
                categories = categories,
                allowChapter = allowChapter,
                selected = kind,
                // 분류를 바꾸면 소속은 비운다(사건의 「속한 사건」과 다른 분류의 소속은 후보가 다르다).
                onSelect = { if (it != kind) affiliation = null; kind = it },
                onAddCategory = onAddCategory,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(if (isChapter) "장 제목" else "이름") },
                placeholder = { Text(if (isChapter) "비워 두면 「${nextChapterNo}장」" else "$kindName 이름") },
                singleLine = true,
                colors = accentTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = if (isChapter) ImeAction.Done else ImeAction.Next),
                keyboardActions = KeyboardActions(onDone = { if (canCreate) { keyboard?.hide(); submit() } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            if (!isChapter) OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                label = { Text("한 줄 설명 (선택)") },
                placeholder = { Text(subtitlePlaceholder(kind)) },
                singleLine = true,
                colors = accentTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canCreate) { keyboard?.hide(); submit() } }),
                modifier = Modifier.fillMaxWidth(),
            )

            if (kind == Category.Event) {
                EventTimeField(
                    yearText = yearText, approx = approx, text = timeText,
                    onYearText = { yearText = it }, onApprox = { approx = it }, onText = { timeText = it },
                )
                EventParentField(
                    current = affiliation?.let { id -> pages.firstOrNull { it.id == id } },
                    options = remember(pages) { eventParentOptions(pages) },
                    onPick = { affiliation = it },
                )
            } else if (affiliationAllowed(kind)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AffiliationField(
                        current = affiliation?.let { id -> pages.firstOrNull { it.id == id } },
                        options = remember(pages, kind) { affiliationOptions(pages, kind) },
                        label = affiliationLabel(kind),
                        onPick = { affiliation = it },
                    )
                    if (kind == Category.Faction) Text(
                        copy.say("비워 두면 국가급 세력으로 분류 페이지 1단에 놓여요.", "비워 두면 국가급 세력으로 분류 페이지 1단에 놓인다."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
                Button(onClick = { keyboard?.hide(); submit() }, enabled = canCreate, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("만들기") }
            }
        }
    }
}

private fun subtitlePlaceholder(kind: String) = when (kind) {
    Category.Character -> "예: 견습 항해사"
    Category.Nation -> "예: 등대로 이어진 북쪽 섬나라"
    Category.Faction -> "예: 안개 속 항로를 파는 사람들"
    Category.Place -> "예: 북해 연합의 큰 항구"
    Category.Term -> "예: 안개 속에서 들리는 목소리"
    Category.Event -> "예: 겨울 내내 항구가 막힘"
    else -> ""
}

/**
 * 긴 캡슐(확정 시안의 분류 막대). 칸을 고르게 나누고 고른 칸만 흰 면 + 테.
 * 기본 분류(인물 · 국가 · 세력 · 장소 · 용어 · 사건) 앞에 「장」, 사용자 분류는 끝의 「그 밖 ▾」 한 칸에.
 */
@Composable
internal fun KindCapsule(
    categories: List<Category>,
    allowChapter: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    onAddCategory: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val builtin = Category.Defaults.map { d -> categories.firstOrNull { it.id == d.id } ?: d }
    val extra = categories.filter { c -> Category.Defaults.none { it.id == c.id } }
    val slots = buildList {
        if (allowChapter) add(KindChapter to "장")
        builtin.forEach { add(it.id to it.name) }
    }
    var moreOpen by remember { mutableStateOf(false) }
    val extraSel = extra.firstOrNull { it.id == selected }
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.surfaceContainerHigh, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        @Composable
        fun Slot(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
            Box(
                modifier
                    .heightIn(min = 40.dp)
                    .then(
                        if (on) Modifier
                            .background(cs.surface, RoundedCornerShape(999.dp))
                            .border(1.dp, cs.outline, RoundedCornerShape(999.dp))
                        else Modifier,
                    )
                    .selectable(selected = on, role = Role.Tab, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                    color = if (on) cs.onSurface else cs.onSurfaceVariant,
                )
            }
        }
        slots.forEach { (id, label) -> Slot(label, selected == id, Modifier.weight(1f)) { onSelect(id) } }
        if (extra.isNotEmpty()) Box(Modifier.weight(1.4f)) {
            Slot("${extraSel?.name ?: "기타"} ▾", extraSel != null, Modifier.fillMaxWidth()) { moreOpen = true }
            DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                extra.forEach { c ->
                    DropdownMenuItem(
                        text = { Text(c.name) },
                        leadingIcon = { Icon(CvIcons.category(c.icon), null, Modifier.size(20.dp)) },
                        trailingIcon = if (c.id == selected) ({ Icon(Icons.Outlined.Check, null) }) else null,
                        onClick = { moreOpen = false; onSelect(c.id) },
                    )
                }
                if (onAddCategory != null) {
                    if (extra.isNotEmpty()) HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("분류 추가") },
                        leadingIcon = { Icon(Icons.Outlined.Add, null) },
                        onClick = { moreOpen = false; onAddCategory() },
                    )
                }
            }
        }
    }
}
