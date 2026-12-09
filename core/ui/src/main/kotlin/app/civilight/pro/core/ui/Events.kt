package app.civilight.pro.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage

/*
 * 사건 · 연표(시안 16)의 공용 조각: 때 글, 때 칸, 속한 사건 고르기, 연표 순서.
 * 새 문서 시트(core:ui) · 위키 문서 머리(wiki) · 분류 페이지 연표(home)가 함께 쓴다.
 */

/** 연도 글: 299 → 「299년」, −120 → 「전 120년」, ~경이면 「212년경」. */
fun eventYearLabel(year: Int, approx: Boolean = false): String =
    (if (year < 0) "전 ${-year}년" else "${year}년") + if (approx) "경" else ""

/** 연표 왼쪽 칸의 짧은 연도(숫자만): 299 → 「299」, −120 → 「전 120」. */
fun eventYearShort(year: Int): String = if (year < 0) "전 ${-year}" else "$year"

/** 문서 머리 · 인포박스에 보일 때: 대신 보일 글이 있으면 그 글, 없으면 연도 글, 둘 다 없으면 null. */
fun EventTime?.displayText(): String? {
    if (this == null) return null
    text.trim().takeIf { it.isNotEmpty() }?.let { return it }
    return year?.let { eventYearLabel(it, approx) }
}

/** 연표 순서: 연도 → 같은 해 순서([WikiPage.order]) → 이름. 연도 없는 사건(때 모름)은 맨 뒤. */
fun eventComparator(collator: java.text.Collator = java.text.Collator.getInstance(java.util.Locale.KOREAN)): Comparator<WikiPage> =
    compareBy<WikiPage>({ it.time?.year == null }, { it.time?.year ?: 0 }, { it.order ?: Int.MAX_VALUE })
        .thenBy(collator) { it.title }

/**
 * 「속한 사건」 후보: 사건 중 큰 사건(자기는 속한 사건이 없는 것)만, 자기 자신은 빼고 — 두 단까지.
 * 이미 아래에 사건을 둔 사건은 다른 사건에 속할 수 없다(세 단이 되지 않게) → 빈 목록.
 */
fun eventParentOptions(pages: List<WikiPage>, selfId: String? = null): List<WikiPage> {
    val events = pages.filter { it.kind == Category.Event && !it.archived }
    if (selfId != null && events.any { it.affiliation == selfId }) return emptyList()
    return events.filter { it.id != selfId && it.affiliation == null }.sortedWith(eventComparator())
}

/** 이 사건에 속한 사건(때 순서). */
fun childEvents(pages: List<WikiPage>, parentId: String): List<WikiPage> =
    pages.filter { it.kind == Category.Event && !it.archived && it.affiliation == parentId }.sortedWith(eventComparator())

/** 연도 칸의 글 → 연도. 「−」(유니코드 빼기) · 「-」 둘 다 받는다. 숫자가 없으면 null. */
fun parseEventYear(text: String): Int? {
    val t = text.trim().replace('−', '-')
    if (t.isEmpty() || t == "-") return null
    return t.toIntOrNull()
}

/** 연도 칸에 넣을 수 있는 글만 남긴다: 맨 앞 빼기 하나 + 숫자 6자리까지. */
fun filterEventYear(text: String): String {
    val t = text.replace('−', '-')
    val neg = t.startsWith("-")
    val digits = t.filter { it.isDigit() }.take(6)
    return (if (neg) "-" else "") + digits
}

/**
 * 「때」 칸(시안 16 1부): 연도 숫자 하나 + 「~경」 + 대신 보일 글(선택).
 * 연도가 있어야 연표에서 순서가 잡히고, 보이고 싶은 글(「제국력 312년 봄」)은 아래 칸에.
 */
