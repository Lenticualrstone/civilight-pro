package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CvConfirm
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.Exporter
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.Shell
import app.civilight.pro.core.ui.Trasher
import app.civilight.pro.core.ui.rememberExporter
import app.civilight.pro.core.ui.rememberTrasher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 프로젝트 하나에 하는 일. 최근 · 모든 프로젝트 · 프로젝트 홈 · 프로젝트 설정이 같은 메뉴와 같은 알림을 쓴다.
 * 바꾸지 못했으면(새 버전 파일 · 웹에서 편집 중) 바꿨다고 말하지 않는다.
 */
@Stable
internal class ProjectDoor(private val app: AppContainer, private val notice: CvNotice, private val confirm: CvConfirm, val trasher: Trasher, private val copy: () -> AppCopy, private val shell: () -> Shell) {
    lateinit var exporter: Exporter
    /** 이름을 바꾸는 중인 프로젝트. */
    var renaming by mutableStateOf<ProjectMeta?>(null)

    /** 목록에서 쓰는 메뉴. [steps] = 차례를 옮기는 줄(메인 홈의 즐겨찾기). */
    fun menu(m: ProjectMeta, steps: List<MenuItem> = emptyList(), open: () -> Unit = { shell().openProject(m.id) }): List<MenuItem> = buildList {
        add(MenuItem("열기", Ic.Right, onClick = open))
        add(MenuItem("이름 변경", Ic.Text) { renaming = m })
        add(MenuItem(if (m.favorite) copy().favoriteRemove else copy().favoriteAdd, if (m.favorite) Ic.StarOn else Ic.Star) { favorite(m) })
        addAll(steps)
        add(MenuItem("내보내기", Ic.Download, enabled = !exporter.busy) { exporter.project(m) })
        add(if (m.archived) MenuItem(copy().restore, Ic.Undo) { restore(m) } else MenuItem(copy().toArchive, Ic.Book) { archive(m) })
        add(MenuItem("숨기기", Ic.Lock) { trasher.hide(m) })
        add(MenuItem("삭제", Ic.Trash, danger = true) { trasher.project(m) })
    }

    fun favorite(m: ProjectMeta, on: Boolean = !m.favorite) = change { app.projects.setFavorite(m.id, on) }

    fun rename(id: String, title: String, logline: String?) = change { app.projects.rename(id, title, logline) }

    /** 프로젝트 정보의 다른 칸을 고친다. [done]은 바뀐 뒤에만. */
    fun edit(id: String, done: () -> Unit = {}, change: (ProjectMeta) -> ProjectMeta) = change(done) { app.projects.open(id).updateMeta(change) }

    /** 묻지 않고 옮긴다. 되돌리기는 알림에. */
    fun archive(m: ProjectMeta) = change({
        notice.show("「${m.title}」 ${copy().toArchive}됨", "되돌리기") { change { app.projects.setArchived(m.id, false) } }
    }) { app.projects.setArchived(m.id, true) }

    fun restore(m: ProjectMeta) = confirm.ask("「${m.title}」 ${copy().restore}", "${copy().library} 목록으로", copy().restore) {
        change({ notice.show("「${m.title}」 ${copy().restore}됨") }) { app.projects.setArchived(m.id, false) }
    }

    /** 커버를 바꾸고, 바꾼 것이 저장된 뒤에 아무도 쓰지 않는 옛 그림을 치운다. */
    fun cover(id: String, cover: Portrait?) {
        var old: Portrait? = null
        edit(id, { app.projects.open(id).let { store -> listOfNotNull(old?.image, old?.shelf).forEach(store::deleteImageIfUnused) } }) { m -> old = m.cover; m.copy(cover = cover) }
    }

    /** 바꾸지 못했으면 까닭을 알린다. */
    private fun change(done: () -> Unit = {}, work: suspend () -> Boolean) {
        app.scope.launch {
            val ok = try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) { notice.show("바꾸지 못함 · 저장 공간 확인"); return@launch }
            if (ok) done() else notice.show(if (app.webEdit.active.value != null) WEB_LOCKED else READ_ONLY)
        }
    }
}

@Composable
internal fun rememberProjectDoor(): ProjectDoor {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val trasher = rememberTrasher(app)
    val confirm = LocalConfirm.current
    val copy = rememberUpdatedState(LocalAppCopy.current)
    val shell = rememberUpdatedState(LocalShell.current)
    val door = remember(app, notice, confirm, trasher) { ProjectDoor(app, notice, confirm, trasher, { copy.value }) { shell.value } }
    door.exporter = rememberExporter(app)
    // 닫히는 동안에도 속이 남아 있게.
    var last by remember { mutableStateOf<ProjectMeta?>(null) }
    val now = door.renaming
    if (now != null) last = now
    RenameSheet(now != null, last?.title.orEmpty(), null, { door.renaming = null }) { t, _ -> last?.let { door.rename(it.id, t, null) } }
    return door
}
