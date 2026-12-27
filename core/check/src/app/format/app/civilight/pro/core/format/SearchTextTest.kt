package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertNull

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

    /** 한 글자가 다 될 때까지 결과가 사라졌다 나타나지 않는다: 두벌식으로 치는 차례 그대로. */
    @Test
    fun resultsStayWhileTyping() {
        fun stays(text: String, vararg typed: String) = typed.forEach { q -> assertEquals(true, hit(text, q) != null, "「$text」에서 「$q」") }
        stays("항구의 등불조합", "ㄷ", "드", "등", "등ㅂ", "등부", "등불", "등불ㅈ", "등불조", "등불좋", "등불조하", "등불조합", "등불 조ㅎ")
        stays("값진 것", "ㄱ", "가", "갑", "값", "값ㅈ", "값지", "값진")
        stays("값 하나", "갑", "값", "값 ㅎ", "값 하")
        stays("닭과 의자", "ㄷ", "다", "달", "닭", "닭ㄱ", "닭고", "닭과", "닭과 으", "닭과 의")
        stays("달걀", "달", "닭", "달갸", "달걀")
        stays("읽기", "이", "일", "읽", "읽ㄱ", "읽기")
        stays("왜가리", "ㅇ", "오", "왜", "왜ㄱ", "왜가", "왝")
        stays("Lamp Guild", "l", "La", "lam", "lamp", "lamp g", "LAMPGU")
        assertEquals("등불", hit("항구의 등불조합", "등부"))
        assertEquals("조합", hit("등불 조합", "좋"))
        assertEquals("등 불", hit("등 불", "등ㅂ"))
        // 앞 글자는 그대로여야 하고, 다른 글자는 맞지 않는다.
        for (q in listOf("드불", "등비", "등분", "둥", "등불존", "ㅂㅂ")) assertNull(hit("항구의 등불조합", q), q)
        // 한글이 아니면 지금 그대로.
        assertNull(hit("Lamp", "lams")); assertNull(hit("3장", "4"))
        assertEquals(emptyList(), SearchText.ranges("", "등부"))
    }

    /** 그대로 맞은 것이 먼저다: 표시 · 순위 · 고르기 목록. */
    @Test
    fun wholeMatchComesFirst() {
        val text = "불부터 부"
        assertEquals(listOf("부", "부"), SearchText.ranges(text, "부").map { text.substring(it) })
        assertEquals(listOf("불", "불", "부"), SearchText.ranges("불과 불 부", "ㅂ").map { "불과 불 부".substring(it) })
        val key = SearchText.key("부")
        val ranks = listOf("부", "부두", "새 부두", "불", "불꽃", "등불", "등대").map { SearchText.rank(it, key) }
        assertEquals(listOf(0, 1, 2, 4, 5, 6, null), ranks)
        val all = listOf("등불" to "", "부두" to "", "안개" to "부표 너머", "불꽃" to "", "돌" to "")
        assertEquals(listOf("부두", "안개", "등불", "불꽃"), SearchText.pick(all, "부", { it.first }, { it.second }).map { it.first })
        assertEquals(all, SearchText.pick(all, "  ", { it.first }))
        assertEquals(emptyList(), SearchText.pick(all, "없음", { it.first }, { null }))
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
