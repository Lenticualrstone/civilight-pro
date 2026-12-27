package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import kotlin.math.round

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

// ── 얼굴 줄(자리는 모두 dp) ──

/** 얼굴 한 칸: 그림 36을 담은 누르는 자리. */
internal const val SEAT = 48f
/** 한꺼번에 보이는 얼굴은 셋까지. 넷부터는 옆으로 밀거나 「+N」에서 고른다. */
private const val FACES = 3
/** 놓은 속도(초당)로 더 미끄러질 몫. */
private const val GLIDE = 0.1657f

/**
 * 얼굴 줄에 담을 화자. 한 번 앉은 얼굴([seated])은 화면을 떠날 때까지 제자리에 있고, 새 얼굴은 끝에 붙는다 —
 * 화자를 고르거나 글을 보내는 것만으로 얼굴의 차례가 바뀌지 않는다. 보관한 사람([live]가 아님)은 지금 화자([now])일 때만 남는다.
 */
internal fun rowOf(seated: List<String>, voices: List<String>, now: String?, live: (String) -> Boolean): List<String> {
    val out = LinkedHashSet<String>()
    seated.filterTo(out) { it == now || live(it) }
    out += voices
    if (now != null) out += now
    return out.toList()
}

/** 얼굴 줄의 창: 보이는 칸([seats])과 창 밖의 화자 수([rest] — 0이면 밀 것도 「+N」도 없다). */
internal data class FaceWindow(val seats: Int, val rest: Int) {
    /** 얼굴과 「+N」(아무도 없으면 「화자 선택」)이 차지하는 칸. */
    val cells: Int get() = (seats + if (rest > 0) 1 else 0).coerceAtLeast(1)
    /** 끝까지 밀었을 때의 자리(0 이하). */
    val far: Float get() = -SEAT * rest
}

/** 화자 [count]명을 [room]칸에: 셋까지는 모두, 넘치면 셋(좁으면 그보다 적게)과 「+N」. */
internal fun windowOf(count: Int, room: Int): FaceWindow {
    if (count <= minOf(FACES, room)) return FaceWindow(count, 0)
    val seats = minOf(FACES, room - 1).coerceAtLeast(1)
    return FaceWindow(seats, count - seats)
}

/** 놓았을 때 멈출 자리: 던진 만큼 더 간 곳에서 가장 가까운 얼굴. */
internal fun stopAt(at: Float, speed: Float, far: Float): Float = (round((at + speed * GLIDE) / SEAT) * SEAT).coerceIn(far, 0f) + 0f

/** [i]번째 얼굴이 창 안에 들어오는 가장 가까운 자리. 이미 보이면 그대로, 없으면(-1) 끝을 넘지 않게만. */
internal fun showAt(i: Int, at: Float, window: FaceWindow): Float =
    (if (i < 0) at else at.coerceIn(-SEAT * i, SEAT * (window.seats - 1 - i))).coerceIn(window.far, 0f) + 0f

/** 창의 끝에 걸친 얼굴의 크기와 짙기(0–1). [x] = 창 안에서의 왼쪽 끝. 잘리지 않고 끝선 안에서 작아진다([edgeShift]). */
internal fun edgeOf(x: Float, wide: Float): Float = (minOf(x + SEAT, wide - x) / SEAT).coerceIn(0f, 1f)
internal fun edgeShift(x: Float, v: Float): Float = (if (x < 0) SEAT / 2 else -SEAT / 2) * (1 - v)

/** 끝을 넘어 늘어진 줄을 다시 잡을 때, 보이던 자리에서 이어지는 손의 자리([rubber]의 거꾸로). */
internal fun gripOf(at: Float, far: Float, room: Float): Float {
    fun back(e: Float) = if (e >= room) e else e * room / (0.55f * (room - e))
    return if (at > 0f) back(at) else if (at < far) far - back(far - at) else at
}

/** 처음 고를 화자: 마지막 대사의 화자 → 이 장의 화자 → 인물이 하나뿐이면 그 인물. */
internal fun firstVoice(blocks: List<Block>, voices: List<String>, all: List<String>, live: (String) -> Boolean): String? =
    blocks.lastOrNull { it.type == BlockType.Dialogue && it.speaker != null }?.speaker?.takeIf(live) ?: voices.firstOrNull() ?: all.singleOrNull()

/** 대사로 바꿀 블록의 화자: 블록이 지닌 화자(보관한 인물이라도) → 지침이 되기 전의 화자 → 바로 앞 대사의 화자 → 지금 화자. */
internal fun voiceFor(b: Block, blocks: List<Block>, before: String?, now: String?, live: (String) -> Boolean): String? {
    b.speaker?.let { return it }
    before?.takeIf(live)?.let { return it }
    val i = blocks.indexOfFirst { it.id == b.id }
    for (k in i - 1 downTo 0) blocks[k].let { p -> if (p.type == BlockType.Dialogue) p.speaker?.takeIf(live)?.let { return it } }
    return now?.takeIf(live)
}
