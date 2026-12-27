package app.civilight.pro.core.plugin; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith

class ThemeParserTest {
    private fun scheme(primary: String) = """
        {"primary":{"${'$'}value":"$primary"},"onPrimary":{"${'$'}value":"#ffffff"},
         "background":{"${'$'}value":"#f9f9f9"},"onBackground":{"${'$'}value":"#111111"},
         "surface":{"${'$'}value":"#ffffff"},"onSurface":{"${'$'}value":"#111111"},
         "onSurfaceVariant":{"${'$'}value":"#555555"},"outline":{"${'$'}value":"#888888"},
         "outlineVariant":{"${'$'}value":"#dddddd"},"inverseSurface":{"${'$'}value":"#111111"},
         "inverseOnSurface":{"${'$'}value":"#fafafa"}}
    """

    @Test
    fun parsesMinimalTheme() {
        val t = ThemeParser.parse("""
            {"plugin":{"id":"pro.example.theme.sea","type":"theme","name":{"ko":"바다","en":"Sea"}},
             "schemes":{"light":${scheme("#1C3A94")},"dark":${scheme("#9DB2FF")}},
             "shape":{"cornerMedium":{"${'$'}value":"12dp"}}}
        """)
        assertEquals("sea", t.id)
        assertEquals("바다", t.nameKo)
        assertEquals(0xFF1C3A94, t.light.primary)
        assertEquals(12f, t.shape.medium)
        // 빠진 역할은 비슷한 역할로 채움
        assertEquals(t.light.primary, t.light.tertiary)
    }

    @Test
    fun requiresDark() {
        assertFailsWith<ThemeParser.InvalidTheme> {
            ThemeParser.parse("""{"plugin":{"id":"a.b","type":"theme"},"schemes":{"light":${scheme("#000000")}}}""")
        }
    }

    @Test
    fun rejectsOtherPlugin() {
        assertFailsWith<ThemeParser.InvalidTheme> { ThemeParser.parse("""{"plugin":{"id":"a.b","type":"icon-pack"}}""") }
        assertFailsWith<ThemeParser.InvalidTheme> { ThemeParser.parse("not json") }
    }
}
