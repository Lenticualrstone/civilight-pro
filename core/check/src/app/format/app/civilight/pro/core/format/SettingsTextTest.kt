package app.civilight.pro.core.format; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.HomeView
import app.civilight.pro.core.model.LightColor
import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.model.VoiceTone
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNotNull
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

class SettingsTextTest {
    /** 0.5.0.0이 쓴 settings.json 그대로(encodeDefaults라 모든 칸이 적혀 있고, null인 lastProjectId만 빠질 수 있다). 손으로 적음. */
    private val settings050 =
        """{"themeId":"mono-ink","darkMode":"Dark","appIcon":"nib-flame-mono","lastProjectId":"prj_a","hiddenProjects":["prj_h","prj_i"],""" +
            """"terminology":"Detective","voiceTone":"Monologue","backdrop":"frost","frostLevel":"weak","linkWidth":"thick","bigEffects":false,""" +
            """"effectQuality":"medium","stageFps":30,"transitionFps":60,"autoScale":false,"clearGlass":true,"tiltFollow":false,"homeLayout":"stage",""" +
            """"homeView":"hourglass","homeOrder":["prj_b","prj_a"],"colorPickerMode":"board"}"""

    @Test
    fun migrates050Once() {
        val r = assertNotNull(SettingsText.read(settings050))
        assertTrue(r.whole && r.hiddenKnown)
        assertEquals(0, r.settings.design)
        val s = SettingsText.migrate(r.settings)
        assertEquals(6, s.design)
        assertEquals(Terminology.Standard, s.terminology)
        assertEquals("book", s.appIcon)
        // 나머지는 그대로
        assertEquals("mono-ink", s.themeId)
        assertEquals(DarkMode.Dark, s.darkMode)
        assertEquals(listOf("prj_h", "prj_i"), s.hiddenProjects)
        assertEquals(listOf("prj_b", "prj_a"), s.homeOrder)
        assertEquals("prj_a", s.lastProjectId)
        assertEquals(VoiceTone.Monologue, s.voiceTone)
        assertEquals(HomeView.Hourglass, s.homeView)
        // 새 칸의 처음 값
        assertEquals(ScriptFont.Default, s.scriptFont)
        assertEquals(LightColor.Book, s.light)
        assertFalse(s.webAddressSeen)
        assertTrue(s.sideChapters)
        assertFalse(s.sideWiki)

        // 옮긴 뒤 사용자가 탐정 용어 · 옛 아이콘을 다시 골랐으면 다시 옮기지 않는다.
        val chosen = s.copy(terminology = Terminology.DetectiveFull, appIcon = "nib-flame-mono")
        assertEquals(chosen, SettingsText.migrate(SettingsText.read(SettingsText.write(chosen))!!.settings))
    }

    @Test
    fun keepsChosenIcon() {
        val s = SettingsText.migrate(SettingsText.read(settings050.replace("nib-flame-mono", "flame2"))!!.settings)
        assertEquals("flame2", s.appIcon)
    }

    @Test
    fun freshInstallNeedsNoMigration() {
        val s = AppSettings.fresh()
        assertEquals(s, SettingsText.migrate(s))
        assertEquals(Terminology.Standard to "book", s.terminology to s.appIcon)
        assertEquals(6, s.design)
    }

    @Test
    fun oneUnknownValueDoesNotLoseTheRest() {
        val r = assertNotNull(SettingsText.read(settings050.replace("\"weak\"", "\"glacier\"").replace("\"stageFps\":30", "\"stageFps\":\"빠르게\"")))
        assertFalse(r.whole)
        assertTrue(r.hiddenKnown)
        assertEquals(AppSettings().frostLevel, r.settings.frostLevel)
        assertEquals(AppSettings().stageFps, r.settings.stageFps)
        assertEquals("mono-ink", r.settings.themeId)
        assertEquals(listOf("prj_h", "prj_i"), r.settings.hiddenProjects)
    }

    @Test
    fun damagedHiddenListIsReported() {
        val r = assertNotNull(SettingsText.read(settings050.replace("\"prj_i\"", "{\"id\":1}")))
        assertFalse(r.hiddenKnown)
        assertEquals(listOf("prj_h"), r.settings.hiddenProjects)
        assertFalse(SettingsText.read(settings050.replace("[\"prj_h\",\"prj_i\"]", "null"))!!.hiddenKnown)
    }

    @Test
    fun brokenTextIsNull() {
        assertNull(SettingsText.read(settings050.dropLast(20)))
        assertNull(SettingsText.read(""))
        assertNull(SettingsText.read("\u0000\u0000\u0000"))
        assertNull(SettingsText.read("[]"))
    }

    @Test
    fun newNamesAreStable() {
        val text = SettingsText.write(AppSettings.fresh().copy(scriptFont = ScriptFont.Serif, light = LightColor.Spectrum))
        for (k in listOf("\"scriptFont\":\"serif\"", "\"light\":\"spectrum\"", "\"design\":6", "\"webAddressSeen\":false", "\"sideChapters\":true", "\"sideWiki\":false")) assertTrue(k in text, k)
    }
}
