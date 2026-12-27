package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockSpot
import app.civilight.pro.core.model.Chapter
import app.civilight.pro.core.model.Ids

/** 블록을 다른 장으로 옮긴 답([ProjectStore.moveBlockTo] · [ProjectStore.moveBack]). [Moved]가 아니면 아무것도 바뀌지 않았다. */
sealed interface BlockMove {
    /**
     * 옮김. 화면에서는 이미 옮겨졌고 저장은 뒤따른다 — 저장하지 못했으면 [ProjectStore.saveState]가 `Failed`가 되고, 글은 두 장 가운데 한 곳에는 늘 있다.
     * 되돌리려면 이것을 그대로 [ProjectStore.moveBack]에 넘긴다.
     */
    data class Moved(
        /** 옮긴 뒤의 블록 id. 거의 늘 그대로이고, 받는 장에 같은 id의 다른 글이 있었을 때만 새것이다. */
        val blockId: String,
        /** 받은 장의 id. */
        val to: String,
        /** 있던 장과 앞뒤 블록. */
        val spot: BlockSpot,
        /** 이 블록 때문에 받는 장의 화자 목록에 들어간 인물. 되돌리면 함께 뺀다. */
        val voice: String? = null,
    ) : BlockMove {
        /** 있던 장의 id. */
        val from: String get() = spot.chapterId
    }

    /** 읽기 전용이거나 웹에서 고치는 중. */
    data object Locked : BlockMove

    /** 장이나 블록이 없음(그 사이 지웠음). */
    data object Missing : BlockMove

    /** 이미 그 장에 있음. */
    data object SameChapter : BlockMove
}

/**
 * 화면에서는 옮겼지만 받는 장의 파일에는 아직 적히지 않은 블록. 적힐 때까지 [home]의 파일에 그대로 둔다.
 * 다시 다른 장으로 옮기면 [to]만 바뀐다.
 */
internal class Moving(
    val id: String,
    /** [home]의 파일에 있는 그대로. */
    val block: Block,
    /** [home]에서의 자리. */
    val spot: BlockSpot,
    val to: String,
    /** 받는 장에서 바란 자리(null = 맨 끝). 아직 읽지 않은 장이면 읽은 뒤에 이 자리로 간다. */
    val at: Int?,
) {
    /** 파일에 이 블록이 있는 장. */
    val home: String get() = spot.chapterId

    /** [home]의 파일을 이 블록을 남긴 채 다시 썼거나 지우지 못했다. 받는 장에 적히면 그때 뺀다. */
    @Volatile var held = false
}

/**
 * 두 장에 똑같이 있는 블록의 셈. 옮기는 도중에 앱이 꺼지거나 웹과 끊기면 받는 장에는 적혔는데 앞 장에서는 아직 빠지지 않아 이렇게 남는다.
 * 앱이 지은 id([Ids.isMade])만 본다 — 손으로 만든 파일은 장마다 `b1`부터 다시 셀 수 있어, 같은 id라도 다른 블록일 수 있다.
 */
internal object Twins {
    /**
     * 두 장에 다 있는 [id]가 남을 장. 블록이 장의 차례보다 먼저 적히므로 차례에 아직 없는 쪽이 받은 장이다.
     * 양쪽 차례에 다 있으면 나중에 고친 장.
     */
    fun stays(a: Chapter, b: Chapter, id: String): Chapter {
        val inA = id in a.order
        return if (inA != id in b.order) { if (inA) b else a } else if (b.updatedAt > a.updatedAt) b else a
    }

    /** 파일에서 읽기만 한 글([blocks] = 장 id → 블록)에서 두 번 나오는 것을 한 번만 남긴다. */
    fun once(chapters: List<Chapter>, blocks: Map<String, List<Block>>): Map<String, List<Block>> {
        val seen = HashMap<String, Pair<Chapter, Block>>()
        val out = HashMap<String, HashSet<String>>()
        for (c in chapters) for (b in blocks[c.id].orEmpty()) {
            if (!Ids.isMade(b.id)) continue
            val (before, twin) = seen.put(b.id, c to b) ?: continue
            val stays = stays(before, c, b.id)
            if (stays.id == before.id) seen[b.id] = before to twin
            if (twin == b) out.getOrPut(if (stays.id == c.id) before.id else c.id) { HashSet() } += b.id
        }
        return if (out.isEmpty()) blocks else blocks.mapValues { (id, list) -> out[id]?.let { gone -> list.filter { it.id !in gone } } ?: list }
    }
}
