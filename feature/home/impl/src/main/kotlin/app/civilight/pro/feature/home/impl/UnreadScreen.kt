package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.UnreadKind
import app.civilight.pro.core.model.UnreadPart
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.rememberExporter
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey

/** 읽지 못한 것이 어디에 있는지. 통째로 읽지 못했으면 갈 곳이 없어 둘 다 null. */
internal data class UnreadPlace(val chapter: Chapter?, val page: WikiPage?)

/** 파일 자리([UnreadPart.path])에서 장이나 페이지를 찾는다: 경로의 한 칸이 그 id인 것. */
internal fun placeOf(part: UnreadPart, chapters: List<Chapter>, pages: List<WikiPage>): UnreadPlace {
    val steps = part.path.split('/').map { it.substringBefore('.') }.toSet()
    return UnreadPlace(chapters.firstOrNull { it.id in steps }, pages.firstOrNull { it.id in steps })
}

/** 읽지 못한 부분: 어디의 무엇인지와 원본 내보내기. 원본은 새로 저장해도 남는다. */
@Composable
fun UnreadScreen(key: UnreadKey) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val link = LocalLinkDoor.current
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val parts by store.unread.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val tones = rememberTones(store)
    val exporter = rememberExporter(app)
    var more by remember { mutableStateOf(false) }
    fun export() = exporter.unread(key.projectId, meta?.title ?: copy.project)

    Column(Modifier.fillMaxSize()) {
        PageBar("") {
            Box {
                IconBtn(Ic.More, "더 보기", { more = true })
                CvMenu(more, { more = false }, buildList {
                    if (link != null) add(MenuItem(link.title, Ic.Globe) { link.start() })
                    add(MenuItem("원본 파일 내보내기", Ic.Download, enabled = !exporter.busy && parts.isNotEmpty(), onClick = { export() }))
                }, title = "더 보기")
            }
        }
        if (!loaded) return@Column
        if (parts.isEmpty()) {
            Column(Modifier.weight(1f).page().padding(bottom = LocalPaperBottom.current)) { CvEmpty("읽지 못한 부분 없음", "모두 읽음") }
            return@Column
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp + LocalPaperBottom.current)) {
            item("head", "head") {
                Column(Modifier.page().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("읽지 못한 부분", Modifier.semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)
                    Text("새로 저장해도 원본은 지워지지 않음", style = Cv.type.note, color = Cv.colors.sub)
                }
            }
            itemsIndexed(parts, { i, p -> "$i-${p.path}" }, { _, _ -> "part" }) { i, p ->
                val place = remember(p, chapters, pages) { placeOf(p, chapters, pages) }
                val open: (() -> Unit)? = when {
                    place.chapter != null -> ({ nav.go(ChapterKey(key.projectId, place.chapter.id)) })
                    place.page != null -> ({ nav.go(PageKey(key.projectId, place.page.id)) })
                    else -> null
                }
                Box(Modifier.page()) {
                    CvRow(p.title.ifBlank { "제목 없음" }, onClick = open, lead = {
                        // 얼굴이 섞여도 글이 한 줄로 서게 앞자리의 폭을 32로 맞춘다.
                        if (place.page != null) PageMark(place.page, store, tones, size = 32.dp)
                        else Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { RowIcon(iconOf(p.kind)) }
                    }, desc = p.detail, line = i > 0)
                }
            }
            item("export", "export") {
                Box(Modifier.page().padding(top = 20.dp)) { SecondaryButton("원본 파일 내보내기", { export() }, icon = Ic.Download, busy = exporter.busy(key.projectId), busyText = "내보내는 중") }
            }
        }
    }
}

private fun iconOf(kind: UnreadKind) = when (kind) {
    UnreadKind.Block, UnreadKind.Chapter -> Ic.Pen
    UnreadKind.Page -> Ic.Page
    UnreadKind.Map -> Ic.Board
}
