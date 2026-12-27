package app.civilight.pro.core.model; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import kotlinx.serialization.json.Json
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

class ColorValuesTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    @Test
    fun parsesHexForms() {
        assertEquals(0xFF1F2A44L, ColorValues.parse("#1F2A44"))
        assertEquals(0xFF1F2A44L, ColorValues.parse(" 1f2a44 "))
        assertEquals(0xFFAABBCCL, ColorValues.parse("#abc"))
        assertEquals(0xFF1F2A44L, ColorValues.parse("rgb(31, 42, 68)"))
        assertNull(ColorValues.parse("#2E4A7G"))
        assertNull(ColorValues.parse("#12345"))
        assertNull(ColorValues.parse("#FF1F2A44"))
        assertNull(ColorValues.parse("rgb(300, 0, 0)"))
        assertEquals("#1F2A44", ColorValues.toHex(0xFF1F2A44L))
    }

    @Test
    fun hsvRoundTrip() {
        for (c in listOf(0xFF1F2A44L, 0xFFD99A3DL, 0xFF000000L, 0xFFFFFFFFL, 0xFF6B6B6BL, 0xFFFF0000L, 0xFF5B4A8CL)) {
            val h = ColorValues.toHsv(c)
            assertEquals(c, h.toArgb(), ColorValues.toHex(c))
        }
        assertEquals(0.35f, ColorValues.toHsv(ColorValues.clampValue(0xFF101010L, 0.35f)).value, 0.01f)
        assertEquals(0xFFD99A3DL, ColorValues.clampValue(0xFFD99A3DL, 0.35f))
    }

    /** 스포이트 둘레 5×5 평균: 그림 좌표, 가장자리는 안쪽 화소를 되풀이. */
    @Test
    fun averageAroundClampsEdges() {
        val w = 6; val h = 6
        val px = IntArray(w * h) { i -> if (i % w < 3) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        // 가운데(2,2): 열 0–4 → 검정 3칸 · 흰색 2칸 → 255 * 2 / 5 = 102
        assertEquals(ColorValues.rgb(102, 102, 102), ColorValues.averageAround(px, w, h, 2, 2))
        // 왼쪽 위 모서리: 열 -2..2 → 0,0,0,1,2 모두 검정
        assertEquals(0xFF000000L, ColorValues.averageAround(px, w, h, 0, 0))
        // 오른쪽 끝: 열 3..7 → 3,4,5,5,5 모두 흰색
        assertEquals(0xFFFFFFFFL, ColorValues.averageAround(px, w, h, 5, 5))
        // 한 화소만 다른 잡티는 평균에 묻힌다.
        val solid = IntArray(25) { 0xFF2E4A7A.toInt() }.also { it[12] = 0xFFFFFFFF.toInt() }
        val avg = ColorValues.averageAround(solid, 5, 5, 2, 2)
        assertTrue(ColorValues.contrast(avg, 0xFF2E4A7AL) < 1.3)
    }

    @Test
    fun swatchColorIsHexStringOnDisk() {
        val b = PageBlock("k1", PageBlock.Swatch, "주 색 · 항해복", title = "먹빛 남색", color = 0xFF1F2A44L)
        val text = json.encodeToString(PageBlock.serializer(), b)
        assertTrue("\"color\":\"#1F2A44\"" in text, text)
        assertEquals(b, json.decodeFromString(PageBlock.serializer(), text))
        // 색 없는 블록에는 color 키가 생기지 않는다.
        assertFalse("color" in json.encodeToString(PageBlock.serializer(), PageBlock("k2")))
        // 못 읽는 값은 「색 없음」(문서를 잃지 않음).
        for (bad in listOf("\"#XYZ\"", "123", "null", "{}", "\"1F2A44\"")) {
            val d = json.decodeFromString(PageBlock.serializer(), """{"id":"k3","type":"swatch","color":$bad,"text":"메모"}""")
            assertNull(d.color, bad)
            assertEquals("메모", d.text)
        }
    }

    @Test
    fun accentFollowsSwatchBlock() {
        val p = WikiPage(
            "pg_a", Category.Character, "하늬",
            blocks = listOf(PageBlock("k1", PageBlock.Swatch, color = 0xFF1F2A44L), PageBlock("k2", PageBlock.Paragraph, "글")),
            accent = "k1",
        )
        assertEquals(0xFF1F2A44L, p.accentColor)
        assertNull(p.copy(accent = "k2").accentColor)
        assertNull(p.copy(accent = "gone").accentColor)
        assertNull(p.copy(accent = null).accentColor)
    }

    @Test
    fun shownAccentOnlyForAccentKinds() {
        val p = WikiPage(
            "pg_a", Category.Character, "하늬",
            blocks = listOf(PageBlock("k1", PageBlock.Swatch, color = 0xFF1F2A44L)),
            accent = "k1",
        )
        for (k in listOf(Category.Character, Category.Nation, Category.Faction)) assertEquals(0xFF1F2A44L, p.copy(kind = k).shownAccent, k)
        for (k in listOf(Category.Place, Category.Term, Category.Event, Category.Note, "custom")) assertNull(p.copy(kind = k).shownAccent, k)
        // 블록이 지워지면 아무것도 보이지 않는다.
        assertNull(p.copy(blocks = emptyList()).shownAccent)
    }

    @Test
    fun homeOrderArrange() {
        val recent = mapOf("a" to 1L, "b" to 3L, "c" to 2L, "d" to 5L)
        assertEquals(listOf("c", "a", "d", "b"), HomeOrder.arrange(listOf("a", "b", "c", "d"), listOf("x", "c", "a"), { recent.getValue(it) }))
        assertEquals(listOf("d", "b", "c", "a"), HomeOrder.arrange(listOf("a", "b", "c", "d"), emptyList(), { recent.getValue(it) }))
    }
}
