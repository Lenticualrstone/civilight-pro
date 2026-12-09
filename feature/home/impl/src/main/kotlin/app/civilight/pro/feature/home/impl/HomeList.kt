package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.HomeOrder
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.LocalAppContainer

/*
 * 홈에 뜨는 프로젝트 = 서재의 즐겨찾기(보관 · 가린 프로젝트 빼고), 차례 = 이 기기 설정 `homeOrder`(홈 정리에서 사용자가 정함).
 * 서재 책장의 「즐겨찾기 맨 앞」 · 서재 패널 › 즐겨찾기도 같은 차례를 쓴다.
 */

private fun recentOf(m: ProjectMeta): Long = maxOf(m.openedAt, m.updatedAt)

/** 홈에 뜨는 프로젝트(차례대로). */
internal fun homeProjects(projects: List<ProjectMeta>, settings: AppSettings): List<ProjectMeta> {
    val hidden = settings.hiddenProjects.toSet()
    val shown = projects.filter { it.favorite && !it.archived && it.id !in hidden }
    val byId = shown.associateBy { it.id }
    return HomeOrder.arrange(shown.map { it.id }, settings.homeOrder) { byId[it]?.let(::recentOf) ?: 0L }.mapNotNull(byId::get)
}

/** 저장할 차례(가린 · 보관한 즐겨찾기 자리는 지키고, 해제한 것은 버리고, 새 즐겨찾기는 맨 뒤). */
internal fun normalizedHomeOrder(projects: List<ProjectMeta>, settings: AppSettings): List<String> {
    val shown = homeProjects(projects, settings)
    val favorites = projects.filter { it.favorite }.map { it.id }
    val byId = projects.associateBy { it.id }
    return HomeOrder.normalize(settings.homeOrder, favorites, shown.map { it.id }) { byId[it]?.let(::recentOf) ?: 0L }
}

/** 서재 책장 차례: 즐겨찾기를 홈 차례로 맨 앞에, 나머지는 받은 차례 그대로. */
internal fun favoritesFirst(list: List<ProjectMeta>, settings: AppSettings): List<ProjectMeta> {
    val favs = list.filter { it.favorite }
    if (favs.isEmpty()) return list
    val byId = favs.associateBy { it.id }
    val ordered = HomeOrder.arrange(favs.map { it.id }, settings.homeOrder) { byId[it]?.let(::recentOf) ?: 0L }.mapNotNull(byId::get)
    return ordered + list.filter { !it.favorite }
}

/**
 * 홈 목록 + 차례 저장. 목록을 다 읽기 전(`loaded` 거짓)에는 저장하지 않는다 — 빈 목록으로 정리하면 저장된 차례가 날아간다.
 * 0.3에서 온 사용자는 `homeOrder`가 비어 있어 처음 한 번 최근 순으로 적어 두고, 그 뒤로는 그 차례에 머문다.
 */
@Composable
internal fun rememberHomeProjects(): List<ProjectMeta> {
    val app = LocalAppContainer.current
    val projects by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val loaded by app.projects.loaded.collectAsState()
    val items = remember(projects, settings.homeOrder, settings.hiddenProjects) { homeProjects(projects, settings) }
    LaunchedEffect(loaded, projects, settings.homeOrder, settings.hiddenProjects) {
        if (!loaded) return@LaunchedEffect
        saveHomeOrder(app)
    }
    return items
}

/** 지금 목록으로 차례를 맞춰 저장한다(달라졌을 때만). */
internal fun saveHomeOrder(app: AppContainer) {
    val s = app.settings.settings.value
    val next = normalizedHomeOrder(app.projects.projects.value, s)
    if (next != s.homeOrder) app.settings.setHomeOrder(next)
}

/** 홈 끝 칸에서 막 만든 프로젝트 — 개요가 한 번만 「서재에 넣었어요 · 즐겨찾기하면 홈에 떠요」를 띄우고 비운다. */
internal object NewProjectNotice {
    private val pending = mutableSetOf<String>()
    fun mark(projectId: String) = synchronized(pending) { pending += projectId }
    /** 있으면 꺼내고 참. 두 번째부터는 거짓(개요 → 장 → 뒤로에서 다시 뜨지 않게). */
    fun take(projectId: String): Boolean = synchronized(pending) { pending.remove(projectId) }
}
