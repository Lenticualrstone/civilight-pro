package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSearch
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.format.SearchText
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.WikiPage

/** 지금 화면의 찾기를 자판(Ctrl + K)으로 여는 길. 찾기가 없는 화면에서는 비어 있어 검색 화면으로 간다. */
class FindDoor { var open: (() -> Unit)? = null }

val LocalFindDoor = staticCompositionLocalOf { FindDoor() }

/** 찾기가 있는 화면이 단다. */
@Composable
fun OnFindKey(open: () -> Unit) {
    val door = LocalFindDoor.current
    val now by rememberUpdatedState(open)
    DisposableEffect(door) {
        val mine = { now() }
        door.open = mine
        onDispose { if (door.open === mine) door.open = null }
    }
}

/**
 * 「페이지와 장 찾기」: 쓰던 화면 위에서 이름으로 찾아 연다. 접은 화면은 시트, 펼친 화면은 위에서 72 내려온 대화상자.
 * 아무것도 적지 않았을 때는 [voices](이 장의 화자)와 최근에 연 것. 본문까지 뒤지는 것은 검색 화면([onBody])에 맡긴다.
 *
 * [now] = 지금 보는 장이나 페이지(최근에서 뺀다). [focus]면 열리자마자 입력란에 커서 — 쓰던 중이면 키보드가 이어진다.
 * [onMake]가 null이면(읽기 전용) 「만들기」가 없다.
 */
@Composable
fun FindSheet(
    open: Boolean, onDismiss: () -> Unit, store: ProjectStore, now: String?, focus: Boolean, voices: List<WikiPage> = emptyList(),
    onPage: (WikiPage) -> Unit, onChapter: (Chapter) -> Unit, onMake: ((name: String) -> Unit)?, onBody: (query: String) -> Unit,
) = CvSheet(open, onDismiss, "페이지와 장 찾기", scroll = false, dialogWidth = FindWidth, dialogTop = FindTop, titleShown = false) {
    val session = LocalAppContainer.current.session
    val copy = LocalAppCopy.current
    val wide = Cv.frame.wide
    val pages by store.pages.collectAsState()
    val chapters by store.chapters.collectAsState()
    val meta by store.meta.collectAsState()
    val tones = rememberTones(store)
    val all = remember(pages, chapters) { findable(pages, chapters) }
    var recent by remember { mutableStateOf(session.recent(store.projectId)) }
    var text by remember { mutableStateOf("") }
    val q = text.trim()
    val names = remember { koreanCollator() }
    val found = remember(all, q, recent) { findNamed(all, q, recent, names) }
    val lately = remember(all, recent, now) { recentItems(all, recent, now) }
    val list = rememberLazyListState()
    val field = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) runCatching { field.requestFocus() } }
    // 글이 바뀌면 가장 잘 맞은 것이 늘 맨 위에 보이게.
    LaunchedEffect(q) { list.scrollToItem(0) }

    fun pick(x: FindItem) { x.page?.let(onPage); x.chapter?.let(onChapter) }
    fun kindOf(x: FindItem): String = x.page?.let { p -> meta?.categories?.firstOrNull { it.id == p.kind }?.name.orEmpty() } ?: copy.manuscript

    fun LazyListScope.rows(xs: List<FindItem>, desc: (FindItem) -> String) = items(xs, { it.key }) { x ->
        CvRow(
            x.name, onClick = { pick(x) }, desc = desc(x).ifBlank { null }, marks = SearchText.ranges(x.name, q),
            lead = { if (x.page != null) PageMark(x.page, store, tones, size = 32.dp) else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { RowIcon(Ic.Pen) } },
        )
    }

    CvSearch(
        text, { text = it }, "페이지와 장 이름", Modifier.padding(top = if (wide) 16.dp else 0.dp).focusRequester(field),
        // 자판의 검색: 맨 위의 것을 연다. 맞는 이름이 없으면 본문에서.
        onSearch = { if (q.isNotEmpty()) found.firstOrNull()?.let(::pick) ?: onBody(q) },
    )
    // 접은 화면은 높이를 정해 둔다. 결과가 줄어도 입력란이 내려앉지 않게. 펼친 화면은 위 끝이 붙어 있어 아래로만 늘고 준다.
    LazyColumn(Modifier.weight(1f, fill = false).then(if (wide) Modifier else Modifier.height(ListHeight)).fillMaxWidth().padding(top = 8.dp), list) {
        if (q.isEmpty()) {
            if (voices.isNotEmpty()) {
                item("~화자") { Section("이 장의 화자", Modifier.padding(top = 8.dp), line = false) }
                items(voices.take(MostVoices), { "화자:${it.id}" }) { p ->
                    CvRow(p.title.ifBlank { "이름 없음" }, onClick = { onPage(p) }, lead = { PageMark(p, store, tones, size = 32.dp) }, desc = p.subtitle.ifBlank { null })
                }
            }
            if (lately.isNotEmpty()) {
                item("~최근") {
                    Section("최근에 연 것", Modifier.padding(top = 8.dp), line = false) {
                        QuietButton("지우기", { session.clearRecent(store.projectId); recent = emptyList() }, edge = EdgeAlign.End, description = "최근에 연 것 지우기")
                    }
                }
                rows(lately, ::kindOf)
            } else if (voices.isEmpty()) item("~빈칸") { Hush("최근에 연 것 없음") }
        } else {
            if (found.isEmpty()) item("~없음") { Hush("이름이 같은 페이지와 장 없음") }
            rows(found, ::kindOf)
            if (onMake != null && !hasPage(all, q)) item("~만들기") { QuietButton("「$q」 페이지 만들기", { onMake(q) }, icon = Ic.Plus, edge = EdgeAlign.Start) }
            item("~본문") { QuietButton("본문에서 「$q」 검색", { onBody(q) }, icon = Ic.Search, edge = EdgeAlign.Start) }
        }
    }
}

@Composable
private fun Hush(text: String) = Text(text, Modifier.padding(vertical = 16.dp), style = Cv.type.note, color = Cv.colors.sub)

private val FindWidth = 480.dp
private val FindTop = 72.dp
private val ListHeight = 440.dp
/** 화자가 많은 장에서도 최근에 연 것이 첫 화면에 걸치게. 나머지는 이름으로 찾는다. */
private const val MostVoices = 5
