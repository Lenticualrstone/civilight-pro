package app.civilight.pro.feature.scenario.api

import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 원고: 장 목록. */
@Serializable
data class ManuscriptKey(override val projectId: String) : ProjectKey {
    override val destination get() = Destination.Manuscript
}

/** 채팅형 에디터(장 하나). [focusBlockId]가 있으면 그 블록으로 스크롤. */
@Serializable
data class ChapterKey(override val projectId: String, val chapterId: String, val focusBlockId: String? = null) : ProjectKey {
    override val destination get() = Destination.Manuscript
}
