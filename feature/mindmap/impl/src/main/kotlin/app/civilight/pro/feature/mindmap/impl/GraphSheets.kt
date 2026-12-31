package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSearch
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.RowCheck
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.gwaWa

/** [typing]이 끝나는 순간 키보드를 내린다. 시트가 다 닫힌 뒤에 키보드가 따로 내려가지 않고 함께 내려간다. */
@Composable
internal fun KeyboardWith(typing: Boolean) {
    val keyboard = LocalSoftwareKeyboardController.current
    val was = remember { booleanArrayOf(false) }
    LaunchedEffect(typing) { if (was[0] && !typing) keyboard?.hide(); was[0] = typing }
}

/** 이은 두 카드의 관계 이름과 방향. 이름은 비워 두고 나중에 적어도 된다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JoinSheet(g: Graph) {
    val open = g.kept.to != null
    KeyboardWith(open)
    val now = if (open) g.name(g.kept.from) to g.name(g.kept.to) else null
    // 닫히는 동안에도 이름이 남는다.
    var last by remember { mutableStateOf(now) }
    if (now != null && now != last) last = now
    val (a, b) = last ?: return CvSheet(false, {}, "") {}
    val wide = Cv.frame.wide
    val focus = remember { FocusRequester() }
    CvSheet(open, g::leaveLink, "${a.cut(12).gwaWa()} ${b.cut(12)}의 관계") {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        val field = @Composable {
            CvField(
                g.kept.label, { g.kept.label = it }, "관계 이름", Modifier.focusRequester(focus), placeholder = if (wide) "예: 스승" else "관계 이름",
                options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { g.join() }),
            )
        }
        if (wide) LabeledField("관계 이름") { field() } else field()
        FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for ((w, t) in listOf(Way.Out to "${a.cut(10)} → ${b.cut(10)}", Way.In to "${b.cut(10)} → ${a.cut(10)}", Way.Both to "서로")) CvChip(t, g.kept.way == w, { g.aimWay(w) })
        }
        PrimaryButton("연결", g::join, if (wide) Modifier.padding(top = 16.dp).align(Alignment.End) else Modifier.padding(top = 16.dp).fillMaxWidth())
    }
}

/** 시트에 늘어놓을 것 하나. [on] = 이미 관계도에 있는 카드의 id. */
internal class Choice(val card: CardInfo, val item: Item, val on: String?) { val key get() = card.page?.id ?: card.chapterId.orEmpty() }

/** 페이지 추가: 관계도에 없는 것 여럿을 골라 한꺼번에 놓는다. */
@Composable
internal fun AddSheet(open: Boolean, onDismiss: () -> Unit, title: String, all: List<Choice>, store: ProjectStore, tones: Tones, newPage: String, onNewPage: (() -> Unit)?, onText: () -> Unit, onAdd: (List<Item>) -> Unit) {
    val picked = remember { mutableStateListOf<String>() }
    var find by remember { mutableStateOf("") }
    // 고르다 닫혀도(던지기 · 뒤로) 고른 것은 남는다. 추가한 뒤에만 비운다.
    LaunchedEffect(open) { if (open) find = "" }
    val rest = all.filter { it.on == null }
    val chosen = rest.filter { it.key in picked }
    CvSheet(open, onDismiss, title, scroll = false, footer = if (rest.isEmpty()) null else ({
        PrimaryButton(if (chosen.size > 1) "${chosen.size}개 추가" else "추가", { onAdd(chosen.map { it.item }); picked.clear() }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty(), alternatives = listOf("추가", "00개 추가"))
    })) {
        val q = find.trim()
        val shown = SearchText.pick(rest, q, { it.card.title }, { it.card.desc })
        if (rest.size > 6) CvSearch(find, { find = it }, "이름으로 검색")
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            if (q.isEmpty()) {
                if (onNewPage != null) item("~새 페이지") { CvRow(newPage, onClick = onNewPage, lead = { RowIcon(Ic.Plus) }) }
                item("~글 카드") { CvRow("글 카드", onClick = onText, lead = { RowIcon(Ic.Text) }, line = onNewPage != null) }
            }
            if (shown.isEmpty() && q.isNotEmpty()) item("~없음") { None(q) }
            items(shown, { it.key }) { c ->
                val on = c.key in picked
                CvRow(
                    c.card.title, onClick = { if (on) picked -= c.key else picked += c.key }, lead = { CardMark(c.card, store, tones) }, desc = c.card.desc,
                    end = { RowCheck(on) }, line = c !== shown.first() || q.isEmpty(), role = Role.Checkbox,
                )
            }
        }
    }
}

/** 페이지 검색: 관계도에 있으면 그 카드로 가고, 없으면 놓는다. */
@Composable
internal fun FindSheet(open: Boolean, onDismiss: () -> Unit, title: String, all: List<Choice>, store: ProjectStore, tones: Tones, canAdd: Boolean, word: String, onShow: (String) -> Unit, onAdd: (Item) -> Unit) = CvSheet(open, onDismiss, title, scroll = false) {
    var find by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val q = find.trim()
    val hits = SearchText.pick(all, q, { it.card.name }, { it.card.desc })
    val here = hits.filter { it.on != null }; val away = if (canAdd) hits.filter { it.on == null } else emptyList()
    CvSearch(find, { find = it }, "이름으로 검색", Modifier.focusRequester(focus), onSearch = { here.firstOrNull()?.let { onShow(it.on!!) } ?: away.singleOrNull()?.let { onAdd(it.item) } })
    LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
        if (here.isEmpty() && away.isEmpty()) item("~없음") { if (q.isEmpty()) Text("카드 없음", Modifier.padding(vertical = 20.dp), style = Cv.type.note, color = Cv.colors.sub) else None(q) }
        items(here, { it.on!! }) { c -> CvRow(c.card.name, onClick = { onShow(c.on!!) }, lead = { CardMark(c.card, store, tones) }, desc = c.card.desc.ifEmpty { null }, line = c !== here.first()) }
        if (away.isNotEmpty()) {
            item("~밖") { Text("${word}에 없음 · 누르면 추가", Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }, style = Cv.type.caption, color = Cv.colors.sub) }
            items(away, { "+" + it.key }) { c -> CvRow(c.card.title, onClick = { onAdd(c.item) }, lead = { CardMark(c.card, store, tones) }, desc = c.card.desc, end = { RowIcon(Ic.Plus) }, line = c !== away.first()) }
        }
    }
}

@Composable
private fun None(q: String) = Text("「${q.cut(20)}」 없음", Modifier.padding(vertical = 20.dp), style = Cv.type.note, color = Cv.colors.sub)
