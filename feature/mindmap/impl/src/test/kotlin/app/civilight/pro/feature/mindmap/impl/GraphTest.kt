package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 손가락 · 버튼 · 뒤로가 부르는 일을 화면과 같은 차례로 밟는다. 저장소는 기억 속의 것. */
class GraphTest {
    private fun near(a: Float, b: Float, off: Float = 0.6f) = assertTrue(abs(a - b) < off, "$a ≠ $b")

    @Test fun 카드를_고르면_이어진_것만_또렷하고_자리는_그대로() {
        val d = Desk(); val was = d.state.order.map { it.id to it.toX }
        d.g.tapCard("n0"); d.rest()
        assertEquals(1f, d.dim("n0")); assertEquals(1f, d.dim("n1")); assertEquals(FAINT, d.dim("n2")); assertEquals(FAINT, d.dim("n4"))
        assertEquals(1f, d.state.line(d.line("스승").id)!!.dim); assertEquals(FAINT, d.state.line(d.line("동료").id)!!.dim)
        // 다른 카드로 옮기면 그 카드의 이웃으로 바뀐다.
        d.g.tapCard("n2"); d.rest()
        assertEquals(FAINT, d.dim("n0")); assertEquals(1f, d.dim("n1"))
        assertEquals(was, d.state.order.map { it.id to it.toX })
    }

    @Test fun 같은_카드나_빈_곳을_다시_누르면_모두_돌아온다() {
        val d = Desk()
        d.g.tapCard("n0"); d.rest(); d.g.tapCard("n0"); d.freed()
        assertNull(d.g.kept.picked); assertTrue(d.state.order.all { it.dim == 1f })
        d.g.tapCard("n0"); d.rest(); d.g.tapEmpty(); d.freed()
        assertNull(d.g.kept.picked); assertTrue(d.state.lines.all { it.dim == 1f })
    }

    @Test fun 두_번_누르면_고름은_그대로이고_누른_자리를_붙든_채_커졌다가_제_크기로() {
        val d = Desk(); val v = d.state.view
        d.g.tapCard("n0"); d.rest()
        val x = v.worldX(420f); val y = v.worldY(400f)
        d.g.tapEmpty(); d.g.twice(420f, 400f); d.later()
        assertEquals("n0", d.g.kept.picked); near(v.zoom, 1.6f, 0.001f); near(v.worldX(420f), x); near(v.worldY(400f), y)
        d.g.twice(420f, 400f); assertEquals(MAX_ZOOM, v.zoom)
        d.g.twice(420f, 400f); near(v.zoom, 1f, 0.001f)
        // 둘째 누름이 길어 그새 풀렸어도 되살린다.
        d.g.tapEmpty(); d.freed(); assertNull(d.g.kept.picked); d.g.twice(420f, 400f); assertEquals("n0", d.g.kept.picked)
        // 풀리고 한참 뒤의 두 번 누름은 되살리지 않는다.
        d.g.tapEmpty(); d.freed(); Thread.sleep(DOUBLE * 3); d.g.twice(420f, 400f); assertNull(d.g.kept.picked)
    }

    @Test fun 고른_카드_끝의_점을_다른_카드로_끌면_이어지고_그만두면_고른_채로_남는다() {
        val d = Desk(); val s = d.state
        assertNull(s.tie.dotAt(d.at(60f)))
        d.g.tapCard("n0"); d.rest()
        // 누르는 자리는 바깥 36 · 안 12 · 위아래 24.
        assertNotNull(s.tie.dotAt(d.at(95f, 23f))); assertNull(s.tie.dotAt(d.at(97f))); assertNull(s.tie.dotAt(d.at(47f))); assertNull(s.tie.dotAt(d.at(60f, 25f)))
        d.g.grabbed(); s.tie.grab(d.dot(1)); s.tie.follow(d.at(100f, 90f)); d.rest(10)
        // 끄는 동안에는 모두 또렷해지고, 고른 것과 막대는 그대로다.
        assertTrue(d.dim("n4") > FAINT); assertEquals("n0", d.g.kept.picked); assertFalse(d.g.linking)
        assertTrue(s.tie.follow(d.at(600f, 40f))); assertEquals("n3", s.tie.pull?.to?.id)
        d.g.linked("n3"); d.rest(30)
        assertEquals("n3", d.g.kept.to); assertNull(s.tie.pull); assertNotNull(s.tie.pending)
        d.g.leaveLink(); d.rest()
        assertNull(s.tie.pending); assertEquals("n0", d.g.kept.picked); assertEquals(FAINT, d.dim("n4")); assertTrue(s.tie.sides.all(s.tie::shown)); assertNull(s.tie.pull)
        s.tie.grab(d.dot(1)); s.tie.follow(d.at(600f, 40f)); d.g.linked("n3"); d.g.kept.label = "은인"; d.g.aimWay(Way.Out); d.g.join(); d.rest()
        assertEquals("n0", d.line("은인").from); assertEquals(1f, d.dim("n3")); assertFalse(d.g.linking)
    }

