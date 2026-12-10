package app.civilight.pro.feature.mindmap.api

import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.ProjectKey
import kotlinx.serialization.Serializable

/** 노드: 화면보다 큰 캔버스, 문서 노드 · 메모 · 각주 · 분기, 관계 이름. */
@Serializable
data class NodesKey(override val projectId: String, val focusPageId: String? = null) : ProjectKey {
    override val destination get() = Destination.Nodes
}

/** 조사 노트의 노드 노트 하나(시안 17 3부): 노드 화면과 같은 캔버스 + 메모 카드. */
@Serializable
data class NoteMapKey(val mapId: String) : NavKey
