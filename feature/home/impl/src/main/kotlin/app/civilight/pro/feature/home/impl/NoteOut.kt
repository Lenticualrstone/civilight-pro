package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.Flusher
import app.civilight.pro.core.ui.GivePlace
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalFlusher
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.NoteHand
import app.civilight.pro.core.ui.NoteSender
import app.civilight.pro.core.ui.SentNote
import app.civilight.pro.core.ui.rememberNoteHand
import app.civilight.pro.core.ui.rememberNoteSender
import app.civilight.pro.core.ui.ro
import kotlinx.coroutines.launch

/** 메모 목록에서 보내기. 끌어 놓기 · 메뉴 · 시트가 모두 여기로 와서 같은 결과(줄의 글 · 알림 · 되돌리기)를 낸다. */
@Stable
internal class NoteOut(private val app: AppContainer, private val sender: NoteSender, private val flusher: Flusher, private val here: String?) {
    internal lateinit var hand: NoteHand
    internal var lines: List<NoteLine> = emptyList()

    /** 이 화면을 보는 동안, 들어와 있는 프로젝트로 보낸 메모와 그 자리. */
    private val given = mutableStateMapOf<String, GivePlace>()

    /** 둘째 줄. 방금 보낸 메모는 「위키로 보냄 · 원래 글」. */
    fun desc(l: NoteLine, copy: AppCopy): String = given[l.id]?.let { sentDesc(if (it == GivePlace.Wiki) copy.wiki else copy.manuscript, l.desc) } ?: l.desc

    /** 들어와 있는 프로젝트로 보낸다. [fly] = 메뉴로 보냈으니 종이가 줄에서 떠난다(끌어 놓았으면 이미 날고 있다). */
    fun give(id: String, to: GivePlace, fly: Boolean) {
        val project = here ?: return
        // 옆 칸에서 쓰던 글까지 함께 간다.
        flusher.flush()
        app.scope.launch {
            val s = if (to == GivePlace.Wiki) sender.toWiki(id, project) else sender.toManuscript(id, project)
            if (s != null) sent(s, fly) else sender.failed(project)
        }
    }

    fun sent(s: SentNote, fly: Boolean) {
        val l = lines.firstOrNull { it.id == s.noteId }
        val to = if (s.chapter) GivePlace.Manuscript else GivePlace.Wiki
        val was = given[s.noteId]
        if (l != null && s.projectId == here) {
            if (fly) hand.send(l.id, l.title, l.desc, to)
            given[l.id] = to
        }
        sender.tell(s) { if (was == null) given.remove(s.noteId) else given[s.noteId] = was; if (l != null) hand.back(l.id, l.title, l.desc, to) }
    }
}

internal fun sentDesc(place: String, desc: String): String = listOf("${place.ro()} 보냄", desc).filter { it.isNotEmpty() }.joinToString(" · ")

@Composable
internal fun rememberNoteOut(lines: List<NoteLine>): NoteOut {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val flusher = LocalFlusher.current
    val here = LocalShell.current.project
    val sender = rememberNoteSender()
    val out = remember(app, sender, flusher, here) { NoteOut(app, sender, flusher, here) }
    out.hand = rememberNoteHand({ here?.let(sender::refusal) }, { notice.show(it) }) { id, to -> out.give(id, to, fly = false) }
    SideEffect { out.lines = lines }
    return out
}