    @Test fun 점에서_나온_선은_놓치면_바로_거두고_잇기도_끝난다() {
        val d = Desk(); val s = d.state; d.g.tapCard("n0"); d.rest()
        s.tie.grab(d.dot(1)); s.tie.follow(d.at(200f, 10f))
        assertTrue(s.tie.pull!!.again); assertNull(s.tie.pull!!.to)
        s.tie.follow(d.at(100f, 200f)); assertFalse(s.tie.pull!!.again)
        s.tie.rewind(); assertFalse(s.tie.follow(d.at(300f, 200f))); assertNull(s.tie.pull)
        d.rest(); assertTrue(s.tie.sides.all(s.tie::shown)); assertEquals("n0", d.g.kept.picked)
        // 끄는 도중의 뒤로는 선만, 그다음 뒤로가 고름을 놓는다.
        s.tie.grab(d.dot(1)); s.tie.follow(d.at(100f, 200f)); assertTrue(d.g.back()); assertEquals("n0", d.g.kept.picked); d.rest(); assertTrue(d.g.back()); assertNull(d.g.kept.picked)
    }

    @Test fun 고칠_수_없으면_점이_없고_도중에_막히면_끌던_선도_거둔다() {
        val d = Desk(); val s = d.state; d.g.tapCard("n0"); d.rest(); s.tie.grab(d.dot(1)); s.tie.follow(d.at(100f, 200f))
        d.g.canEdit = false; d.shelf.shut = true; d.g.halt(); d.rest()
        assertNull(s.tie.pull); assertFalse(s.tie.follow(d.at(600f))); assertTrue(s.tie.sides.none(s.tie::shown)); assertNull(s.tie.dotAt(d.at(60f)))
        d.g.tapCard("n2"); d.rest(); assertEquals(FAINT, d.dim("n0"))
    }

    @Test fun 끈_카드가_골라지고_끄는_동안에는_흐리지_않다가_놓으면_이웃만_남는다() {
        val d = Desk(); val s = d.state; var seen: String? = null; d.g.onPick = { seen = it.id }
        d.g.tapCard("n0"); d.rest()
        d.g.lifted("n4"); s.lift(s.nodes.getValue("n4"), d.at(800f)); s.dragTo(d.at(800f, 150f)); d.rest()
        assertEquals("n4", d.g.kept.picked); assertEquals("n0", seen); assertTrue(s.order.all { it.dim == 1f })
        val (id, x, y) = s.drop()!!; d.g.dropped(id, x, y); d.rest()
        assertEquals("n4", seen); assertEquals(FAINT, d.dim("n0")); assertEquals(150 - 28, d.shelf.now.map.node("n4")!!.y)
    }

