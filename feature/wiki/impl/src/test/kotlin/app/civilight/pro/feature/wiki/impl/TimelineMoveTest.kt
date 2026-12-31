package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimelineMoveTest {
    private fun event(id: String, year: Int?, aff: String? = null, order: Int? = null, approx: Boolean = false, text: String = "") =
        WikiPage(id, Category.Event, id, affiliation = aff, time = EventTime(year, approx, text), order = order)

    /** 페이지를 들고 있는 작은 저장소. */
    private class Shelf(list: List<WikiPage>, var open: Boolean = true) {
        val pages = LinkedHashMap(list.associateBy { it.id })
        fun write(p: WikiPage): Boolean { if (open) pages[p.id] = p; return open }
        val order get() = timelineOrder(pages.values.toList()).map { it.id }
        fun apply(c: List<EventChange>) = c.apply(pages::get, ::write)
        fun revert(c: List<EventChange>) = c.revert(pages::get, ::write)
    }

    // 시안 anim-Time의 자료.
    private val five = timelineOrder(listOf(event("대소등", 312), event("첫 등대선", 312), event("여름별 출항", 318, approx = true), event("등대선 충돌", 320), event("안개 목소리", null)))
    private fun drag(list: List<WikiPage>, id: String, to: String, part: Float = 0.5f): Pair<List<WikiPage>, Int?> {
        val next = moveTo(list, id, to) ?: list
        return next to yearAt(next, id, list.indexOfFirst { it.id == id }, part)
    }

    @Test fun `두 사건 사이에서는 높이를 따라 연도가 바뀐다`() {
        assertEquals(312, drag(five, "등대선 충돌", "여름별 출항", 0f).second)
        assertEquals(315, drag(five, "등대선 충돌", "여름별 출항", 0.5f).second)
        assertEquals(318, drag(five, "등대선 충돌", "여름별 출항", 1f).second)
        assertEquals(318, drag(five, "등대선 충돌", "여름별 출항", 7f).second)
    }

    @Test fun `집은 자리로 돌아오면 지금 연도 그대로`() {
        for (p in five.indices) assertEquals(five[p].time?.year, yearAt(five, five[p].id, p, 0.9f))
        assertNull(moveTo(five, "대소등", "대소등"))
    }

    @Test fun `같은 해 안에서는 순서만 바뀐다`() {
        assertEquals(312, drag(five, "대소등", "첫 등대선", 0.9f).second)
        assertEquals(312, drag(five, "첫 등대선", "대소등", 0.1f).second)
    }

    @Test fun `맨 위는 첫 사건의 해, 앞에 사건이 없다고 때 모름이 되지는 않는다`() {
        assertEquals(312, drag(five, "등대선 충돌", "대소등", 0f).second)
        assertEquals(312, drag(five, "안개 목소리", "대소등").second)
        assertEquals(-40, drag(listOf(event("가", -40), event("나", 5)), "나", "가").second)
    }

    @Test fun `때 모름 아래에 놓으면 때 모름, 때 모름이 없으면 맨 아래도 마지막 해`() {
        assertNull(drag(five, "대소등", "안개 목소리").second)
        assertEquals(320, drag(five.dropLast(1), "대소등", "등대선 충돌").second)
        assertEquals(320, drag(five, "대소등", "등대선 충돌", 0f).second)
    }

    @Test fun `모두 때 모름이면 순서만`() {
        val all = listOf(event("가", null), event("나", null), event("다", null))
        assertNull(drag(all, "다", "가").second); assertNull(drag(all, "가", "다").second)
        // 하나만 연도가 있어도 그 연도는 맨 위에 있는 동안 남는다.
        assertEquals(7, yearAt(listOf(event("라", 7), event("가", null)), "라", 1, 0.5f))
    }

    @Test fun `기원전과 아주 먼 해`() {
        assertEquals(-60, drag(listOf(event("가", -120), event("나", 0), event("다", 9)), "다", "나").second)
        assertEquals(0, drag(listOf(event("가", -999999), event("나", 999999), event("다", 1_000_000)), "다", "나").second)
    }

    @Test fun `제목이나 새 사건 줄까지 끌면 그쪽의 끝으로`() {
        assertEquals("등대선 충돌", moveTo(five, "등대선 충돌", TimelineTitle)!!.first().id)
        assertEquals("대소등", moveTo(five, "대소등", "new")!!.last().id)
        assertNull(moveTo(five, "대소등", TimelineTitle)); assertNull(moveTo(five, "없는 것", "대소등"))
    }

    @Test fun `저장한 뒤의 차례는 놓은 그대로이고 되돌리면 처음 그대로`() {
        val r = Random(11)
        repeat(3000) {
            val n = r.nextInt(1, 9)
            val tops = List(n) { event("t$it", if (r.nextInt(5) == 0) null else r.nextInt(310, 315), order = if (r.nextInt(3) == 0) r.nextInt(4) else null, approx = r.nextBoolean()) }
            val all = tops + List(r.nextInt(4)) { event("c$it", tops.random(r).time?.year.takeIf { r.nextInt(3) > 0 }, aff = tops.random(r).id) }
            val list = timelineOrder(all)
            val shelf = Shelf(all); val before = shelf.pages.toMap(); val was = shelf.order
            val me = list.random(r); val (next, y) = drag(list, me.id, list.random(r).id, r.nextFloat())
            val c = seatChanges(next, me.id, me.time.at(y))
            assertTrue(shelf.apply(c))
            assertEquals(next.map { it.id }, shelf.order)
            assertEquals(y, shelf.pages.getValue(me.id).time?.year)
            // 바뀐 것은 때와 순서뿐, 다른 사건의 때는 그대로.
            for ((id, p) in shelf.pages) { val o = before.getValue(id); assertEquals(o, p.copy(time = o.time, order = o.order)); if (id != me.id) assertEquals(o.time, p.time) }
            assertTrue(shelf.revert(c)); assertEquals(was, shelf.order); assertEquals(before, shelf.pages.toMap())
        }
    }

    @Test fun `경은 남고, 때 모름을 거쳐도 돌아온다`() {
        val gone = five[2].time.at(null)
        assertEquals("때 모름", yearText(gone?.year, gone?.approx == true, "때 모름"))
        val back = gone.at(320)
        assertEquals("320년경", yearText(back?.year, back?.approx == true, "때 모름"))
    }

    @Test fun `대신 보일 글은 지우지 않고 알린다`() {
        val p = event("가", 312, text = "제국력 312년 봄")
        assertEquals("제국력 312년 봄", p.time.at(320)?.text)
        assertEquals("연도 변경됨 · 312년 → 320년 · 대신 보일 글은 그대로", movedNotice(p, p.time.at(320), "때 모름"))
        assertEquals("순서 변경됨", movedNotice(p, p.time.at(312), "때 모름"))
        assertEquals("연도 변경됨 · ${yearText(five[0].time?.year, false, "")} → 때 모름", movedNotice(five[0], five[0].time.at(null), "때 모름"))
        assertEquals("때 변경됨", movedNotice(p, p.time?.copy(approx = true), "때 모름"))
    }

    @Test fun `상위 사건을 옮겨도 하위 사건은 제 해와 자리에 남는다`() {
        // 「나」가 빠지면 하위 둘은 이름 순서로 흩어질 수 있다 → 그때만 그 해의 순서도 적는다.
        val all = listOf(event("나", 312), event("하", 312, "나"), event("다", 312), event("라", 320))
        val list = timelineOrder(all); assertEquals(listOf("나", "하", "다", "라"), list.map { it.id })
        val shelf = Shelf(all); val (next, y) = drag(list, "나", "라", 1f)
        shelf.apply(seatChanges(next, "나", list[0].time.at(y)))
        assertEquals(listOf("하", "다", "라", "나"), shelf.order)
        assertEquals(312, shelf.pages["하"]?.time?.year); assertEquals("나", shelf.pages["하"]?.affiliation)
    }

    @Test fun `하위 사건만 다른 해로 옮겨도 소속은 그대로`() {
        val all = listOf(event("나", 312), event("하", 312, "나"), event("라", 320))
        val shelf = Shelf(all); val list = timelineOrder(all); val (next, y) = drag(list, "하", "라", 1f)
        shelf.apply(seatChanges(next, "하", list[1].time.at(y)))
        assertEquals(EventTime(320), shelf.pages["하"]?.time); assertEquals("나", shelf.pages["하"]?.affiliation)
        assertEquals("나", timelineRows(timelineOrder(shelf.pages.values.toList()), all, "때 모름").last().parent?.id)
    }

    @Test fun `연도 칸에 적어도 끌어 놓은 것과 같다`() {
        for ((id, y, spot) in listOf(Triple("등대선 충돌", 312, "여름별 출항"), Triple("대소등", 320, "등대선 충돌"), Triple("안개 목소리", 318, "등대선 충돌"), Triple("대소등", null, "안개 목소리"))) {
            val typed = Shelf(five).also { s -> s.apply(seatChanges(seatedAt(five, id, y), id, five.first { it.id == id }.time.at(y))) }
            val pulled = Shelf(five).also { s -> val (next, year) = drag(five, id, spot, 0f); assertEquals(y, year); s.apply(seatChanges(next, id, five.first { it.id == id }.time.at(year))) }
            assertEquals(pulled.order, typed.order, id); assertEquals(pulled.pages.toMap(), typed.pages.toMap())
        }
        assertEquals(five, seatedAt(five, "대소등", 312))
    }

    @Test fun `경이나 대신 보일 글만 고치면 이웃의 순서에는 손대지 않는다`() {
        val c = seatChanges(five, "대소등", EventTime(312, approx = true))
        assertEquals(listOf("대소등"), c.map { it.id }); assertNull(c.single().now.order)
        assertTrue(seatChanges(five, "대소등", five[0].time).isEmpty())
    }

    @Test fun `혼자인 해에는 순서를 적지 않아 새 하위 사건이 상위 바로 아래에 온다`() {
        val all = listOf(event("가", 312, order = 3), event("나", 320))
        val shelf = Shelf(all); shelf.apply(seatChanges(seatedAt(all, "가", 330), "가", all[0].time.at(330)))
        assertNull(shelf.pages["가"]?.order)
        shelf.write(event("거", 330)); shelf.write(event("하", 330, "가"))
        assertEquals(listOf("나", "가", "하", "거"), shelf.order)
    }

    @Test fun `되돌리기는 그 뒤에 고친 것을 덮지 않는다`() {
        val shelf = Shelf(five); val c = seatChanges(seatedAt(five, "대소등", 320), "대소등", five[0].time.at(320))
        shelf.apply(c)
        shelf.write(shelf.pages.getValue("대소등").copy(title = "고친 이름", time = EventTime(400)))
        assertTrue(shelf.revert(c))
        assertEquals("고친 이름", shelf.pages["대소등"]?.title); assertEquals(400, shelf.pages["대소등"]?.time?.year)
    }

    @Test fun `고칠 수 없으면 아무것도 바꾸지 않고 알려 준다`() {
        val shelf = Shelf(five, open = false); val c = seatChanges(seatedAt(five, "대소등", 320), "대소등", five[0].time.at(320))
        assertFalse(shelf.apply(c)); assertEquals(five.associateBy { it.id }, shelf.pages.toMap())
        // 그 사이 지운 사건은 건너뛴다.
        shelf.open = true; shelf.pages.remove("등대선 충돌"); assertTrue(shelf.apply(c))
    }

    @Test fun `위로 아래로는 같은 해 안에서만`() {
        assertEquals(listOf("첫 등대선", "대소등"), stepInYear(five, "대소등", 1)?.take(2)?.map { it.id })
        assertNull(stepInYear(five, "대소등", -1)); assertNull(stepInYear(five, "첫 등대선", 1)); assertNull(stepInYear(five, "없는 것", 1))
    }
}
