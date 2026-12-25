package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType

/*
 * 화자의 셈(시험: VoicesTest). 화자 = 인물 페이지의 id.
 */

/**
 * 이 장의 화자, **처음 나온 차례**. 저장된 `Chapter.speakers`는 쓸 때마다 앞뒤가 바뀌므로 차례로 쓰지 않고,
 * 원고에 아직 나오지 않은 화자를 뒤에 더하는 데만 쓴다.
 */
internal fun voicesOf(blocks: List<Block>, recent: List<String>, live: (String) -> Boolean): List<String> {
    val out = LinkedHashSet<String>()
    for (b in blocks) if (b.type == BlockType.Dialogue) b.speaker?.let { out += it }
    out += recent
    return out.filter(live)
}

/** 입력 막대에 보일 얼굴([shown], 셋까지)과 나머지 수([rest]). */
internal data class Strip(val shown: List<String>, val rest: Int)

/**
 * 먼저 나온 셋 + 나머지 수. 셋 안에 없는 화자를 고르면 셋째 자리에 앉고, 다른 얼굴로 옮겨 가도 그 자리에 남는다
 * ([third] = 마지막으로 셋째 자리에 앉은 사람). 얼굴의 차례는 고르는 것만으로 바뀌지 않는다.
 */
internal fun stripOf(voices: List<String>, now: String?, third: String?): Strip {
    val all = if (now == null || now in voices) voices else voices + now
    if (all.size <= 3) return Strip(all, 0)
    val head = all.take(3)
    val guest = now?.takeIf { it !in head } ?: third?.takeIf { it in all && it !in head && (now == null || head.indexOf(now) < 2) }
    return Strip(if (guest == null) head else head.take(2) + guest, all.size - 3)
}

/** 처음 고를 화자: 마지막 대사의 화자 → 이 장의 화자 → 인물이 하나뿐이면 그 인물. */
internal fun firstVoice(blocks: List<Block>, voices: List<String>, all: List<String>, live: (String) -> Boolean): String? =
    blocks.lastOrNull { it.type == BlockType.Dialogue && it.speaker != null }?.speaker?.takeIf(live) ?: voices.firstOrNull() ?: all.singleOrNull()

/** 대사로 바꿀 블록의 화자: 지침이 되기 전의 화자 → 바로 앞 대사의 화자 → 지금 화자. */
internal fun voiceFor(b: Block, blocks: List<Block>, before: String?, now: String?, live: (String) -> Boolean): String? {
    b.speaker?.takeIf(live)?.let { return it }
    before?.takeIf(live)?.let { return it }
    val i = blocks.indexOfFirst { it.id == b.id }
    for (k in i - 1 downTo 0) blocks[k].let { p -> if (p.type == BlockType.Dialogue) p.speaker?.takeIf(live)?.let { return it } }
    return now?.takeIf(live)
}