    @Test fun 이름을_고치다_뒤로_가면_옛_이름이고_완료나_바깥_누름은_새_이름() {
        val d = Desk(); val id = d.line("스승").id
        d.g.tapLine(id); d.g.startRename(id); d.g.kept.label = "선배"; assertTrue(d.g.back()); d.rest()
        assertEquals(1, linesOf(d.shelf.now.map).count { it.label == "스승" }); assertFalse(d.g.canUndo)
        // 앱을 벗어나며 적힌 것도 그만두면 물린다.
        d.g.startRename(id); d.g.kept.label = "선배"; d.g.flush(); assertEquals("선배", d.shelf.now.relations!!["p0"]!!.single().label); d.flow()
        d.g.back(); d.rest(); assertEquals("스승", d.shelf.now.relations!!["p0"]!!.single().label)
        // 끝맺으면 적히고, 되돌리기에는 한 걸음만 남는다.
        d.g.startRename(id); d.g.kept.label = " 선"; d.g.flush(); d.flow(); d.g.kept.label = " 선배 "; d.g.tapEmpty(); d.rest()
        assertEquals("선배", d.line("선배").label); assertFalse(d.g.kept.renaming)
        d.g.revert(); d.rest(); assertEquals("스승", d.line("스승").label); assertFalse(d.g.canUndo)
    }

    @Test fun 쓰다_만_이름이_다른_선과_같아도_합쳐지지_않는다() {
        val d = Desk(); d.shelf.now = d.shelf.now.joined("n0", "n1", "은인", Way.Out); d.rest()
        val id = d.line("은인").id
        d.g.startRename(id); d.g.kept.label = "스승"; d.g.flush(); d.rest()
        assertTrue(d.g.kept.renaming); assertEquals(3, linesOf(d.shelf.now.map).size)
        d.g.back(); d.rest(); assertEquals("은인", d.line("은인").label)
    }

    @Test fun 고치던_선이_사라지면_입력란도_거둔다() {
        val d = Desk(); val l = d.line("스승"); d.g.startRename(l.id)
        d.shelf.now = d.shelf.now.cut(l); d.rest()
        assertFalse(d.g.kept.renaming); assertFalse(d.g.canBack)
    }

    @Test fun 서로인_선의_방향은_바뀌지_않는다() {
        val d = Desk(); val was = d.shelf.now
        d.g.flip(d.line("동료").id); assertEquals(was, d.shelf.now)
        d.g.flip(d.line("스승").id); assertEquals("n1", d.line("스승").from)
    }

    @Test fun 끊은_선은_바로_사라지고_되돌리면_바로_돌아온다() {
        val d = Desk(); val id = d.line("스승").id; val bend = d.state.line(id)!!.route.bend
        d.g.askCut(id); d.yes(); d.flow(); assertNull(d.state.line(id))
        d.undo(); d.flow(); assertEquals(bend, d.state.line(id)!!.bend)
    }

    @Test fun 자동_정렬과_되돌리기는_카드를_바로_옮겨_놓는다() {
        val d = Desk(); val n = d.state.nodes.getValue("n4"); val was = d.shelf.now
        d.shelf.now = was.moved(mapOf("n4" to (500f to 300f))); d.flow()
        near(n.x, 500f); near(n.y, 300f); assertTrue(d.state.lines.all { it.bend == it.route.bend })
        d.shelf.now = was; d.flow(); near(n.x, 800f); near(n.y, 0f)
    }

    @Test fun 막힌_동안_누른_되돌리기는_잃지_않는다() {
        val d = Desk(); val id = d.line("스승").id
        d.g.askCut(id); d.yes(); d.shelf.shut = true; d.undo(); assertTrue(d.g.canUndo)
        d.shelf.shut = false; d.g.revert(); assertEquals("스승", d.line("스승").label)
    }

    @Test fun 리스트의_줄을_누르면_앞_카드를_가운데에_놓고_고르며_그_선이_밝다() {
        val d = Desk(); val id = d.line("스승").id
        d.g.showList(true); d.g.showLine(id); d.rest()
        assertFalse(d.g.kept.list); assertEquals("n0", d.g.kept.picked); assertEquals(id, d.state.hot); near(d.state.view.mark.x, 0f)
        // 뒤로 한 번이면 리스트로, 거기서 한 번 더면 판으로.
        assertTrue(d.g.back()); assertTrue(d.g.kept.list); assertNull(d.g.kept.picked); assertNull(d.g.kept.lit)
        assertTrue(d.g.back()); assertFalse(d.g.kept.list); assertFalse(d.g.canBack)
    }

