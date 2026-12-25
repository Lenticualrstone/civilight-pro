package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlin.math.exp

/** 손가락이 한 일. 판([GraphPlate])이 받아 저장소나 메뉴로 잇는다. */
internal interface Touches {
    val canEdit: Boolean
    /** 글을 쓰는 중인 카드: 그 안의 손가락은 글칸의 것이다. */
    val writing: String?
    fun tapCard(id: String)
    fun tapLine(id: String)
    fun tapEmpty()
    /** 두 번 누름: 누른 자리(px)를 붙든 채 확대. */
    fun twice(x: Float, y: Float)
    /** 빈 곳을 꾹 누름. 자리는 판의 좌표(dp). */
    fun hold(x: Float, y: Float)
    fun lifted(id: String)
    fun dropped(id: String, x: Float, y: Float)
    /** 끌던 손가락을 시스템이 가져감(뒤로 가기 손짓 · 알림): 카드는 온 자리로. */
    fun cancelled()
    /** 점선을 카드까지 끌어다 놓음. */
    fun linked(to: String)
    /** 이미 이어진 카드 위에서 놓음. */
    fun missed()
    /** 점을 잡아 선을 끌기 시작함. */
    fun grabbed()
    /** 판을 밀거나 확대하기 시작함. */
    fun panned()
    /** 가벼운 진동. */
    fun tick()
}

/** 카드 · 선을 누르는 자리는 화면에서 적어도 48. */
internal fun GraphState.cardAt(p: Offset): CardNode? {
    val x = view.worldX(p.x); val y = view.worldY(p.y); val least = 24f / view.zoom
    return order.lastOrNull { val b = it.now(); b.holds(x, y) || kotlin.math.abs(x - b.x) <= maxOf(b.hw, least) && kotlin.math.abs(y - b.y) <= maxOf(b.hh, least) && (b.hw < least || b.hh < least) }
}

/** 이름을 누르거나 선에서 22 안. */
internal fun GraphState.lineAt(p: Offset): LineNode? {
    val x = view.worldX(p.x); val y = view.worldY(p.y); val k = 1f / view.zoom
    var best: LineNode? = null; var least = 22f * k
    for (e in lines) {
        val c = e.shape()
        if (!c.open) continue
        val onName = e.nameW > 0f && labelRoom(c, e.nameW) > 0f && kotlin.math.abs(x - c.x(e.at)) <= maxOf(e.nameW / 2, 24f * k) && kotlin.math.abs(y - c.y(e.at)) <= maxOf(e.nameH / 2, 24f * k)
        val d = if (onName) 0f else c.away(x, y)
        if (d < least) { least = d; best = e }
    }
    return best
}

/** 두 번 누름으로 치는 사이(ms). */
internal const val DOUBLE = 320L

