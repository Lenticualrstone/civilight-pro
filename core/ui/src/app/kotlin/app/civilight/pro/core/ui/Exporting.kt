package app.civilight.pro.core.ui; import java.lang.*; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.data.UnsavedException
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.model.ProjectMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 지금 쓰고 있는 내보내기는 앱에 하나. 화면을 옮겨도 이어지므로 화면이 아니라 여기에 둔다. */
private object Running { var job by mutableStateOf<String?>(null) }

/**
 * 내보내기의 한 길: 자리 고르기 → 쓰기 → 알림 「내보냄」. 실패하면 까닭과 「다른 위치」.
 * 화면을 떠나도 끝까지 쓴다. 쓰는 동안에는 다시 눌러도 새로 시작하지 않는다.
 */
@Stable
class Exporter internal constructor(private val app: AppContainer, private val notice: CvNotice) {
    internal lateinit var picker: DocPicker
    private var askedAt = 0L

    /** 무엇이든 내보내는 중인지(버튼의 도는 표시). */
    val busy: Boolean get() = Running.job != null
    /** 이 프로젝트의 파일을 쓰는 중인지. */
    fun busy(projectId: String): Boolean = Running.job?.substringAfter(SEP, "")?.substringBefore(SEP) == projectId

    /** 프로젝트 하나를 `.cvlt` 파일로. */
    fun project(meta: ProjectMeta) = ask(CVLT, meta.id, fileName(meta.title))
    /** 모든 프로젝트와 메모를 zip 하나로. 숨긴 프로젝트는 빠지고, 빠졌다는 것은 알림에 적는다. */
    fun all() = ask(ALL, "", localParts(System.currentTimeMillis()).let { "Civilight ${it.year}-${two(it.month)}-${two(it.day)}" })
    /** 열 수 없는 프로젝트의 폴더 그대로. */
    fun raw(projectId: String, title: String) = ask(RAW, projectId, "${fileName(title)} 원본")
    /** 읽지 못한 부분의 원본만. */
    fun unread(projectId: String, title: String) = ask(UNREAD, projectId, "${fileName(title)} 읽지 못한 부분")

    private fun ask(kind: String, id: String, name: String) {
        val now = System.currentTimeMillis()
        // 파일 창이 뜨기 전에 두 번 누르면 창이 둘 뜬다.
        if (busy || now - askedAt in 0..800) return
        askedAt = now
        val ok = if (kind == CVLT) picker.create(DocPicker.CVLT, "$name.${ProjectRepository.FILE_EXTENSION}", "$kind$SEP$id$SEP$name")
        else picker.create(DocPicker.ZIP, "$name.zip", "$kind$SEP$id$SEP$name")
        if (!ok) notice.show("파일 앱을 열 수 없음")
    }

    internal fun write(doc: DocRef, extra: String?) {
        val (kind, id, name) = extra?.split(SEP, limit = 3)?.takeIf { it.size == 3 } ?: return
        if (busy) { notice.show("다른 파일을 내보내는 중 · 끝난 뒤 다시"); return }
        Running.job = extra
        app.scope.launch {
            val slow = launch { delay(500); notice.show("내보내는 중") }
            val hidden = app.settings.settings.value.hiddenProjects.toSet()
            val done = try {
                when (kind) {
                    CVLT -> app.projects.exportCvlt(id, doc.uri)
                    RAW -> app.projects.exportRaw(id, doc.uri)
                    UNREAD -> app.projects.exportUnread(id, doc.uri)
                    else -> app.projects.exportAll(doc.uri, hidden)
                }
                null
            } catch (e: CancellationException) { throw e } catch (e: Exception) { e } finally { slow.cancel(); Running.job = null }
            when {
                // 파일은 끝까지 쓰였지만 화면의 글이 빠졌다. 다시 내보내면 저장부터 다시 한다.
                done is UnsavedException -> notice.show("내보냄 · 저장 안 된 글은 빠짐", "다시 내보내기") { ask(kind, id, name) }
                done != null -> notice.show("내보내기 실패 · 저장 위치에 쓸 수 없음", "다른 위치") { ask(kind, id, name) }
                kind == ALL && hidden.any { h -> app.projects.projects.value.any { it.id == h } } -> notice.show("내보냄 · 숨긴 프로젝트는 빠짐")
                else -> notice.show("내보냄")
            }
        }
    }

    private companion object {
        const val SEP = "\n"
        const val CVLT = "cvlt"
        const val ALL = "all"
        const val RAW = "raw"
        const val UNREAD = "unread"
        fun two(n: Int) = n.toString().padStart(2, '0')
    }
}

@Composable
fun rememberExporter(app: AppContainer): Exporter {
    val notice = LocalNotice.current
    val exporter = remember(app, notice) { Exporter(app, notice) }
    val now by rememberUpdatedState(exporter)
    exporter.picker = rememberDocPicker { doc, extra -> now.write(doc, extra) }
    return exporter
}

/** 제목에서 파일 이름으로 못 쓰는 글자를 빼고 길이를 줄인다. 남는 것이 없으면 「프로젝트」. */
fun fileName(title: String): String {
    val clean = title.map { if (it in "\\/:*?\"<>|" || it.isWhitespace() || it.isISOControl()) ' ' else it }.joinToString("")
    return clean.split(' ').filter { it.isNotEmpty() }.joinToString(" ").trim('.', ' ').take(60).trim().ifEmpty { "프로젝트" }
}
