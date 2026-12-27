package app.civilight.pro.core.model

import kotlinx.serialization.Serializable

/** 휴지통에 두는 날수. 지나면 앱을 켤 때 영구 삭제. */
const val TRASH_DAYS = 30

/** 휴지통 항목의 종류([TrashItem.kind]). [Project]는 파일이 아니라 프로젝트 폴더의 표시로만 있다. */
object TrashKind {
    const val Block = "block"
    const val Chapter = "chapter"
    const val Page = "page"
    /** 조사 노트의 메모. */
    const val Note = "note"
    /** 조사 노트의 노드 노트. */
    const val Map = "map"
    const val Project = "project"
}

/**
 * 휴지통 항목 하나(`trash/<id>.json`) = 목록에 보일 것 + 되살릴 내용.
 * 종류마다 쓰는 칸이 다르고 나머지는 비어 있다: 블록 = [blocks] 하나 · [spot], 장 = [chapter] · [blocks] · [lost] · [last],
 * 문서 · 메모 = [page] · [category] · [links], 노드 노트 = [map].
 */
@Serializable
data class TrashItem(
    val id: String,
    /** [TrashKind] */
    val kind: String,
    /** 문서 · 장 제목. 블록은 글의 앞부분. */
    val title: String,
    /** 어디에 있었는지(보여 줄 글): 장 제목이나 문서 종류 이름. */
    val place: String = "",
    val deletedAt: Long,
    val blocks: List<Block> = emptyList(),
    val spot: BlockSpot? = null,
    val chapter: Chapter? = null,
    /** 장의 원고에서 읽지 못한 줄(원문 그대로). */
    val lost: List<LostLine> = emptyList(),
    /** 「이어 쓰기」가 여는 장이었는지([ProjectMeta.lastChapterId]). */
    val last: Boolean = false,
    val page: WikiPage? = null,
    /** 문서의 분류. 되살릴 때 그 분류가 없어졌으면 함께 되살린다. */
    val category: Category? = null,
    /** 문서를 지우며 다른 곳에서 뗀 것. */
    val links: TrashLinks? = null,
    val map: NodeMap? = null,
) {
    /** 되살릴 내용이 다 있는지. 모르는 종류(더 새로운 앱이 만든 것)나 빠진 것이 있으면 false. */
    val restorable: Boolean
        get() = when (kind) {
            TrashKind.Block -> blocks.size == 1 && spot != null
            TrashKind.Chapter -> chapter != null
            TrashKind.Page, TrashKind.Note -> page != null
            TrashKind.Map -> map != null
            else -> false
        }

    /** 되살리면 쓰일 그림 경로. 휴지통에 있는 동안 지우지 않는다. */
    val images: Set<String>
        get() = page?.let { p -> (listOf(p.portrait?.image, p.portrait?.shelf) + p.blocks.map { it.image }).filterNotNull().toSet() }.orEmpty()

    companion object {
        /** 지웠지만 남길 글이 없어 휴지통에 넣지 않았다는 답(지우기 함수가 돌려준다). */
        const val NOTHING = ""
    }
}

/** 지운 블록이 있던 자리. [before] · [after] = 가까운 것부터 앞 · 뒤 블록 id(그때 휴지통에 있던 것도 제자리에 넣어서). */
@Serializable
data class BlockSpot(
    val chapterId: String,
    /** 장도 없어졌을 때 새로 만들 장의 이름. */
    val chapterTitle: String,
    val before: List<String> = emptyList(),
    val after: List<String> = emptyList(),
    /** 장에서 몇 번째였는지(0부터). */
    val index: Int = 0,
)

/** 읽지 못한 원고 줄 하나. [after] = 바로 앞 블록 id, [at] = 몇 번째 줄이었는지(0부터). */
@Serializable
data class LostLine(val text: String, val after: String? = null, val at: Int = 0)

/** 문서를 지울 때 그 문서를 가리키던 것. 되살릴 때 제자리에 다시 잇는다. */
@Serializable
data class TrashLinks(
    /** 이 문서를 소속으로 둔 문서 id. */
    val members: List<String> = emptyList(),
    val relations: List<CutRelation> = emptyList(),
    val speakers: List<CutSpeaker> = emptyList(),
    val cards: List<CutCards> = emptyList(),
) {
    operator fun plus(o: TrashLinks) = TrashLinks(members + o.members, relations + o.relations, speakers + o.speakers, cards + o.cards)
}

/** 문서 [from]의 [at]번째 관계였다. */
@Serializable
data class CutRelation(val from: String, val at: Int, val label: String)

/** 장 [chapterId]의 [at]번째 화자였다. */
@Serializable
data class CutSpeaker(val chapterId: String, val at: Int)

/** 맵 하나에서 뗀 카드와 그 카드에 이어진 선. */
@Serializable
data class CutCards(val mapId: String, val nodes: List<CutNode> = emptyList(), val edges: List<CutEdge> = emptyList())

@Serializable
data class CutNode(val at: Int, val node: CanvasNode, val info: NodeInfo)

@Serializable
data class CutEdge(val at: Int, val edge: CanvasEdge)
