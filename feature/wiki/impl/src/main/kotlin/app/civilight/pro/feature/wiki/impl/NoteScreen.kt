package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.SaveSlot
import app.civilight.pro.core.ui.SendNoteSheet
import app.civilight.pro.core.ui.SentNote
import app.civilight.pro.core.ui.noteText
import app.civilight.pro.core.ui.rememberNoteSender
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.rememberTextSender
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.feature.wiki.api.NoteKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 지금 화면에 있는 메모와 그 수. 접고 펴며 자리를 옮기는 사이에는 빈 메모를 치우지 않는다. */
private val OpenNotes = HashMap<String, Int>()

/** 메모 한 장: 페이지와 같은 편집기에서 제목 · 속성 · 관계를 뺀 것. 첫 줄이 제목이다. */
@Composable
internal fun NoteDetailScreen(key: NoteKey) {
    val store = rememberProjectStore(ProjectRepository.NOTES_ID)
    val pages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val inPane = LocalInPane.current
    val live = pages.firstOrNull { it.id == key.noteId }
    val stored = lastSeen(key.noteId, live)
    if (stored == null) {
        Column(Modifier.fillMaxSize()) {
            PageBar("")
            if (loaded && !inPane) CvEmpty("${copy.memo} 없음", "삭제된 ${copy.memo}") { SecondaryButton("뒤로", { nav.back() }) }
        }
        return
    }
    val tones = rememberTones(store)
    // 웹에서 고치는 동안에도 새로 만든 메모는 고칠 수 있다.
    val readOnly = live == null || (rememberReadOnly(store) && store.pageReadOnly(key.noteId))
    val desk = rememberPageDesk(store, key.noteId, note = true)
    DisposableEffect(key.noteId) {
        OpenNotes[key.noteId] = (OpenNotes[key.noteId] ?: 0) + 1
        onDispose {
            OpenNotes[key.noteId] = (OpenNotes[key.noteId] ?: 1) - 1
            app.scope.launch {
                // 하나뿐인 블록을 지우고 나왔으면, 되돌리기가 떠 있는 동안은 돌아올 메모를 남겨 둔다.
                desk.awaitUndoGone()
                delay(400)
                if ((OpenNotes[key.noteId] ?: 0) <= 0) { OpenNotes.remove(key.noteId); if (store.isBlankNote(key.noteId)) store.deletePage(key.noteId) }
            }
        }
    }
    FollowStore(desk, stored, readOnly)
    LaunchedEffect(key.noteId) { app.session.touchRecent(ProjectRepository.NOTES_ID, "page", key.noteId) }
    val p = desk.page ?: stored
    val notes = remember(pages) { pages.filter { it.kind == Category.Note } }
    val numbers = remember(p.blocks) { numbersOf(p) }
    val ctx = rememberRichCtx(pages, numbers)
    val calls = rememberEditorCalls(desk) { nav.go(NoteKey(it)) }

    // 새 메모와 공유로 받은 메모: 마지막 글의 끝에 커서.
    var landed by rememberSaveable(key.noteId) { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!key.focusEnd || landed || readOnly) return@LaunchedEffect
        landed = true
        p.blocks.lastOrNull { it.isText }?.let { desk.ed.focus(it.id) }
    }

    var more by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val share = rememberTextSender()
    val sender = rememberNoteSender()
    val trasher = rememberTrasher(app)
    val send = { calls.leave(); sending = true }
    PageFrame(
        desk, p, notes, emptyList(), ctx, !readOnly, calls, name = "note:${key.noteId}",
        bar = { named ->
            val name = p.title.ifBlank { "제목 없음" }
            PageBar(if (named) name else "", crumbs = listOf(Crumb(copy.notes) { calls.leave(); nav.back() }, Crumb(name))) {
                if (!readOnly) SaveSlot(store)
                // 자리를 지키고, 할 수 없으면 흐리게만.
                if (!readOnly) IconBtn(Ic.Undo, "되돌리기", { desk.draft.undo() }, enabled = desk.draft.canUndo)
                if (!readOnly) IconBtn(Ic.Tack, if (p.favorite) "상단 고정 해제" else "상단에 고정", { desk.draft.flag { it.copy(favorite = !it.favorite) } }, tint = if (p.favorite) Cv.colors.accent else Cv.colors.on, on = p.favorite)
                Box {
                    IconBtn(Ic.More, "더 보기", { more = true })
                    CvMenu(more, { more = false }, buildList {
                        add(MenuItem("${copy.project.ro()} 보내기", Ic.Right, onClick = send))
                        add(MenuItem("공유", Ic.Send) { calls.leave(); noteText(desk.page ?: p, store::plainText).let { if (it.isEmpty()) notice.show("공유할 글 없음") else share(it) } })
                        if (!readOnly) add(MenuItem("삭제", Ic.Trash, danger = true) { calls.leave(); trasher.page(store, p) { if (!inPane && (nav.current as? NoteKey)?.noteId == p.id) nav.back() } })
                    }, title = "더 보기")
                }
            }
        },
        head = {}, side = null,
        hint = { b -> "내용 입력".takeIf { p.blocks.size == 2 && p.blocks[1].id == b.id && b.isBare } },
        tail = { gap ->
            footnotes(desk, p, numbers, ctx, gap, !readOnly)
            if (!store.isBlankNote(p.id)) item("~보내기") { SecondaryButton("${copy.project.ro()} 보내기", send, Modifier.padding(top = 16.dp), icon = Ic.Right) }
        },
        tailKeys = if (p.footnotes.isEmpty()) emptyList() else listOf("~각주") + notesInOrder(p, numbers).map { "각주:${it.id}" },
    )
    EditorSheets(desk, p, notes, emptyList(), ctx, tones, !readOnly, calls)
    // 보내기 앞의 「보낸 곳」. 되돌리면 이것으로 돌아간다.
    val was = remember(sending) { store.page(p.id)?.sentTo }
    SendNoteSheet(sending, { sending = false }, p.id) { projectId, pageId ->
        sending = false
        sender.tell(SentNote(p.id, projectId, pageId, chapter = false, was = was))
    }
}
