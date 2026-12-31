package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import kotlin.math.roundToInt

// 타임라인에서 사건을 옮길 때의 셈. 끌어 옮기기 · 연도 칸 고치기 · 위로 아래로 옮기기가 모두 이것 하나를 지난다.
//
// 옮기면 그 사건의 연도와 같은 해의 순서만 바뀐다.
// - 「~경」은 남는다(312년경 → 320년경). 때 모름으로 가면 보이지 않을 뿐, 다시 연도를 받으면 돌아온다.
// - 「대신 보일 글」은 사람이 쓴 글이라 지우지 않는다. 연도와 어긋날 수 있어 알림으로 알린다.
// - 상위 사건을 옮겨도 하위 사건은 제 연도에 남고, 소속도 그대로다. 하위 사건만 다른 해로 가도 된다.
// - 연도를 지우면(때 모름의 자리에 놓으면) 맨 뒤로 간다.

/** 옮기면 바뀌는 두 가지. */
internal data class EventSeat(val time: EventTime?, val order: Int?)
internal class EventChange(val id: String, val was: EventSeat, val now: EventSeat)

private val WikiPage.year get() = time?.year
private val WikiPage.seat get() = EventSeat(time, order)

/** [year]년의 때. ~경과 대신 보일 글은 그대로. */
internal fun EventTime?.at(year: Int?): EventTime? = if (this?.year == year) this else (this ?: EventTime()).copy(year = year)

/** [id]를 [to]의 자리로. [to]가 사건이 아니면(제목 · 새 사건) 그쪽의 끝으로. 바뀌는 것이 없으면 null. */
internal fun moveTo(ordered: List<WikiPage>, id: String, to: String): List<WikiPage>? {
    val from = ordered.indexOfFirst { it.id == id }
    val at = ordered.indexOfFirst { it.id == to }.let { if (it >= 0) it else if (to == TimelineTitle) 0 else ordered.lastIndex }
    if (from < 0 || from == at) return null
    return ordered.toMutableList().apply { add(at, removeAt(from)) }
}

/** 목록에서 사건들 위에 있는 줄의 key. */
internal const val TimelineTitle = "title"

/**
 * 끄는 동안의 연도. [shown] = 지금 보이는 차례([id]는 놓일 자리에), [from] = 집은 자리의 번호, [part] = 자리 안에서의 높이(0 = 위 끝, 1 = 아래 끝).
 * 집은 자리이거나 지금 연도가 앞뒤 사건 사이에 들면 그대로(순서만 바뀜), 아니면 두 연도 사이를 높이만큼. 앞이 때 모름이면 때 모름.
 */
internal fun yearAt(shown: List<WikiPage>, id: String, from: Int, part: Float): Int? {
    val k = shown.indexOfFirst { it.id == id }
    if (k < 0) return null
    val mine = shown[k].year
    if (k == from) return mine
    val up = shown.getOrNull(k - 1)
    if (up != null && up.year == null) return null
    val a = up?.year
    val b = shown.getOrNull(k + 1)?.year
    val lo = a ?: b ?: return mine
    val hi = b ?: lo
    if (mine != null && mine >= (a ?: Int.MIN_VALUE) && mine <= (b ?: Int.MAX_VALUE)) return mine
    return (lo + (hi.toDouble() - lo) * part.coerceIn(0f, 1f)).roundToInt()
}

/**
 * 자리 안에서의 높이. 막 자리가 바뀐 순간에는 목록이 아직 옛 자리([laid])에 놓여 있다 — 그때 잰 높이([raw])는 쓸 수 없으므로
 * 넘어온 쪽의 끝으로 친다(아래로 넘어왔으면 새 자리의 위 끝). 그대로 놓아도 연도가 앞뒤 사건을 벗어나지 않는다.
 */
internal fun partOf(at: Int, laid: Int, raw: Float): Float = if (laid < 0 || laid == at) raw else if (laid < at) 0f else 1f

/** [year]를 칸에 적었을 때 놓일 자리: 더 늦은 해의 바로 앞(같은 해면 그 뒤), 연도가 없으면 맨 끝. 같은 해면 그대로. */
internal fun seatedAt(ordered: List<WikiPage>, id: String, year: Int?): List<WikiPage> {
    val me = ordered.firstOrNull { it.id == id } ?: return ordered
    if (me.year == year) return ordered
    val rest = ordered.filter { it.id != id }
    val at = if (year == null) -1 else rest.indexOfFirst { p -> p.year.let { it == null || it > year } }
    return rest.toMutableList().apply { add(if (at < 0) size else at, me) }
}