    @Test fun 리스트에서_와서_판을_만지면_뒤로는_고름만_놓는다() {
        val d = Desk(); d.g.showList(true); d.g.showListed("n4"); d.rest(); d.g.panned()
        d.g.back(); assertFalse(d.g.kept.list); assertNull(d.g.kept.picked)
        d.g.showList(true); d.g.showListed("n4"); d.g.tapCard("n2"); d.g.back(); assertFalse(d.g.kept.list)
    }

    @Test fun 하던_일은_앱이_되살아나도_이어지고_예전에_남긴_것도_읽는다() {
        val k = Kept(picked = "n0", line = "e0", label = "선", renaming = true, draft = "글", old = "스승", listed = true)
        val saved = with(Kept.Keep) { androidx.compose.runtime.saveable.SaverScope { true }.save(k) }!!
        val back = assertNotNull(Kept.Keep.restore(saved))
        assertEquals(listOf("n0", "e0", "선", "스승", "글"), listOf(back.picked, back.line, back.label, back.old, back.draft.text)); assertTrue(back.renaming && back.listed)
        val short = assertNotNull(Kept.Keep.restore((saved as List<*>).take(11)))
        assertEquals("", short.old); assertFalse(short.listed)
    }

    @Test fun 저장되지_않으면_미리_그은_선도_카드도_제자리로() {
        val d = Desk(); val s = d.state; d.g.tapCard("n0"); d.rest()
        d.shelf.shut = true
        s.tie.grab(d.dot(1)); s.tie.follow(d.at(600f, 40f)); d.g.linked("n3"); d.g.join(); d.rest()
        assertNull(s.tie.pending); assertFalse(d.g.linking); assertEquals(2, s.lines.size)
        d.g.lifted("n4"); s.lift(s.nodes.getValue("n4"), d.at(800f)); s.dragTo(d.at(800f, 150f)); val (id, x, y) = s.drop()!!; d.g.dropped(id, x, y); d.rest()
        near(s.nodes.getValue("n4").y, 0f)
    }

    @Test fun 고른_선이나_카드가_되돌리기로_사라지면_뒤로가_헛돌지_않는다() {
        val d = Desk(); d.g.tapCard("n0"); d.rest(); d.g.startLink(); d.g.tapCard("n3"); d.g.join(); d.rest()
        val id = linesOf(d.shelf.now.map).first { it.joins0("n0", "n3") }.id
        d.g.tapLine(id); assertTrue(d.g.canBack); d.g.revert(); d.rest()
        assertNull(d.g.kept.line); assertNull(d.g.kept.lit); assertFalse(d.g.canBack)
        d.g.tapCard("n4"); d.shelf.now = d.shelf.now.without("n4"); d.rest(); assertFalse(d.g.canBack)
    }
    private fun Line.joins0(p: String, q: String) = a == p && b == q

    @Test fun 리스트에서도_이름을_바꾸고_끊을_수_있다() {
        val d = Desk(); val id = d.line("동료").id
        d.g.showList(true); d.g.renameListed(id); assertFalse(d.g.kept.list); assertTrue(d.g.kept.renaming); assertEquals(id, d.g.kept.line); near(d.state.view.mark.x, 300f)
        d.g.kept.label = "형제"; d.g.endRename(); d.rest(); assertEquals(id, d.line("형제").id)
        d.g.showList(true); d.g.askCut(id); d.yes(); d.rest(); assertTrue(d.g.kept.list); assertEquals(1, d.state.lines.size)
        d.undo(); d.rest(); assertEquals(2, d.state.lines.size)
        d.g.canEdit = false; d.g.renameListed(id); assertFalse(d.g.kept.renaming)
    }

    private fun text(d: Desk, id: String) = d.shelf.now.map.node(id)?.text
    private fun elsewhere(d: Desk, change: (Board) -> Board) { d.shelf.now = change(d.shelf.now); d.rest() }
    /** 글 카드 하나를 적고, 다시 편집을 연다. */
    private fun card(d: Desk): String {
        d.g.addText(0f, 300f); val id = d.g.kept.writing!!; d.rest()
        d.g.write(TextFieldValue("처음")); d.g.endText(); d.rest(); d.g.editText(id)
        return id
    }