/** 판 하나의 손가락을 모두 맡는다: 카드 끌기 · 판 밀기 · 두 손가락 확대 · 누름 · 두 번 누름 · 잇는 점선. */
internal suspend fun PointerInputScope.graphTouches(state: GraphState, on: Touches) {
    val view = state.view
    var tapAt = 0L; var tapSpot = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown()
        val start = down.position
        val card = state.cardAt(start)
        if (card != null && card.id == on.writing) { while (awaitPointerEvent().changes.any { it.pressed }) Unit; return@awaitEachGesture }
        val moving = view.stop()
        val track = VelocityTracker().apply { addPosition(down.uptimeMillis, start) }
        // 놓친 선이 점으로 감겨 가는 잠깐은 잇는 중으로 치지 않는다.
        val linking = state.tie.pull?.quick == false
        val dot = if (linking || !on.canEdit) null else state.tie.dotAt(start)
        if (card != null && !linking && dot == null) card.pressed = true
        var hand = Hand.Still
        var last = down.uptimeMillis
        var done = false; var cut = false
        // 판을 미는 동안 붙들고 있는 점.
        var grip = start; var raw = view.now
        var spread = 0f; var one: PointerId? = null; var two: PointerId? = null
        try {
            while (true) {
                val e = if (hand != Hand.Still || card != null || dot != null || linking || !on.canEdit) awaitPointerEvent()
                else withTimeoutOrNull((viewConfiguration.longPressTimeoutMillis - (last - down.uptimeMillis)).coerceAtLeast(1)) { awaitPointerEvent() }
                if (e == null) { hand = Hand.Held; on.tick(); on.hold(view.worldX(start.x), view.worldY(start.y)); continue }
                last = e.changes.first().uptimeMillis
                val live = e.changes.filter { it.pressed }
                // 카드와 점선은 처음 댄 손가락만 따른다. 곁에 닿은 다른 손가락으로 건너뛰지 않는다.
                val mine = e.changes.firstOrNull { it.id == down.id }
                val alone = hand == Hand.Card || hand == Hand.Link || hand == Hand.Held
                if (live.isEmpty() || alone && mine?.pressed != true) {
                    // 이 판에는 떼는 손을 먼저 받아 가는 것이 없다. 이미 받아 간 것이면 시스템이 손짓을 끊은 것이다.
                    (mine ?: e.changes.first()).let { cut = it.isConsumed; track.addPosition(it.uptimeMillis, it.position) }
                    e.changes.forEach { it.consume() }; break
                }
                if (e.changes.any { it.isConsumed } && hand == Hand.Still) return@awaitEachGesture
                val now = if (alone && mine != null) mine else live[0]
                val at = now.position
                if (live.size >= 2 && !alone) {
                    val c = (live[0].position + live[1].position) / 2f
                    val s = (live[0].position - live[1].position).getDistance()
                    // 두 손가락이 되거나 짝이 바뀌면 지금 자리에서 새로 붙든다.
                    if (hand != Hand.Zoom || live[0].id != one || live[1].id != two) { if (hand != Hand.Zoom) on.panned(); hand = Hand.Zoom; card?.pressed = false; raw = view.now; spread = s; grip = c; one = live[0].id; two = live[1].id }
                    // 두 손가락의 가운데에 있던 점이 가운데를 따라간다.
                    val z = raw.zoomTo(raw.zoom * (s / spread.coerceAtLeast(1f)), grip.x, grip.y)
                    raw = z.copy(x = z.x + c.x - grip.x, y = z.y + c.y - grip.y)
                    spread = s; grip = c
                    view.pan(raw)
                } else when (hand) {
                    Hand.Zoom -> { hand = Hand.Pan; raw = view.now; grip = at; track.resetTracking() }
                    Hand.Pan -> { track.addPosition(now.uptimeMillis, at); raw = raw.copy(x = raw.x + at.x - grip.x, y = raw.y + at.y - grip.y); grip = at; view.pan(raw) }
                    Hand.Card -> { track.addPosition(now.uptimeMillis, at); if (state.dragTo(at)) on.tick() }
                    Hand.Link -> if (state.tie.follow(at)) on.tick()
                    Hand.Held -> Unit
                    Hand.Still -> {
                        track.addPosition(now.uptimeMillis, at)
                        // 점은 조금만 움직여도 바로 따라나선다.
                        if ((at - start).getDistance() > if (dot != null) 2f * density else viewConfiguration.touchSlop) {
                            grip = at; raw = view.now
                            card?.pressed = false
                            hand = when {
                                linking -> { state.tie.follow(at); Hand.Link }
                                dot != null -> { on.tick(); on.grabbed(); state.tie.grab(dot); state.tie.follow(at); Hand.Link }
                                // 처음 댄 자리를 붙든다. 알아차리기까지 간 거리도 카드가 부드럽게 따라잡는다.
                                card != null && on.canEdit -> { state.lift(card, start); on.tick(); on.lifted(card.id); state.dragTo(at); Hand.Card }
                                else -> { on.panned(); Hand.Pan }
                            }
                        }
                    }
                }
                live.forEach { it.consume() }
            }
            if (cut) { if (hand == Hand.Card) { state.cancelDrag(); on.cancelled(); done = true }; return@awaitEachGesture }
            done = true
            val v = track.calculateVelocity(Velocity(8000f * density, 8000f * density))
            when (hand) {
                Hand.Card -> state.drop(v.x / (view.zoom * density), v.y / (view.zoom * density))?.let { (id, x, y) -> on.tick(); on.dropped(id, x, y) }
                Hand.Link -> {
                    val p = state.tie.pull; val to = p?.to
                    when {
                        to != null -> on.linked(to.id)
                        else -> { if (p?.again == true) on.missed(); state.tie.rewind() }
                    }
                }
                Hand.Pan -> view.settle(v.x, v.y)
                Hand.Zoom -> view.settle()
                Hand.Held -> Unit
                Hand.Still -> {
                    val twice = down.uptimeMillis - tapAt < DOUBLE && (start - tapSpot).getDistance() < 24f * density
                    tapAt = if (twice) 0L else down.uptimeMillis; tapSpot = start
                    when {
                        twice && !linking -> on.twice(start.x, start.y)
                        moving -> view.settle()   // 미끄러지는 판을 멈추려고 댄 손
                        // 점은 끄는 것이다. 빗맞은 누름에 고름이 풀리지도 않는다. 조금 벗어난 자리에 카드나 선이 있으면 그것을 누른 것이다.
                        dot != null && (state.tie.away(dot, start) <= 12f || card == null && state.lineAt(start) == null) -> Unit
                        card != null -> on.tapCard(card.id)
                        else -> { view.settle(); val e = if (linking) null else state.lineAt(start); if (e != null) on.tapLine(e.line.id) else on.tapEmpty() }
                    }
                }
            }
        } finally {
            card?.pressed = false
            if (!done) { if (hand == Hand.Card) state.cancelDrag(); if (hand == Hand.Link) state.tie.rewind(); if (hand == Hand.Pan || hand == Hand.Zoom) view.settle() }
        }
    }
}

private enum class Hand { Still, Card, Link, Pan, Zoom, Held }

/** 마우스 휠: 가리킨 자리를 중심으로 확대 · 축소. */
internal suspend fun PointerInputScope.graphWheel(view: ViewState, on: Touches) = awaitPointerEventScope {
    while (true) {
        val e = awaitPointerEvent()
        if (e.type != PointerEventType.Scroll) continue
        val c = e.changes.first()
        on.panned()
        view.wheel(exp(-c.scrollDelta.y * 0.12f), c.position.x, c.position.y)
        c.consume()
    }
}
