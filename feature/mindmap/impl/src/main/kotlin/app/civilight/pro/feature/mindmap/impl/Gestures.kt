package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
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
    /** 두 번 누름: 모두 보이게. */
    fun twice()
    /** 빈 곳을 꾹 누름. 자리는 판의 좌표(dp). */
    fun hold(x: Float, y: Float)
    fun lifted(id: String)
    fun dropped(id: String, x: Float, y: Float)
    /** 점선을 카드까지 끌어다 놓음. */
    fun linked(to: String)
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

private const val DOUBLE = 300L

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
        val linking = state.pull != null
        if (card != null && !linking) card.pressed = true
        var hand = Hand.Still
        var last = down.uptimeMillis
        var done = false
        // 판을 미는 동안 붙들고 있는 점.
        var grip = start; var raw = view.now
        var spread = 0f
        try {
            while (true) {
                val e = if (hand != Hand.Still || card != null || linking || !on.canEdit) awaitPointerEvent()
                else withTimeoutOrNull((viewConfiguration.longPressTimeoutMillis - (last - down.uptimeMillis)).coerceAtLeast(1)) { awaitPointerEvent() }
                if (e == null) { hand = Hand.Held; on.tick(); on.hold(view.worldX(start.x), view.worldY(start.y)); continue }
                last = e.changes.first().uptimeMillis
                val live = e.changes.filter { it.pressed }
                if (live.isEmpty()) { e.changes.forEach { track.addPosition(it.uptimeMillis, it.position); it.consume() }; break }
                if (e.changes.any { it.isConsumed } && hand == Hand.Still) return@awaitEachGesture
                val at = live[0].position
                if (live.size >= 2 && hand != Hand.Card && hand != Hand.Link && hand != Hand.Held) {
                    val c = (live[0].position + live[1].position) / 2f
                    val s = (live[0].position - live[1].position).getDistance()
                    if (hand != Hand.Zoom) { hand = Hand.Zoom; card?.pressed = false; raw = view.now; spread = s; grip = c }
                    // 두 손가락의 가운데에 있던 점이 가운데를 따라간다.
                    val z = raw.zoomTo(raw.zoom * (s / spread.coerceAtLeast(1f)), grip.x, grip.y)
                    raw = z.copy(x = z.x + c.x - grip.x, y = z.y + c.y - grip.y)
                    spread = s; grip = c
                    view.pan(raw)
                } else when (hand) {
                    Hand.Zoom -> { hand = Hand.Pan; raw = view.now; grip = at; track.resetTracking() }
                    Hand.Pan -> { track.addPosition(live[0].uptimeMillis, at); raw = raw.copy(x = raw.x + at.x - grip.x, y = raw.y + at.y - grip.y); grip = at; view.pan(raw) }
                    Hand.Card -> { track.addPosition(live[0].uptimeMillis, at); if (state.dragTo(at)) on.tick() }
                    Hand.Link -> if (state.pullTo(at)) on.tick()
                    Hand.Held -> Unit
                    Hand.Still -> {
                        track.addPosition(live[0].uptimeMillis, at)
                        if ((at - start).getDistance() > viewConfiguration.touchSlop) {
                            grip = at; raw = view.now
                            card?.pressed = false
                            hand = when {
                                linking -> { state.pullTo(at); Hand.Link }
                                card != null && on.canEdit -> { state.lift(card, at); on.tick(); on.lifted(card.id); Hand.Card }
                                else -> Hand.Pan
                            }
                        }
                    }
                }
                live.forEach { it.consume() }
            }
            done = true
            val v = track.calculateVelocity(Velocity(8000f * density, 8000f * density))
            when (hand) {
                Hand.Card -> state.drop(v.x / (view.zoom * density), v.y / (view.zoom * density))?.let { (id, x, y) -> on.tick(); on.dropped(id, x, y) }
                Hand.Link -> { val to = state.pull?.to; if (to != null) on.linked(to.id) else state.rewind() }
                Hand.Pan -> view.settle(v.x, v.y)
                Hand.Zoom -> view.settle()
                Hand.Held -> Unit
                Hand.Still -> {
                    val twice = down.uptimeMillis - tapAt < DOUBLE && (start - tapSpot).getDistance() < 24f * density
                    tapAt = if (twice) 0L else down.uptimeMillis; tapSpot = start
                    when {
                        twice && !linking -> on.twice()
                        moving -> view.settle()   // 미끄러지는 판을 멈추려고 댄 손
                        card != null -> on.tapCard(card.id)
                        else -> { view.settle(); val e = if (linking) null else state.lineAt(start); if (e != null) on.tapLine(e.line.id) else on.tapEmpty() }
                    }
                }
            }
        } finally {
            card?.pressed = false
            if (!done) { if (hand == Hand.Card) state.cancelDrag(); if (hand == Hand.Link) state.rewind(); if (hand == Hand.Pan || hand == Hand.Zoom) view.settle() }
        }
    }
}

private enum class Hand { Still, Card, Link, Pan, Zoom, Held }

/** 마우스 휠: 가리킨 자리를 중심으로 확대 · 축소. */
internal suspend fun PointerInputScope.graphWheel(view: ViewState) = awaitPointerEventScope {
    while (true) {
        val e = awaitPointerEvent()
        if (e.type != PointerEventType.Scroll) continue
        val c = e.changes.first()
        view.wheel(exp(-c.scrollDelta.y * 0.12f), c.position.x, c.position.y)
        c.consume()
    }
}