/**
 * [shown]의 차례로 놓고 [id]의 때를 [time]으로 할 때 저장할 것. 저장한 뒤의 [timelineOrder]는 [shown]과 꼭 같다.
 * 옮겨 간 해의 순서를 적고, 떠난 해는 남은 사건의 자리가 흔들릴 때만(상위 사건이 빠져 하위 사건이 흩어질 때) 적는다.
 */
internal fun seatChanges(shown: List<WikiPage>, id: String, time: EventTime?): List<EventChange> {
    val old = shown.firstOrNull { it.id == id } ?: return emptyList()
    val same = shown.map { if (it.id == id) it.copy(time = time) else it }
    // ~경이나 대신 보일 글만 고쳤으면 순서에는 손대지 않는다.
    if (old.year == time?.year && timelineOrder(same).map { it.id } == same.map { it.id }) return if (old.time == time) emptyList() else listOf(EventChange(id, old.seat, EventSeat(time, old.order)))
    var next = numbered(same, time?.year)
    if (old.year != time?.year && timelineOrder(next).map { it.id } != next.map { it.id }) next = numbered(next, old.year)
    return shown.zip(next).mapNotNull { (a, b) -> if (a.seat == b.seat) null else EventChange(a.id, a.seat, b.seat) }
}

/** [year]년의 사건에 차례를 적는다. 혼자면 적지 않는다: 뒤에 생길 사건이 저절로 제자리를 찾게. */
private fun numbered(list: List<WikiPage>, year: Int?): List<WikiPage> {
    val alone = list.count { it.year == year } < 2
    var i = 0
    return list.map { if (it.year == year) it.copy(order = if (alone) null else i++) else it }
}

/** 저장한다. 그 사이 고친 글을 덮지 않게 저장소의 지금 페이지에서 때와 순서만 바꾼다. 하나라도 받지 않으면 false. */
internal fun List<EventChange>.apply(page: (String) -> WikiPage?, write: (WikiPage) -> Boolean): Boolean =
    all { c -> page(c.id)?.let { write(it.copy(time = c.now.time, order = c.now.order)) } ?: true }

/** 되돌린다. 옮긴 뒤에 사람이 또 고친 때나 순서는 그대로 둔다. */
internal fun List<EventChange>.revert(page: (String) -> WikiPage?, write: (WikiPage) -> Boolean): Boolean = all { c ->
    val p = page(c.id) ?: return@all true
    write(p.copy(time = if (p.time == c.now.time) c.was.time else p.time, order = if (p.order == c.now.order) c.was.order else p.order))
}

/** 옮긴 뒤의 알림. 연도는 끝말 「변경됨」의 뒤에 둔다. 앞에 두면 되돌린 뒤의 알림이 「312년 → 320년 되돌림」이 되어 뜻이 뒤집힌다. */
internal fun movedNotice(p: WikiPage, time: EventTime?, unknown: String): String {
    fun EventTime?.said() = yearText(this?.year, this?.approx == true, unknown)
    // 끌어서 정한 연도는 어림값이다. 옛 연도를 함께 보여 다시 적을 수 있게.
    val what = if (p.year != time?.year) "연도 변경됨 · ${p.time.said()} → ${time.said()}" else if (p.time != time) "때 변경됨" else "순서 변경됨"
    return if (p.year != time?.year && time?.text?.isNotBlank() == true) "$what · 대신 보일 글은 그대로" else what
}

/** 같은 해(또는 같은 「때 모름」) 안에서 [by]칸(−1 위로, 1 아래로). 그 해의 끝이면 null — 다른 해로는 「연도 변경」으로. */
internal fun stepInYear(ordered: List<WikiPage>, id: String, by: Int): List<WikiPage>? {
    val i = ordered.indexOfFirst { it.id == id }
    val to = ordered.getOrNull(i + by) ?: return null
    return if (i < 0 || to.year != ordered[i].year) null else moveTo(ordered, id, to.id)
}
