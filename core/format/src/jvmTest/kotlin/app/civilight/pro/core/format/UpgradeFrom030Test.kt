package app.civilight.pro.core.format

import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.BackdropMode
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ColorPickerMode
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.EffectQuality
import app.civilight.pro.core.model.FrameRates
import app.civilight.pro.core.model.FrostLevel
import app.civilight.pro.core.model.HomeLayout
import app.civilight.pro.core.model.HomeView
import app.civilight.pro.core.model.HourglassColors
import app.civilight.pro.core.model.HourglassPresets
import app.civilight.pro.core.model.LinkWidth
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.model.VoiceTone
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.3.0.0(형식 3)이 쓴 설정 · 프로젝트가 0.4.0.0 코드로 그대로 열리는지.
 * 자료는 0.3.0.0 커밋(e71e692)의 AppSettings · ProjectMeta · WikiPage 칸으로 손으로 적었다(그 앱이 쓰던 모양 그대로).
 */
class UpgradeFrom030Test {
    private fun tmp(): File = Files.createTempDirectory("up030").toFile()

    /** 0.3.0.0 settings.json — 새 칸이 하나도 없다. */
    private val settings030 =
        """{"themeId":"civilight-navy","darkMode":"Dark","appIcon":"ink-drop","lastProjectId":"prj_a",""" +
            """"hiddenProjects":["prj_h"],"terminology":"DetectiveFull","voiceTone":"Monologue"}"""

    @Test
    fun settingsKeepOldValuesAndGetNewDefaults() {
        // SettingsRepository는 읽기 실패를 처음 값으로 바꾸므로, 여기서는 같은 CvltJson으로 직접 읽어 옛 값이 살아남는지 본다.
        val s = CvltJson.decodeFromString(AppSettings.serializer(), settings030)
        assertEquals("civilight-navy", s.themeId)
        assertEquals(DarkMode.Dark, s.darkMode)
        assertEquals("ink-drop", s.appIcon)
        assertEquals("prj_a", s.lastProjectId)
        assertEquals(listOf("prj_h"), s.hiddenProjects)
        assertEquals(Terminology.DetectiveFull, s.terminology)
        assertEquals(VoiceTone.Monologue, s.voiceTone)
        // 새 칸 = 처음 값
        assertEquals(BackdropMode.Dim, s.backdrop)
        assertEquals(FrostLevel.Medium, s.frostLevel)
        assertEquals(LinkWidth.Normal, s.linkWidth)
        assertTrue(s.bigEffects)
        assertEquals(EffectQuality.High, s.effectQuality)
        assertEquals(60, s.stageFps)
        assertEquals(120, s.transitionFps)
        assertTrue(s.autoScale)
        assertEquals(false, s.clearGlass)
        assertTrue(s.tiltFollow)
        assertEquals(HomeLayout.FullScreen, s.homeLayout)
        assertEquals(HomeView.Frame, s.homeView)   // 0.4.0.4부터 처음 값 = 현상 액자
        assertEquals(emptyList(), s.homeOrder)
        assertEquals(ColorPickerMode.Bars, s.colorPickerMode)
    }

    @Test
    fun newSettingsRoundTripWithStableNames() {
        val s = AppSettings(backdrop = BackdropMode.Frost, frostLevel = FrostLevel.Weak, linkWidth = LinkWidth.Thick, bigEffects = false,
            effectQuality = EffectQuality.Low, stageFps = 30, transitionFps = 60, tiltFollow = false, homeLayout = HomeLayout.Stage, homeView = HomeView.Frame,
            homeOrder = listOf("prj_b", "prj_a"), colorPickerMode = ColorPickerMode.Board)
        val text = CvltJson.encodeToString(AppSettings.serializer(), s)
        for (k in listOf("\"frost\"", "\"weak\"", "\"thick\"", "\"low\"", "\"stage\"", "\"frame\"", "\"board\"", "\"stageFps\":30", "\"transitionFps\":60")) assertTrue(k in text, k)
        assertEquals(s, CvltJson.decodeFromString(AppSettings.serializer(), text))
    }

