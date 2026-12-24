package app.civilight.pro.core.format

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchTextTest {
    private fun hit(text: String, query: String) = SearchText.find(text, SearchText.key(query))?.let { text.substring(it) }

    @Test
    fun spacingAndCaseDoNotMatter() {
        assertEquals("등불조합", hit("항구의 등불조합", "등불 조합"))
        assertEquals("등불 조합", hit("항구의 등불 조합", "등불조합"))
        assertEquals("등불\n조합", hit("등불\n조합", " 등 불 조 합 "))
        assertEquals("Lamp Guild", hit("The Lamp Guild", "lampGUILD"))
        assertEquals("ÉCOLE", hit("ÉCOLE", "école"))
        assertNull(hit("등대조합", "등불조합"))
        assertNull(hit("등불 조", "등불조합"))
        assertNull(hit("아무 글", "  "))
        // 앞에서 어긋난 자리의 글자부터 다시 본다.
        assertEquals("가가나", hit("가가가나", "가가나"))
    }

    @Test
    fun rangesPointAtOriginalText() {
        val text = "등불은 등 불이고 등불이다"
        assertEquals(listOf("등불", "등 불", "등불"), SearchText.ranges(text, "등불").map { text.substring(it) })
        assertEquals(listOf(0..1, 2..3), SearchText.ranges("하하하하하", "하하"))
        assertEquals(emptyList(), SearchText.ranges(text, ""))
        assertEquals(emptyList(), SearchText.ranges("", "등불"))
    }

    @Test
    fun titlesRankExactThenHeadThenInside() {
        val key = SearchText.key("등불 조합")
        assertEquals(listOf(SearchText.EXACT, SearchText.EXACT, SearchText.HEAD, SearchText.INSIDE, null), listOf("등불조합", " 등불 조합 ", "등불조합의 배", "옛 등불조합", "등대").map { SearchText.rank(it, key) })
    }

    @Test
    fun snippetKeepsMatchAndMarksCuts() {
        val text = "가".repeat(30) + " 등불\n\n조합 " + "나".repeat(90)
        val s = SearchText.snippet(text, SearchText.find(text, "등불조합")!!)
        assertEquals("…" + "가".repeat(11) + " 등불 조합 " + "나".repeat(59) + "…", s)
        assertEquals("짧은 글", SearchText.snippet("짧은 글", 0..0))
        // 그림 글자를 반으로 자르지 않는다.
        val moon = "\uD83C\uDF19"
        val cut = SearchText.snippet(moon.repeat(20) + "등" + moon.repeat(50), 40..40, before = 3, after = 3)
        assertEquals("…" + moon.repeat(2) + "등" + moon.repeat(2) + "…", cut)
    }

    @Test
    fun chapterNumberComesFromOrder() {
        assertEquals(listOf("첫 번째 등", "", "", "이름만", "3장짜리 편지", "5·18"), listOf("1장 · 첫 번째 등", "2장", " 제 3장: ", "이름만", "3장짜리 편지", "5·18").map(ChapterName::bare))
        assertEquals(listOf("2장 · 첫 번째 등", "4장", "1장 · 이름만"), listOf(ChapterName.label(1, "1장 · 첫 번째 등"), ChapterName.label(3, "2장"), ChapterName.label(0, "이름만")))
    }

    @Test
    fun plainWithoutMarksIsTheSameText() {
        assertEquals("그냥 글 [대괄호] 하나", WikiText.plain("그냥 글 [대괄호] 하나"))
        val text = "그냥 글"
        assertEquals(true, WikiText.plain(text) === text)
        assertEquals("굵은 무진 끝", WikiText.plain("**굵은** [[page:pg_m]] 끝[^1]") { if (it == "pg_m") "무진" else null })
    }
}
