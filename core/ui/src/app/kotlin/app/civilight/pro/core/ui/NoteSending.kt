package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.NOTE_TITLE_MAX
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.SentTo
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 메모에서 나간 사본. [chapter]면 원고의 새 장, 아니면 위키의 새 페이지. [was] = 보내기 전에 메모에 적혀 있던 보낸 곳(되돌리면 이것으로). */
class SentNote(val noteId: String, val projectId: String, val id: String, val chapter: Boolean, val was: SentTo? = null)

/** 이 프로젝트로는 보내지 못하는 까닭. 보낼 수 있으면 null. 시트의 목록과 끌어 놓는 자리가 같은 기준을 쓴다. */
internal fun sendBar(hidden: Boolean, archived: Boolean, readOnly: Boolean, web: Boolean, project: String): String? = when {
    web -> "웹에서 편집 중 · 연결을 끊은 뒤 가능"
    hidden -> "숨긴 $project · 보내기 불가"
    readOnly -> "읽기 전용 $project · 보내기 불가"
    archived -> "보관된 $project · 보내기 불가"
    else -> null
}

/** 새 페이지의 종류: 고른 것([wanted])이 그 프로젝트에 없으면 용어, 용어도 없으면 첫 종류. */
internal fun sendKind(kinds: List<Category>, wanted: String?): String? =
    (kinds.firstOrNull { it.id == wanted } ?: kinds.firstOrNull { it.id == Category.Term } ?: kinds.firstOrNull())?.id

/**
 * 메모를 장으로: 이름과 문단들. 서식 기호와 링크 표시는 읽는 글로 푼다([noteText]).
 * 원고에 놓을 수 없는 그림과 각주(번호와 글)는 빠진다 — 메모에는 그대로 있다. 글이 없으면 null.
 */
internal fun noteChapter(p: WikiPage, plain: (String) -> String): Pair<String, List<String>>? {
    val text = noteText(p, footnotes = false, plain).trim()
    if (text.isEmpty()) return null
    val first = text.lineSequence().first().trim()
    // 이름에 다 담기지 않는 첫 줄은 본문에도 남긴다.
    val body = if (first.length > NOTE_TITLE_MAX) text else text.substringAfter('\n', "")
    return first.take(NOTE_TITLE_MAX) to body.split(Regex("\n\\s*\n")).map { it.trim('\n').trimEnd() }.filter { it.isNotBlank() }
}

/**
 * 메모를 프로젝트로 보내는 한 길. 끌어 놓기 · 메뉴 · 시트가 모두 이것을 쓴다. 사본이 가고 메모는 그대로 남는다.
 * 되돌리기는 간 사본만 휴지통으로 옮긴다 — 그 사이에 적은 글도 휴지통에 남는다.
 */
@Stable
class NoteSender internal constructor(
    private val app: AppContainer, private val notice: CvNotice, private val copy: () -> AppCopy, private val here: () -> String?, private val open: (RestoreTarget) -> Unit,
) {
    fun refusal(projectId: String): String? {
        val meta = app.projects.projects.value.firstOrNull { it.id == projectId } ?: return "보낼 ${copy().project} 없음"
        return sendBar(projectId in app.settings.settings.value.hiddenProjects, meta.archived, app.projects.isReadOnly(projectId), app.webEdit.locked, copy().project)
    }

    /** 위키의 [kind]로(null이면 [sendKind]). 보내지 못하면 null. */
    suspend fun toWiki(noteId: String, projectId: String, kind: String? = null): SentNote? = quietly {
        if (refusal(projectId) != null) return@quietly null
        val into = kind ?: sendKind(ready(projectId).meta.value?.categories.orEmpty(), null) ?: return@quietly null
        val was = ready(ProjectRepository.NOTES_ID).page(noteId)?.sentTo
        app.projects.sendNote(noteId, projectId, into)?.let { SentNote(noteId, projectId, it, false, was) }
    }

    /** 원고의 맨 끝에 새 장으로. 첫 줄이 장의 이름, 문단마다 지침 하나. */
    suspend fun toManuscript(noteId: String, projectId: String): SentNote? = quietly {
        if (refusal(projectId) != null) return@quietly null
        val notes = ready(ProjectRepository.NOTES_ID)
        val to = ready(projectId)
        // 여기서부터는 쉬지 않고 이어진다(도중에 잠기거나 메모가 바뀌지 않는다).
        val (title, lines) = notes.page(noteId)?.let { noteChapter(it, notes::plainText) } ?: return@quietly null
        if (to.readOnly || app.webEdit.locked) return@quietly null
        val last = to.meta.value?.lastChapterId
        val c = to.createChapter(title)
        if (to.chapter(c.id) == null) return@quietly null
        lines.forEach { to.addBlock(c.id, BlockType.Direction, it) }
        // 「이어 쓰기」가 여는 장은 쓰던 장 그대로.
        if (last != null && to.chapter(last) != null) to.updateMeta { it.copy(lastChapterId = last) }
        SentNote(noteId, projectId, c.id, true)
    }

    /** 보낸 뒤의 알림. 지금 들어와 있는 프로젝트면 「위키로 보냄 · 되돌리기」, 다른 프로젝트면 「「겨울 우편국」으로 보냄 · 열기」. */
    fun tell(sent: SentNote, onUndo: () -> Unit = {}) {
        if (sent.projectId == here()) notice.show("${(if (sent.chapter) copy().manuscript else copy().wiki).ro()} 보냄", "되돌리기") { app.scope.launch { if (undo(sent)) onUndo() } }
        else {
            val name = app.projects.projects.value.firstOrNull { it.id == sent.projectId }?.title.orEmpty()
            notice.show("${"「$name」".ro()} 보냄", "열기") { open(if (sent.chapter) RestoreTarget(sent.projectId, chapterId = sent.id) else RestoreTarget(sent.projectId, pageId = sent.id)) }
        }
    }

    fun failed(projectId: String) = notice.show(refusal(projectId) ?: "보내지 못함 · 저장할 수 없거나 빈 ${copy().memo}")

    private suspend fun undo(sent: SentNote): Boolean {
        val gone = quietly { ready(sent.projectId).let { if (sent.chapter) it.deleteChapter(sent.id) else it.deletePage(sent.id) } }
        if (gone == null) { notice.show("되돌리지 못함 · 읽기 전용이거나 저장할 수 없음"); return false }
        // 메모에 적힌 「보낸 곳」도 보내기 전의 것으로. 그 사이 다른 곳으로 또 보냈으면 그것은 남긴다.
        val notes = ready(ProjectRepository.NOTES_ID)
        notes.page(sent.noteId)?.takeIf { it.sentTo?.pageId == sent.id }?.let { notes.updatePage(it.copy(sentTo = sent.was)) }
        return true
    }

    private suspend fun ready(id: String): ProjectStore = app.projects.open(id).also { it.awaitLoaded() }
    private suspend fun <T> quietly(work: suspend () -> T?): T? = try { work() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}

@Composable
fun rememberNoteSender(): NoteSender {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val copy = rememberUpdatedState(LocalAppCopy.current)
    val shell = rememberUpdatedState(LocalShell.current)
    return remember(app, notice) { NoteSender(app, notice, { copy.value }, { shell.value.project }, { shell.value.openTarget(it) }) }
}
