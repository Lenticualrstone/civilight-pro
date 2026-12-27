package app.civilight.pro.core.model

import kotlinx.serialization.Serializable

/**
 * 노드 맵. 저장은 JSON Canvas 1.0(`maps/<id>.canvas`) 그대로 + 사이드카(`maps/<id>.cvlt.json`).
 * https://jsoncanvas.org (MIT)
 */
@Serializable
data class CanvasDoc(
    val nodes: List<CanvasNode> = emptyList(),
    val edges: List<CanvasEdge> = emptyList(),
)

@Serializable
data class CanvasNode(
    val id: String,
    /** "text" | "file" (JSON Canvas). */
    val type: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val text: String? = null,
    /** type = file 일 때 프로젝트 안 경로, 예: `pages/character/chr_x.json`. */
    val file: String? = null,
    val color: String? = null,
)

@Serializable
data class CanvasEdge(
    val id: String,
    val fromNode: String,
    val toNode: String,
    val fromSide: String? = null,
    val toSide: String? = null,
    /** 관계 이름. */
    val label: String? = null,
)

/** Civilight 전용 정보. JSON Canvas 파일에는 넣지 않는다. */
@Serializable
data class MapSidecar(
    val nodes: Map<String, NodeInfo> = emptyMap(),
    /** 조사 노트의 노드 노트: 이름 · 맨 위에 고정 · 고친 때. 프로젝트의 노드 맵(main)에서는 null. */
    val title: String? = null,
    val pinned: Boolean? = null,
    val updatedAt: Long? = null,
)

@Serializable
data class NodeInfo(
    /** [NodeRole] */
    val role: String = NodeRole.Note,
    val pageId: String? = null,
    val chapterId: String? = null,
)

object NodeRole {
    /** 위키 문서와 연결된 노드. */
    const val Page = "page"
    /** 원고 장과 연결된 노드. */
    const val Chapter = "chapter"
    /** 각주(짧은 메모를 다른 노드에 붙임). */
    const val Footnote = "footnote"
    /** 분기점. */
    const val Branch = "branch"
    /** 자유 메모. */
    const val Note = "note"
}

/** 노드 맵 한 개 = 캔버스 + 사이드카. 프로젝트는 맵 하나(`main`), 조사 노트는 노드 노트마다 하나. 한 덩어리로 적는 곳은 휴지통뿐이다. */
@Serializable
data class NodeMap(
    val id: String,
    val canvas: CanvasDoc,
    val sidecar: MapSidecar,
)