    @Test fun 쓰던_글은_다른_곳에서_고친_글을_덮지_않고_옆에_남는다() {
        val d = Desk(); val id = card(d)
        // 제가 거듭 적는 것은 다른 곳의 것이 아니다.
        d.g.write(TextFieldValue("처음 하나")); d.g.flush(); d.g.write(TextFieldValue("처음 둘")); d.g.flush(); d.rest()
        assertEquals("처음 둘", text(d, id)); assertEquals(id, d.g.kept.writing); val count = d.shelf.now.map.canvas.nodes.size
        elsewhere(d) { it.written(id, "웹의 글") }
        d.g.write(TextFieldValue("휴대폰의 글")); d.g.flush(); d.rest()
        val new = d.g.kept.writing!!
        assertEquals("웹의 글", text(d, id)); assertEquals("휴대폰의 글", text(d, new)); assertEquals(count + 1, d.shelf.now.map.canvas.nodes.size)
        // 이어 쓰면 새 카드에만, 한 장만.
        d.g.write(TextFieldValue("휴대폰의 글 끝")); d.g.endText()
        assertEquals("웹의 글", text(d, id)); assertEquals("휴대폰의 글 끝", text(d, new)); assertEquals(count + 1, d.shelf.now.map.canvas.nodes.size)
    }

    @Test fun 고치지_않은_편집은_다른_곳의_글을_따른다() {
        val d = Desk(); val id = card(d); val count = d.shelf.now.map.canvas.nodes.size
        elsewhere(d) { it.written(id, "웹의 글") }; d.g.endText()
        assertEquals("웹의 글", text(d, id)); assertEquals(count, d.shelf.now.map.canvas.nodes.size)
    }

    @Test fun 쓰는_사이_카드가_지워져도_쓰던_글은_남는다() {
        val d = Desk(); val id = card(d)
        d.g.write(TextFieldValue("아직 저장 안 된 글")); elsewhere(d) { it.without(id) }; d.g.endText()
        assertNull(text(d, id)); assertEquals(1, d.shelf.now.map.canvas.nodes.count { it.text == "아직 저장 안 된 글" })
    }

    @Test fun `화살표로 잇달아 옮긴 것은 한 걸음으로 되돌아간다`() {
        val d = Desk(); val was = d.shelf.now
        repeat(5) { d.g.nudge("n0", 16f, 0f); d.rest(4) }
        d.g.nudge("n1", 0f, 16f); d.rest(4)
        d.g.revert(); d.rest(); assertTrue(d.g.canUndo)
        d.g.revert(); d.rest(); assertFalse(d.g.canUndo)
        assertEquals(was.map.canvas.nodes, d.shelf.now.map.canvas.nodes)
    }

    @Test fun `쉬었다 옮기거나 사이에 다른 일을 하면 따로 되돌아간다`() {
        val shelf = Desk().shelf; val desk = GraphDesk(shelf)
        fun go(at: Long) = desk.nudge("n0", at) { b -> b.moved(mapOf("n0" to (at.toFloat() to 0f))) }
        val a = go(100); val b = go(200); assertTrue(b !== a)
        go(5_000); desk.undo(); assertTrue(desk.canUndo); desk.undo(); assertFalse(desk.canUndo)
        go(6_000); desk.edit { it.moved(mapOf("n1" to (900f to 0f))) }; go(6_100)
        repeat(3) { assertTrue(desk.canUndo); desk.undo() }
        assertFalse(desk.canUndo)
    }

    @Test fun `여럿을 놓으면 알림에서 한 번에 물린다`() {
        val d = Desk(); val was = d.shelf.now.map.canvas.nodes
        d.g.put(List(3) { Item.Text("글$it") }); d.rest()
        assertEquals(was.size + 3, d.shelf.now.map.canvas.nodes.size)
        assertEquals("카드 3개 추가됨", d.told.last())
        d.undo(); assertEquals(was, d.shelf.now.map.canvas.nodes)
    }
}