    /** 0.3.0.0이 푼 작업 폴더(project.json · 문서) — 새 칸 없이 읽히고 기본값을 얻는다. */
    private fun folder030(): ProjectFolder {
        val dir = tmp()
        File(dir, "project.json").writeText(
            """{"id":"prj_a","title":"유리등 항로","logline":"등대섬 이야기","createdAt":1,"updatedAt":2,"archived":false,""" +
                """"categories":[{"id":"character","name":"인물","icon":"person","builtin":true},{"id":"nation","name":"국가","icon":"flag","builtin":true},""" +
                """{"id":"faction","name":"세력","icon":"shield","builtin":true},{"id":"place","name":"장소","icon":"pin","builtin":true},""" +
                """{"id":"term","name":"용어","icon":"book","builtin":true},{"id":"event","name":"사건","icon":"event","builtin":true}],""" +
                """"lastChapterId":"ch_a","openedAt":3,"cover":{"image":"media/a.webp","shelf":"media/b.webp"},"favorite":true}""",
        )
        File(dir, "pages/character").mkdirs()
        File(dir, "pages/character/pg_a.json").writeText(
            """{"id":"pg_a","kind":"character","title":"하늬","subtitle":"항해사","tags":[],"affiliation":null,"infobox":[],"sections":[],""" +
                """"blocks":[{"id":"k1","type":"section","text":"개요","folded":false},{"id":"k2","type":"paragraph","text":"[[page:pg_b]]에서 자랐다."},""" +
                """{"id":"k3","type":"callout","kind":"memo","title":"설정 메모","text":"…","folded":true}],""" +
                """"footnotes":[],"relations":[],"archived":false,"updatedAt":5,"portrait":{"icon":"person","color":"violet"},"locked":false,"favorite":true}""",
        )
        File(dir, "pages/event").mkdirs()
        File(dir, "pages/event/pg_e.json").writeText(
            """{"id":"pg_e","kind":"event","title":"등불 전쟁","when":{"year":298,"approx":false,"text":""},"order":1,"blocks":[]}""",
        )
        return ProjectFolder(dir)
    }

    @Test
    fun projectFolderOpensWithDefaults() {
        val f = folder030()
        val meta = f.readProject()
        assertEquals("유리등 항로", meta.title)
        assertTrue(meta.favorite)
        assertEquals("media/b.webp", meta.cover?.shelf)
        assertFalse(meta.showAccent)
        assertNull(meta.hourglass)
        // 모래시계 색 처음 값 = ① 한 빛 · 모두 자동
        val cover = 0xFF8FB2F2L
        assertEquals(HourglassPresets.preset(0, null, cover), HourglassPresets.resolve(meta.hourglass, cover))

        val pages = f.readPages().associateBy { it.id }
        val a = pages.getValue("pg_a")
        assertEquals(listOf("section", "paragraph", "callout"), a.blocks.map { it.type })
        assertEquals("설정 메모", a.blocks[2].title)
        assertTrue(a.blocks.all { it.color == null })
        assertNull(a.accent)
        assertNull(a.accentColor)
        assertEquals(298, pages.getValue("pg_e").time?.year)

        // 다시 써도 새 칸이 비어 있으면 키가 생기지 않는다(문서 · 블록).
        f.writePage(a)
        val text = File(f.root, "pages/character/pg_a.json").readText()
        assertFalse("\"accent\"" in text, text)
        assertFalse("\"color\":\"#" in text, text)
        f.writeProject(meta)
        val pj = File(f.root, "project.json").readText()
        assertFalse("\"hourglass\"" in pj, pj)
    }

