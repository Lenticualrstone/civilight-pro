package app.civilight.pro.feature.wiki.impl

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import app.civilight.pro.core.designsystem.CvColors
import app.civilight.pro.core.model.WikiPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextTest {
    private val pages = listOf(WikiPage("a", "term", "유리등"))
    private fun view(text: String, shown: Set<Int>? = emptySet()) =
        richView(text, RichCtx(pages.associate { it.id to it.title }, mapOf("7" to 1, "8" to 2), COLORS) { t -> pages.firstOrNull { it.title == t } }, shown)

    @Test fun `링크는 이름으로, 각주는 글 순서의 번호로 보인다`() {
        val v = view("**[[page:a]]**을 [[유리등|등]]으로[^7] [[page:x]]")
        assertEquals("유리등을 등으로1 (삭제된 페이지)", v.text.text)
        assertEquals(listOf("a", "a", "7"), v.spots.map { s -> when (s) { is Spot.Page -> s.id; is Spot.Note -> s.id; is Spot.Spoiler -> "가림" } })
        assertEquals("a", (v.spotAt(1) as Spot.Page).id)
        assertEquals(null, v.spotAt(3))
    }

    @Test fun `스포일러는 누르기 전에는 가리고 고치는 중에는 보인다`() {
        assertTrue(view("주인은 ||미르||").spots.single() is Spot.Spoiler)
        assertTrue(view("주인은 ||미르||", setOf(0)).spots.isEmpty())
        assertTrue(view("주인은 ||미르||", null).spots.isEmpty())
        // 둘째만 보이게 해도 첫째는 가려져 있다.
        assertEquals(0, (view("||가|| ||나||", setOf(1)).spots.single() as Spot.Spoiler).no)
    }

    @Test fun `커서 자리는 원문과 보이는 글 사이를 벗어나지 않는다`() {
        for (src in listOf("", "가", "**가**", "앞 [[page:a]] 뒤[^7]", "||**가** [[page:a|등]]||", "~~가~~*나*", "가[^7][^8]나")) {
            val v = view(src)
            val shown = v.text.length
            var before = 0
            for (o in 0..src.length) v.mapping.originalToTransformed(o).let { assertTrue("$src $o", it in 0..shown && it >= before); before = it }
            before = 0
            for (t in 0..shown) v.mapping.transformedToOriginal(t).let { assertTrue("$src $t", it in 0..src.length && it >= before); before = it }
            assertEquals(shown, v.mapping.originalToTransformed(src.length))
        }
    }

    @Test fun `나란한 각주는 쉼표로 가르고 쉼표는 뒤 번호의 것이다`() {
        val v = view("목소리[^7][^8]에 [^7]")
        assertEquals("목소리1,2에 1", v.text.text)
        val notes = v.spots.map { it as Spot.Note }
        assertEquals(listOf(3..3, 4..5, 8..8), notes.map { it.range })
        assertEquals(listOf(3..3, 5..5, 8..8), notes.map { it.digits })
        assertEquals(listOf(0, 0, 1), notes.map { it.nth })
        // 저장하는 글에는 쉼표가 없다: 두 번호 사이의 커서는 원문의 두 덩어리 사이.
        assertEquals(7, v.mapping.transformedToOriginal(4))
        // 서식 기호가 사이에 숨어 있어도 보이기는 나란하다.
        assertEquals("가1,2", view("**가[^7]**[^8]").text.text)
    }

    @Test fun `읽어 주기에는 가린 글을 읽지 않고 번호를 각주라고 읽는다`() {
        assertEquals("주인은 가린 글 이다 각주 1", view("주인은 ||미르 [[page:a]]||이다[^7]").spoken)
        assertEquals("주인은 미르이다", view("주인은 ||미르||이다", setOf(0)).spoken)
    }

    private fun box(l: Int, line: Int, r: Int) = Rect(l.toFloat(), line * 28f, r.toFloat(), line * 28f + 28f)

    @Test fun `번호는 좌우로만 넓고 옆 줄의 글자를 빼앗지 않는다`() {
        val one = Spot.Note(0..0, "1"); val two = Spot.Note(1..2, "2")
        val all = listOf(SpotBox(one, listOf(box(100, 1, 108))), SpotBox(two, listOf(box(108, 1, 119))))
        fun at(x: Float, y: Float, side: Float = 12f) = pickSpot(all, Offset(x, y), side, 2f)
        // 윗줄 · 아랫줄은 커서.
        assertEquals(null, at(104f, 20f)); assertEquals(null, at(104f, 60f))
        // 번호가 든 줄이면 어느 높이든 그 번호, 나란한 둘은 각각.
        assertEquals(one, at(104f, 30f)); assertEquals(one, at(104f, 54f)); assertEquals(two, at(112f, 40f))
        assertEquals(one, at(90f, 40f)); assertEquals(two, at(130f, 40f)); assertEquals(null, at(86f, 40f))
        // 커서가 그 블록에 있으면 좁다.
        assertEquals(null, at(90f, 40f, side = 4f)); assertEquals(one, at(97f, 40f, side = 4f))
    }

    @Test fun `겹치면 누른 점에서 가까운 것`() {
        val link = Spot.Page(0..3, "a"); val note = Spot.Note(4..4, "1")
        val all = listOf(SpotBox(note, listOf(box(60, 0, 68))), SpotBox(link, listOf(box(0, 0, 58), box(0, 1, 20))))
        assertEquals(link, pickSpot(all, Offset(56f, 10f), 12f, 2f))
        assertEquals(note, pickSpot(all, Offset(62f, 10f), 12f, 2f))
        assertEquals(link, pickSpot(all, Offset(10f, 40f), 12f, 2f))
        assertEquals(note, pickSpot(all, Offset(75f, 10f), 12f, 2f))
    }

    private companion object {
        val W = Color.White; val K = Color.Black
        val COLORS = CvColors(bg = W, side = W, fill = W, press = W, sel = W, pick = W, sheet = W, menu = W, line = W, edge = W, on = K, sub = K, inv = W, accent = K, link = K, gold = K, danger = K, tones = emptyList(), scrim = K, dark = false)
    }
}
