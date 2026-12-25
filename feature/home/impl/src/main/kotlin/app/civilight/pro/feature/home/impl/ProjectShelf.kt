package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.civilight.pro.core.data.DamagedProject
import app.civilight.pro.core.data.ProjectSummary
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer

/**
 * 메인 홈과 모든 프로젝트에 보일 것. 홈 · 최근 · 이어 쓰기 · 목록 · 보관함 묶음 · 열 수 없는 줄이 모두 이것만 본다 —
 * 숨긴 프로젝트를 거르는 곳이 여기 하나라 어느 한 곳에서 새지 않는다.
 */
internal class Shelf(val live: List<ProjectMeta>, val archived: List<ProjectMeta>, val damaged: List<DamagedProject>) {
    /** 보일 것이 하나도 없는가. 숨긴 것만 있을 때도 처음 화면과 같다(숨긴 것이 있다고 말하지 않는다). */
    val empty: Boolean get() = live.isEmpty() && archived.isEmpty() && damaged.isEmpty()
}

/** 마지막으로 열거나 고친 때. */
internal fun lastUsed(m: ProjectMeta): Long = maxOf(m.openedAt, m.updatedAt)

internal fun shelfOf(all: List<ProjectMeta>, damaged: List<DamagedProject>, hidden: Collection<String>): Shelf {
    val shown = all.filter { it.id !in hidden }.sortedWith(compareByDescending<ProjectMeta> { lastUsed(it) }.thenBy { it.id })
    return Shelf(shown.filter { !it.archived }, shown.filter { it.archived }, damaged.filter { it.id !in hidden }.sortedByDescending { it.at })
}

/** 최근 프로젝트의 차례: 즐겨찾기 먼저([order]에 정해 둔 차례대로, 없는 것은 그 뒤에 최근 순), 나머지는 최근 순. */
internal fun homeOrder(live: List<ProjectMeta>, order: List<String>): List<ProjectMeta> {
    val (stars, rest) = live.partition { it.favorite }
    val at = order.withIndex().associate { (i, id) -> id to i }
    return stars.sortedBy { at[it.id] ?: Int.MAX_VALUE } + rest
}

/** 이어 쓰기 카드. */
internal sealed interface Resume {
    /** 아직 세는 중: 카드 자리만 비워 둔다. */
    data object Counting : Resume
    /** 이어 쓸 장이 없음: 자리도 두지 않는다. */
    data object None : Resume
    data class Here(val project: ProjectMeta, val chapterId: String, val title: String, val line: String) : Resume
}

/** 최근에 쓴 프로젝트부터 보아 마지막으로 쓴 장이 있는 첫 프로젝트. */
internal fun resumeOf(live: List<ProjectMeta>, summaries: Map<String, ProjectSummary>): Resume {
    for (m in live) {
        val s = summaries[m.id] ?: return Resume.Counting
        val chapter = s.lastChapterId ?: continue
        return Resume.Here(m, chapter, s.lastChapterTitle?.trim().orEmpty().ifEmpty { "이어 쓰기" }, resumeLine(m.title, s))
    }
    return Resume.None
}

private fun resumeLine(title: String, s: ProjectSummary): String = when {
    !s.lastSpeaker.isNullOrBlank() -> "$title · ${s.lastSpeaker}의 대사까지"
    !s.lastLine.isNullOrBlank() -> "$title · 「${s.lastLine!!.replace('\n', ' ').trim()}」"
    else -> title
}

/** 목록 줄의 둘째 줄: 「원고 3장 · 페이지 14」. 0인 것은 적지 않고, 아직 세지 않았으면 빈 글(줄 높이는 그대로). */
internal fun countsLine(s: ProjectSummary?, copy: AppCopy): String = when {
    s == null -> ""
    s.chapters == 0 && s.pages == 0 -> "비어 있음"
    else -> countsOf(copy.manuscript, s.chapters, s.pages)
}

internal fun countsOf(manuscript: String, chapters: Int, pages: Int, images: Int = 0): String = listOfNotNull(
    "$manuscript ${chapters}장".takeIf { chapters > 0 }, "페이지 $pages".takeIf { pages > 0 }, "이미지 $images".takeIf { images > 0 },
).joinToString(" · ")

/** 보고 있는 동안에는 차례를 바꾸지 않는다: 별을 켜거나 하나를 지워도 남은 것은 앞뒤 그대로. 새것이 들어오면 새 차례로. */
internal fun <T> keepOrder(shown: List<String>, next: List<T>, id: (T) -> String): List<T> {
    val at = shown.withIndex().associate { (i, x) -> x to i }
    return if (next.all { id(it) in at }) next.sortedBy { at.getValue(id(it)) } else next
}

/** [keepOrder]를 화면에 다는 것. 화면을 떠났다 돌아오면 새 차례가 된다. */
@Composable
internal fun <T> rememberStill(next: List<T>, id: (T) -> String): List<T> {
    val shown = remember { arrayOf(emptyList<String>()) }
    return remember(next) { keepOrder(shown[0], next, id).also { shown[0] = it.map(id) } }
}

@Composable
internal fun rememberShelf(): Shelf {
    val app = LocalAppContainer.current
    val all by app.projects.projects.collectAsState()
    val damaged by app.projects.damaged.collectAsState()
    val settings by app.settings.settings.collectAsState()
    return remember(all, damaged, settings.hiddenProjects) { shelfOf(all, damaged, settings.hiddenProjects) }
}

@Composable
internal fun rememberSummaries(): Map<String, ProjectSummary> = LocalAppContainer.current.projects.summaries.collectAsState().value