    /** 형식 3 .cvlt(0.3.0.0이 묶은 것)은 읽기 전용이 아니다. pack은 이제 4를 찍으므로 manifest를 손으로 적는다. */
    @Test
    fun format3ArchiveIsNotReadOnly() {
        val src = folder030()
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                val mime = CvltArchive.MIME.toByteArray(Charsets.US_ASCII)
                zip.putNextEntry(ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED; size = mime.size.toLong(); compressedSize = mime.size.toLong()
                    crc = CRC32().apply { update(mime) }.value
                })
                zip.write(mime); zip.closeEntry()
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("""{"formatVersion":3,"generator":"Civilight Pro","entries":[]}""".toByteArray()); zip.closeEntry()
                src.root.walkTopDown().filter { it.isFile }.forEach { f ->
                    zip.putNextEntry(ZipEntry(f.relativeTo(src.root).invariantSeparatorsPath))
                    zip.write(f.readBytes()); zip.closeEntry()
                }
            }
        }.toByteArray()
        val dest = tmp().resolve("out")
        val r = CvltArchive.unpack(ByteArrayInputStream(bytes), dest)
        assertEquals(3, r.formatVersion)
        assertFalse(r.readOnly)
        assertEquals("하늬", ProjectFolder(dest).readPages().first { it.id == "pg_a" }.title)
    }

    /** 이 앱이 묶은 파일은 형식 4, 5는 읽기 전용(앞으로 올 앱의 파일). */
    @Test
    fun packsFormat4AndNewerIsReadOnly() {
        assertEquals(4, CvltArchive.FORMAT_VERSION)
        assertFalse(CvltArchive.Unpacked(4).readOnly)
        assertTrue(CvltArchive.Unpacked(5).readOnly)
    }

    /** 새 칸이 든 문서 · 프로젝트가 저장 → 읽기에서 그대로(색은 "#RRGGBB"). */
    @Test
    fun swatchAccentHourglassRoundTrip() {
        val f = folder030()
        val a = f.readPages().first { it.id == "pg_a" }
        val withSwatch = a.copy(
            blocks = a.blocks + PageBlock("k9", PageBlock.Swatch, "주 색 · 항해복", title = "먹빛 남색", color = 0xFF1F2A44L),
            accent = "k9",
        )
        f.writePage(withSwatch)
        assertTrue("\"color\":\"#1F2A44\"" in File(f.root, "pages/character/pg_a.json").readText())
        val back = f.readPages().first { it.id == "pg_a" }
        assertEquals(withSwatch, back)
        assertEquals(0xFF1F2A44L, back.accentColor)

        val meta = f.readProject().copy(showAccent = true, hourglass = HourglassColors(preset = 2, glass = 0xFFD0C3FFL))
        f.writeProject(meta)
        assertTrue("\"glass\":\"#D0C3FF\"" in File(f.root, "project.json").readText())
        assertEquals(meta, f.readProject())
        assertEquals(Category.Defaults.map { it.id }, meta.categories.map { it.id })
    }

    /** 0.4.0.1 설정 파일(주사율 칸 없음)은 처음 값, 고를 수 없는 값은 가장 가까운 값으로 맞춘다. */
    @Test
    fun frameRatesDefaultAndNormalize() {
        val old = CvltJson.decodeFromString(AppSettings.serializer(), """{"themeId":"lilac-raven","effectQuality":"medium","bigEffects":true}""")
        assertEquals(EffectQuality.Medium, old.effectQuality)
        assertEquals(FrameRates.STAGE_DEFAULT, old.stageFps)
        assertEquals(FrameRates.TRANSITION_DEFAULT, old.transitionFps)
        val odd = CvltJson.decodeFromString(AppSettings.serializer(), """{"stageFps":90,"transitionFps":24}""")
        assertEquals(60, FrameRates.stage(50))
        assertEquals(60, FrameRates.stage(odd.stageFps))   // 같은 거리면 낮은 쪽
        assertEquals(60, FrameRates.transition(odd.transitionFps))
        assertEquals(30, FrameRates.stage(0))
    }
}
