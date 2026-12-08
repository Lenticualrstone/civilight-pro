package app.civilight.pro.feature.mindmap.api

import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 노드: 화면보다 큰 캔버스, 문서 노드 · 메모 · 각주 · 분기, 관계 이름. */
@Serializable
data class NodesKey(override val projectId: String, val focusPageId: String? = null) : ProjectKey {
    override val destination get() = Destination.Nodes
}
