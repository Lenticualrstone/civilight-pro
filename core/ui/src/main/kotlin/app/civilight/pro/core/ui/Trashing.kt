package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.RestorePlan
import app.civilight.pro.core.data.RestoreTarget
import app.civilight.pro.core.data.TrashEntry
import app.civilight.pro.core.designsystem.CvConfirm
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.TrashItem
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    private val pile = Pile()
    /** 되돌리기를 잇따라 눌러도 누른 차례대로 돌아오게. */
    private val line = Mutex()

    /**
     * 원고 블록. 잇따라 지우면 알림 하나에 모이고, 되돌리기는 마지막 것부터 하나씩.
     * [onGone] = 휴지통에 담긴 뒤. 받은 것을 부르면 알림을 거치지 않고 되돌린다. 돌려준 것은 어느 길로든 되돌리기 시작할 때 true, 끝났을 때(못 했어도) false로 불린다.
     */
    fun block(store: ProjectStore, chapterId: String, b: Block, onGone: (restore: () -> Unit) -> ((Boolean) -> Unit) = { {} }) =
        ask("${b.type.word} ${store.quoted(b.text)}", done = { id ->
            var back: (Boolean) -> Unit = {}
            back = onGone { takeOut(id) { back(it) } }
            pile.add(id, b.type.word, notice.current, back)
            tellPile()
        }) { store.deleteBlock(chapterId, b.id) }

    /** 알림의 것 가운데 하나를 다른 길(위 막대의 되돌리기)로 되돌린다. 남은 것이 있으면 알림의 수만 준다. */
    private fun takeOut(id: String, back: (Boolean) -> Unit) {
        val mine = pile.told != null && notice.current === pile.told
        if (pile.drop(id) && mine) { if (pile.text == null) notice.clear() else tellPile() }
        bring(id, back)
    }

    private fun tellPile() {
        notice.show(pile.text ?: return, "되돌리기") {
            pile.pop()?.let { bring(it.id, it.back) }
            tellPile()
        }
        pile.told = notice.current
    }

    private fun bring(id: String, back: (Boolean) -> Unit) {
        back(true)
        scope.launch { try { line.withLock { putBack(id) } } finally { back(false) } }
    }

    private suspend fun putBack(id: String) { if (runCatching { app.projects.restore(id) }.getOrNull() == null) notice.show("되돌리지 못함 · 휴지통에 그대로 있음") }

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

    /** [done] = 지운 뒤의 알림을 따로 띄울 때(휴지통의 id). */
    private fun ask(name: String, body: String = KEEP, after: () -> Unit = {}, done: ((String) -> Unit)? = null, delete: suspend () -> String?) {
        confirm.ask("$name 삭제", body, "삭제", danger = true) {
            scope.launch {
                val id = runCatching { delete() }.getOrNull()
                if (id == null) { notice.show("삭제하지 못함 · 읽기 전용이거나 저장할 수 없음"); return@launch }
                after()
                // 빈 것은 휴지통에 남기지 않고 바로 지운다 — 되돌릴 것이 없다.
                if (id == TrashItem.NOTHING) { notice.show("삭제됨 · 빈 것이라 휴지통에 남지 않음"); return@launch }
                if (done != null) done(id) else notice.show("$name 삭제됨", "되돌리기") { scope.launch { putBack(id) } }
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
                // 숨긴 채 지운 프로젝트는 숨긴 채 돌아온다.
                is RestorePlan.Original -> (if (e.kind == TrashKind.Project && e.projectId in app.settings.settings.value.hiddenProjects) "${copy().hiddenProject} 목록으로" else home(e.kind, plan.place)) to "복원"
                is RestorePlan.WithParent -> "속한 장 「${trashedChapter(plan.chapterTitle)}」도 휴지통에 있음 · 함께 복원" to "함께 복원"
                is RestorePlan.AppendTo -> "원래 자리 없음 · 「${trashedChapter(plan.chapterTitle)}」의 맨 끝으로" to "복원"
                RestorePlan.NewParent -> "원래 장 없음 · 새 장을 만들어 복원" to "복원"
            }
            confirm.ask("$name 복원", body, action) {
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
    private fun TrashEntry.shownName(): String = listName(24).let { if (kind == TrashKind.Block) it else "「$it」" }

    /** 돌아갈 자리. 메모와 메모 관계도는 있던 종류 이름이 비어 있기도 해서 늘 「메모」로 말한다. */
    private fun home(kind: String, place: String): String = when (kind) {
        TrashKind.Block -> "「${trashedChapter(place)}」의 원래 자리로"
        TrashKind.Page -> "위키 › ${place}의 원래 자리로"
        TrashKind.Chapter -> "${copy().manuscript}의 원래 자리로"
        TrashKind.Project -> "모든 프로젝트 목록으로"
        else -> "메모 목록으로"
    }

    private companion object { const val KEEP = "휴지통에 30일 보관" }
}

/** 잇따라 지운 블록들. 제 알림([told])이 떠 있는 동안에만 모인다 — 사라졌거나 다른 알림이 덮었으면 새로 센다(앞의 것은 휴지통에 남아 있다). */
internal class Pile {
    class One(val id: String, val word: String, val back: (Boolean) -> Unit)
    private val ids = ArrayDeque<One>()
    var told: Any? = null

    /** [now] = 지금 떠 있는 알림. */
    fun add(id: String, word: String, now: Any?, back: (Boolean) -> Unit = {}) {
        if (told == null || now !== told) ids.clear()
        ids.addLast(One(id, word, back))
    }
    fun pop(): One? = ids.removeLastOrNull()
    fun drop(id: String): Boolean = ids.removeAll { it.id == id }
    val text: String? get() = if (ids.size > 1) "블록 ${ids.size}개 삭제됨" else ids.lastOrNull()?.let { "${it.word} 삭제됨" }
}

private val BlockType.word get() = when (this) { BlockType.Dialogue -> "대사"; BlockType.Direction -> "지침"; BlockType.Scene -> "장면" }

/** 휴지통에 보일 것, 새로 지운 것부터. 숨긴 프로젝트의 것은 그 프로젝트의 휴지통([projectId])에서만 보인다. 휴지통 화면의 줄과 설정의 수가 모두 이것을 쓴다. */
fun trashOf(all: List<TrashEntry>, hidden: Collection<String>, projectId: String? = null): List<TrashEntry> = all
    .filter { if (projectId != null) it.projectId == projectId && it.kind != TrashKind.Project else it.projectId !in hidden }
    .sortedByDescending { it.deletedAt }

/** 휴지통에 적힌 장 이름. 지울 때의 번호는 지금 차례와 다를 수 있어 뺀다(이름 없이 번호뿐이면 그대로). */
private fun trashedChapter(title: String): String = chapterName(title).ifEmpty { title.ifBlank { "이름 없는 장" } }

/** 휴지통 목록의 이름: 「겨울섬의 선장」. 블록은 종류와 글의 앞부분: 대사 「거기 누구야」. [max] = 블록 글을 자를 길이. */
fun TrashEntry.listName(max: Int = Int.MAX_VALUE): String = when (kind) {
    TrashKind.Block -> "${(blockType ?: BlockType.Dialogue).word} 「${if (title.length > max) title.take(max).trimEnd() + "…" else title}」"
    TrashKind.Chapter -> trashedChapter(title)
    else -> title.ifBlank { "제목 없음" }
}

/** 휴지통 목록의 있던 자리: 종류 이름 · 장 이름 · 「메모」 「프로젝트」. */
fun TrashEntry.listPlace(manuscript: String): String = when (kind) {
    TrashKind.Block -> trashedChapter(place)
    TrashKind.Chapter -> manuscript
    TrashKind.Note -> "메모"
    TrashKind.Map -> "메모 관계도"
    TrashKind.Project -> "프로젝트"
    else -> place.ifBlank { "페이지" }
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
