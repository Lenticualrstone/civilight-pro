package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import kotlinx.coroutines.withTimeout
import app.civilight.pro.core.check.runBlocking
import kotlinx.coroutines.flow.first
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.FrostLevel
import app.civilight.pro.core.model.Terminology
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertTrue

/** 설정 파일이 깨져도 숨긴 프로젝트가 드러나지 않는다. */
class SettingsFileTest {
    private val device = Device()
    private val main = device.file("settings.json")
    private val bak = device.file("settings.json.bak")

    private val settings050 =
        """{"themeId":"mono-ink","darkMode":"Dark","appIcon":"nib-flame-mono","lastProjectId":"prj_a","hiddenProjects":["prj_h"],""" +
            """"terminology":"Detective","voiceTone":"Assistant","backdrop":"dim","frostLevel":"medium","linkWidth":"normal","bigEffects":true,""" +
            """"effectQuality":"high","stageFps":60,"transitionFps":120,"autoScale":true,"clearGlass":false,"tiltFollow":true,"homeLayout":"full",""" +
            """"homeView":"frame","homeOrder":["prj_b"],"colorPickerMode":"bars"}"""

    private fun open() = SettingsRepository(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default)).also { device.idle() }
    private val SettingsRepository.now: AppSettings get() = settings.value

    @Test
    fun freshInstall() {
        val s = open()
        assertEquals(AppSettings.fresh(), s.now)
        assertFalse(s.settingsLost)
        assertFalse(main.exists(), "바꾼 것이 없으면 쓰지 않는다")
    }

    @Test
    fun upgradeFrom050WritesOnce() {
        main.writeText(settings050)
        val s = open()
        assertEquals(Terminology.Standard to "book", s.now.terminology to s.now.appIcon)
        assertEquals(listOf("prj_h"), s.now.hiddenProjects)
        assertEquals("mono-ink" to DarkMode.Dark, s.now.themeId to s.now.darkMode)
        assertEquals(settings050, bak.readText())
        assertTrue("\"design\":6" in main.readText())
        s.setTerminology(Terminology.Detective)
        device.idle()
        assertEquals(Terminology.Detective, open().now.terminology)
    }

    @Test
    fun truncatedFileFallsBackToPrevious() {
        main.writeText(settings050)
        open().apply { setDarkMode(DarkMode.Light); setTheme("lilac-raven") }
        device.idle()
        main.writeText(main.readText().dropLast(30))
        val s = open()
        assertFalse(s.settingsLost)
        assertEquals(DarkMode.Light, s.now.darkMode)
        assertEquals("mono-ink", s.now.themeId, "한 걸음 앞의 것")
        assertEquals(listOf("prj_h"), s.now.hiddenProjects)
        // 되살린 것을 바로 성한 파일로 써 둔다.
        assertEquals(s.now, open().now)
    }

    /** 마지막 바꿈이 「숨기기」였을 때 파일이 깨져도 그 프로젝트가 드러나지 않는다. */
    @Test
    fun hidingSurvivesLossOfMainFile() {
        main.writeText(settings050)
        open().setHidden("prj_x", true)
        device.idle()
        main.writeText("")
        assertEquals(listOf("prj_h", "prj_x"), open().now.hiddenProjects)
    }

    @Test
    fun bothBrokenHidesEverything() {
        device.write("projects/prj_a/project.json", "{}")
        device.write("projects/prj_b/project.json", "{}")
        main.writeText("{\"themeId\":\"mono")
        bak.writeText("\u0000\u0000")
        val s = open()
        assertTrue(s.settingsLost)
        assertEquals(listOf("prj_a", "prj_b"), s.now.hiddenProjects)
        assertEquals(6, s.now.design)
        assertEquals("{\"themeId\":\"mono", main.readText(), "사용자가 바꿀 때까지 원본을 덮지 않는다")
        // 하나를 다시 보이게 하면 그때 저장되고, 깨진 원본은 따로 남는다.
        s.setHidden("prj_a", false)
        device.idle()
        assertEquals("{\"themeId\":\"mono", device.file("settings.json.unread").readText())
        val again = open()
        assertFalse(again.settingsLost)
        assertEquals(listOf("prj_b"), again.now.hiddenProjects)
    }

    @Test
    fun brokenHiddenListAloneUsesPreviousThenLocks() {
        device.write("projects/prj_a/project.json", "{}")
        val bad = settings050.replace("[\"prj_h\"]", "\"prj_h\"")
        main.writeText(bad)
        bak.writeText(settings050)
        open().let { assertFalse(it.settingsLost); assertEquals(listOf("prj_h"), it.now.hiddenProjects) }
        main.writeText(bad)
        bak.delete()
        open().let {
            assertTrue(it.settingsLost)
            assertEquals(listOf("prj_a"), it.now.hiddenProjects)
            assertEquals("mono-ink", it.now.themeId)
            assertEquals(null, it.now.lastProjectId, "숨긴 것으로 친 프로젝트가 「이어 쓰기」로 드러나지 않게")
        }
    }

    @Test
    fun unknownValueKeepsOthers() {
        main.writeText(settings050.replace("\"medium\"", "\"glacier\""))
        val s = open()
        assertEquals(FrostLevel.Medium, s.now.frostLevel)
        assertEquals("mono-ink", s.now.themeId)
        assertFalse(s.settingsLost)
    }

    /** 모두 숨긴 채로 다른 설정만 바꾸고 껐다 켜도, 숨김을 잃었다는 것을 계속 안다. */
    @Test
    fun lossIsRememberedUntilSomethingIsShown() {
        device.write("projects/prj_a/project.json", "{}")
        device.write("projects/prj_b/project.json", "{}")
        main.writeText("{\"themeId\":\"mono")
        open().setDarkMode(DarkMode.Dark)
        device.idle()
        val again = open()
        assertEquals(listOf("prj_a", "prj_b"), again.now.hiddenProjects)
        assertTrue(again.settingsLost, "서재가 텅 빈 까닭을 다시 알릴 수 있게")
        again.setHidden("prj_a", false)
        device.idle()
        assertFalse(open().settingsLost)
    }

    /** 영구 삭제로 숨긴 목록이 줄어든 것은 다시 보이게 한 것이 아니다. 남은 것이 없으면 알릴 것도 없다. */
    @Test
    fun purgingDoesNotForgetTheLoss() {
        device.write("projects/prj_a/project.json", "{}")
        device.write("projects/prj_b/project.json", "{}")
        main.writeText("{\"themeId\":\"mono")
        open().forget("prj_a"); device.idle()
        assertEquals(listOf("prj_b"), open().let { assertTrue(it.settingsLost); it.now.hiddenProjects })
        open().forget("prj_b"); device.idle()
        assertFalse(open().settingsLost)
    }

    /** 적지 못한 설정은 알리고, 적힐 때까지 다시 해 보며, 늘 마지막 값을 적는다. */
    @Test
    fun failedSaveIsToldAndRetried() {
        val s = open()
        assertFalse(s.saveFailed.value)
        device.write(".settings.json.new.tmp/막음", "")
        s.setHidden("prj_a", true); s.setThemeTwice(); device.idle()
        assertTrue(s.saveFailed.value)
        assertEquals(listOf("prj_a"), s.now.hiddenProjects, "화면 값은 바뀐 대로")
        device.file(".settings.json.new.tmp").deleteRecursively()
        s.retrySave(); device.idle()
        assertFalse(s.saveFailed.value)
        assertEquals(s.now, open().now)

        // 부르지 않아도 저절로.
        val auto = SettingsRepository(device.files, CoroutineScope(SupervisorJob() + Dispatchers.Default), retryAfter = 20)
        device.write(".settings.json.new.tmp/막음", "")
        auto.setHidden("prj_b", true); device.idle()
        assertTrue(auto.saveFailed.value)
        device.file(".settings.json.new.tmp").deleteRecursively()
        runBlocking { withTimeout(20_000) { auto.saveFailed.first { !it } } }
        assertEquals(listOf("prj_a", "prj_b"), open().now.hiddenProjects)
    }

    private fun SettingsRepository.setThemeTwice() { setTheme("lilac-raven"); setTheme("mono-ink") }
}
