package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.plugin.ThemeParser
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SettingsTest {
    private fun theme(name: String): ThemeTokens = ThemeParser.parse(File("../../../core/data/src/main/assets/themes/$name.theme.json").readText(), builtin = true)

    @Test fun `앱에 든 테마에는 흐린 글자가 없다`() {
        for (n in listOf("lilac-raven", "mono-ink", "civilight-navy")) assertEquals(emptyList(), dimTexts(theme(n)).map { "$n ${it.name} ${it.shown}" })
    }

    @Test fun `흐린 글자는 이름마다 한 번 · 더 흐린 쪽으로`() {
        val t = theme("lilac-raven")
        val dim = t.copy(light = t.light.copy(onSurfaceVariant = 0xFFAAAAAA, link = 0xFF6FA8DC), dark = t.dark.copy(link = 0xFF101050))
        val list = dimTexts(dim)
        assertEquals(listOf("보조 글자", "페이지 링크"), list.map { it.name })
        assertEquals("2.2", list[0].shown)
        assertTrue(list[1].ratio < 1.5f, "어두운 쪽이 더 흐리다: ${list[1].shown}")
    }

    @Test fun `테마의 색 셋은 서로 다르다`() {
        for (n in listOf("lilac-raven", "mono-ink", "civilight-navy")) assertEquals(3, dots(theme(n)).distinct().size, n)
    }

    @Test fun `글꼴 값마다 이름이 있다`() { ScriptFont.entries.forEach { assertTrue(fontName(it).isNotEmpty()) } }

    @Test fun `라이선스 전문이 모두 들어 있다`() {
        assertEquals(Licenses.size, Licenses.map { it.id }.distinct().size)
        for (t in Terms.entries) {
            val file = t.file ?: continue
            val raw = File("src/main/assets/licenses/$file").readText()
            val shown = unwrap(raw)
            // 줄바꿈과 들여쓰기만 다르다.
            val kept = raw.lines().filterNot { l -> l.isNotBlank() && l.trim().all { it == '-' } }.joinToString("")
            assertEquals(kept.filterNot { it.isWhitespace() }, shown.filterNot { it.isWhitespace() }, file)
            assertFalse(shown.contains("\n\n\n"), file)
        }
        // 전문이 없는 것은 약관으로 가는 길이 있다.
        Licenses.filter { it.terms.file == null }.forEach { assertTrue(it.links.isNotEmpty(), it.name) }
        assertNotNull(Licenses.firstOrNull { it.terms == Terms.Ofl })
    }

    /** 옮겨 온 코드의 출처가 주석에 있는데 목록에 없으면 알린다(반대로 지운 것은 사람이 목록에서 뺀다). */
    @Test fun `코드에 적힌 출처는 목록에도 있다`() {
        val marks = mapOf("Inigo Quilez" to "iq", "voice-glow" to "voice-glow", "Jetchat" to "jetchat", "jsoncanvas.org" to "jsoncanvas", "compose.material.icons" to "icons", "radix-ui/colors" to "radix")
        val root = File("../../..")
        val sources = listOf("core", "feature", "app").flatMap { d ->
            File(root, d).walkTopDown().onEnter { it.name != "build" && it.name != "test" && it.name != "androidTest" && it.name != "debug" }.filter { it.isFile && it.extension in setOf("kt", "json") }.toList()
        }.filterNot { it.path.contains("feature/settings") }.map { it.readText() }
        assertTrue(sources.size > 50, "소스를 찾지 못함")
        for ((mark, id) in marks) if (sources.any { mark in it }) assertNotNull(Licenses.firstOrNull { it.id == id }, "라이선스 목록에 더하기: $mark")
    }

    @Test fun `끊어 둔 줄은 이어지고 문단은 남는다`() {
        assertEquals("제목\n\n" + "가".repeat(50) + " 나머지\n\n* 하나\n* 둘", unwrap("  제목\n\n\n" + "가".repeat(50) + "\n   나머지\n\n   * 하나\n   * 둘\n----\n"))
    }
}