@Composable
fun EventTimeField(
    yearText: String,
    approx: Boolean,
    text: String,
    onYearText: (String) -> Unit,
    onApprox: (Boolean) -> Unit,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = yearText,
                onValueChange = { onYearText(filterEventYear(it)) },
                label = { Text("${copy.time} (선택)") },
                placeholder = { Text("연도") },
                suffix = { Text("년") },
                singleLine = true,
                colors = accentTextFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .toggleable(value = approx, role = Role.Checkbox, onValueChange = onApprox)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = approx, onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = Cv.colors.accent, checkmarkColor = Cv.colors.onAccent),
                )
                Spacer(Modifier.width(4.dp))
                Text("~경", style = MaterialTheme.typography.bodyLarge)
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            label = { Text("${copy.timeText} (선택)") },
            placeholder = { Text("예: 제국력 312년 봄") },
            singleLine = true,
            colors = accentTextFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            copy.say(
                "기준(0년) 앞은 −로 적어요(예: −120 → 「전 120년」). 비워 두면 ${copy.timeline} 맨 아래 「${copy.timeUnknown}」에 놓여요.",
                "기준(0년) 앞은 −로 적는다(예: −120 → 「전 120년」). 비워 두면 ${copy.timeline} 맨 아래 「${copy.timeUnknown}」에 놓인다.",
            ),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
    }
}

/**
 * 「속한 사건」 고르기 칸(펼침 메뉴). 큰 사건만, 때 순서, 오른쪽에 때. 「없음 — 큰 사건」이 맨 위.
 * [hasChildren]이면 이 사건 아래에 이미 사건이 있어 고를 수 없다는 안내만.
 */
@Composable
fun EventParentField(current: WikiPage?, options: List<WikiPage>, hasChildren: Boolean = false, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            Surface(
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, cs.outline),
                color = cs.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(enabled = !hasChildren, role = Role.DropdownList, onClickLabel = "${copy.parentEvent} 선택") { open = true },
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${copy.parentEvent} (선택)", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        Text(
                            current?.title ?: if (options.isEmpty() && !hasChildren) copy.say("선택할 사건 문서가 아직 없어요", "고를 사건 문서가 아직 없군") else copy.noParentEvent,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (current != null) cs.onSurface else cs.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!hasChildren) Icon(Icons.Outlined.ArrowDropDown, null)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 400.dp)) {
                DropdownMenuItem(
                    text = { Text(copy.noParentEvent) },
                    leadingIcon = { Icon(Icons.Outlined.Close, null, tint = cs.onSurfaceVariant) },
                    trailingIcon = if (current == null) ({ Icon(Icons.Outlined.Check, null) }) else null,
                    onClick = { onPick(null); open = false },
                )
                if (options.isNotEmpty()) Text(
                    "${copy.time}순 · ${copy.subEvents.iGa()} 아닌 사건만",
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                )
                options.forEach { e ->
                    val sel = current?.id == e.id
                    DropdownMenuItem(
                        text = { Text(e.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(CvIcons.category(CategoryIcon.Event), null, tint = cs.onSurfaceVariant) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                e.time.displayText()?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Cv.colors.mark) }
                                if (sel) { Spacer(Modifier.width(6.dp)); Icon(Icons.Outlined.Check, null) }
                            }
                        },
                        modifier = if (sel) Modifier.background(Cv.colors.accentContainer) else Modifier,
                        onClick = { onPick(e.id); open = false },
                    )
                }
            }
        }
        if (hasChildren) Text(
            copy.say(
                "이 사건에 이미 ${copy.subEvents.iGa()} 있어 다른 사건 아래에 넣을 수 없어요(두 단까지).",
                "이미 ${copy.subEvents.iGa()} 있는 사건이라 다른 사건 아래로는 넣을 수 없다(두 단까지).",
            ),
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
    }
}

/** 이름 옆 작은 때 표시(목록 줄): 금빛 작은 글. 때가 없으면 아무것도 그리지 않는다. */
@Composable
fun EventTimeTag(time: EventTime?, modifier: Modifier = Modifier) {
    val t = time.displayText() ?: return
    Text(t, style = MaterialTheme.typography.labelMedium, color = Cv.colors.mark, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
