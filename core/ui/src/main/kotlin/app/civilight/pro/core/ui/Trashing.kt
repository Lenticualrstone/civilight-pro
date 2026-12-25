package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.TrashEntry
import app.civilight.pro.core.data.RestorePlan
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.designsystem.CvConfirm
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.launch

/**
 * 삭제 · 복원 · 숨기기의 한 길. 어느 화면에서 하든 같은 글로 묻고, 같은 알림에 「되돌리기」를 둔다.
 * 기능 화면은 `store.deletePage`나 `projects.delete`, `settings.setHidden`을 직접 부르지 않는다.
 * (묻지 않는 것 둘: 입력란의 글자 지우기, 알림의 되돌리기)
 */
@Stable
class Trasher internal constructor(
    private val app: AppContainer,
    private val confirm: CvConfirm,
    private val notice: CvNotice,
    private val copy: () -> AppCopy,
    private val openTarget: (RestoreTarget) -> Unit,
    private val askSecure: () -> Boolean,
) {
    private val scope get() = app.scope

    /** 원고 블록. */
    fun block(store: ProjectStore, chapterId: String, b: Block) {
        val kind = when (b.type) { BlockType.Dialogue -> "대사"; BlockType.Direction -> "지침"; BlockType.Scene -> "장면" }
        ask("$kind ${store.quoted(b.text)}") { store.deleteBlock(chapterId, b.id) }
    }

    /** 장. [after] = 지운 뒤(다음 장으로 가기 등). */
    fun chapter(store: ProjectStore, c: Chapter, blocks: Int, after: () -> Unit = {}) =
        ask("「${chapterLabel(c.index, c.title)}」", if (blocks > 0) "블록 ${blocks.comma()}개 함께 · $KEEP" else KEEP, after) { store.deleteChapter(c.id) }

    /** 페이지 · 사건 · 메모. */
    fun page(store: ProjectStore, p: WikiPage, after: () -> Unit = {}) = ask("「${p.title.ifBlank { "제목 없음" }}」", KEEP, after) { store.deletePage(p.id) }

    /** 메모 관계도. */
    fun map(store: ProjectStore, id: String, title: String, after: () -> Unit = {}) = ask("「${title.ifBlank { "제목 없음" }}」", KEEP, after) { store.deleteMap(id) }

    fun project(meta: ProjectMeta, after: () -> Unit = {}) {
        val s = app.projects.summaries.value[meta.id]
        val c = copy()
        val holds = s?.let {
            listOfNotNull(
                "${c.manuscript} ${it.chapters}장".takeIf { _ -> it.chapters > 0 }, "페이지 ${it.pages}".takeIf { _ -> it.pages > 0 }, "이미지 ${it.images}".takeIf { _ -> it.images > 0 },
            ).joinToString(" · ")
        }.orEmpty()
        ask("「${meta.title}」", if (holds.isEmpty()) KEEP else "$holds · $KEEP", after) { app.projects.delete(meta.id) }
    }

    private fun ask(name: String, body: String = KEEP, after: () -> Unit = {}, delete: suspend () -> String?) {
        confirm.ask("$name 삭제", body, "삭제", danger = true) {
            scope.launch {
                val id = runCatching { delete() }.getOrNull()
                if (id == null) { notice.show("삭제하지 못함 · 읽기 전용이거나 저장할 수 없음"); return@launch }
                after()
                // 빈 것은 휴지통에 남기지 않고 바로 지운다 — 되돌릴 것이 없다.
                if (id == TrashItem.NOTHING) { notice.show("삭제됨 · 빈 것이라 휴지통에 남지 않음"); return@launch }
                notice.show("$name 삭제됨", "되돌리기") {
                    scope.launch { if (runCatching { app.projects.restore(id) }.getOrNull() == null) notice.show("되돌리지 못함 · 휴지통에 그대로 있음") }
                }
            }
        }
    }

    /** 휴지통에서 복원. 돌아갈 자리를 먼저 알린다. */
    fun restore(e: TrashEntry) {
        scope.launch {
            val name = e.shownName()
            val plan = runCatching { app.projects.restorePlan(e.id) }.getOrNull()
            if (plan == null) { notice.show("복원하지 못함 · 읽기 전용이거나 웹에서 편집 중"); return@launch }
            val (body, action) = when (plan) {
                is RestorePlan.Original -> "${plan.place}의 원래 자리로" to "복원"
                is RestorePlan.WithParent -> "속한 장 「${plan.chapterTitle}」도 휴지통에 있음 · 함께 복원" to "함께 복원"
                is RestorePlan.AppendTo -> "원래 자리 없음 · 「${plan.chapterTitle}」의 맨 끝으로" to "복원"
                RestorePlan.NewParent -> "원래 장 없음 · 새 장을 만들어 복원" to "복원"
            }
            confirm.ask("$name 복원", if (e.kind == "project") "모든 프로젝트 목록으로" else body, action) {
                scope.launch {
                    val t = runCatching { app.projects.restore(e.id) }.getOrNull()
                    if (t == null) notice.show("복원하지 못함 · 휴지통에 그대로 있음") else notice.show("$name 복원됨", "열기") { openTarget(t) }
                }
            }
        }
    }

    fun purge(e: TrashEntry) = confirm.ask("${e.shownName()} 영구 삭제", "복원 불가", "영구 삭제", danger = true) {
        scope.launch { if (!app.projects.purge(e.id)) notice.show("영구 삭제하지 못함 · 읽기 전용이거나 웹에서 편집 중") }
    }

    fun empty(list: List<TrashEntry>) {
        if (list.isEmpty()) return
        confirm.ask("휴지통 비우기", "${list.size}개 영구 삭제 · 복원 불가", "비우기", danger = true) {
            scope.launch {
                val left = list.size - app.projects.emptyTrash(list.map { it.id })
                if (left > 0) notice.show("${left}개는 지우지 못함 · 읽기 전용이거나 웹에서 편집 중")
            }
        }
    }

    /** 숨기기. 기기 잠금이 없으면 먼저 그 안내. */
    fun hide(meta: ProjectMeta, after: () -> Unit = {}) {
        if (!askSecure()) return
        confirm.ask("「${meta.title}」 숨기기", "홈 · 목록 · 검색에서 사라짐 · 지문이나 기기 잠금으로 열기", "숨기기") {
            app.settings.setHidden(meta.id, true); after()
            notice.show("「${meta.title}」 숨김", "되돌리기") { app.settings.setHidden(meta.id, false) }
        }
    }

    fun unhide(meta: ProjectMeta, after: () -> Unit = {}) = confirm.ask("「${meta.title}」 숨김 해제", "홈 · 목록 · 검색에 다시 보임 · 잠금 없이 열림", "숨김 해제") {
        app.settings.setHidden(meta.id, false); after()
        notice.show("「${meta.title}」 숨김 해제됨", "되돌리기") { app.settings.setHidden(meta.id, true) }
    }

    private fun ProjectStore.quoted(text: String): String = "「${plainText(text).replace('\n', ' ').trim().ifEmpty { "빈 글" }.let { if (it.length > 24) it.take(24).trimEnd() + "…" else it }}」"
    private fun TrashEntry.shownName(): String = when (kind) { "block" -> "대사"; else -> "" }.let { k -> if (k.isEmpty()) "「$title」" else title.takeIf { it.startsWith("대사") || it.startsWith("지침") || it.startsWith("장면") } ?: "「$title」" }

    private companion object { const val KEEP = "휴지통에 30일 보관" }
}

@Composable
fun rememberTrasher(app: AppContainer): Trasher {
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    val copy = rememberUpdatedState(LocalAppCopy.current)
    val shell = rememberUpdatedState(LocalShell.current)
    val secure = rememberSecureAsk()
    return remember(app, confirm, notice) { Trasher(app, confirm, notice, { copy.value }, { shell.value.openTarget(it) }, secure) }
}
