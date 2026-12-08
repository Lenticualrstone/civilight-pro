package app.civilight.pro.feature.wiki.api

import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 위키: 찾기 · 분류 칩 · 카드 목록. [categoryId]가 있으면 그 칩을 고른 채로. */
@Serializable
data class WikiKey(override val projectId: String, val categoryId: String? = null) : ProjectKey {
    override val destination get() = Destination.Wiki
}

/** 위키 문서 세부(인포박스 · 섹션 · 각주 · 관계). */
@Serializable
data class PageKey(override val projectId: String, val pageId: String) : ProjectKey {
    override val destination get() = Destination.Wiki
}
