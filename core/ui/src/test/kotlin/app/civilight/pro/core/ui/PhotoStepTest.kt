package app.civilight.pro.core.ui

import app.civilight.pro.core.data.TrashEntry
import app.civilight.pro.core.model.TrashKind
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoStepTest {
    /** 보일 크기의 1.5배가 들어가는 가장 작은 단계. 폴드8의 36dp(약 95px) · 48dp(약 126px)도 흐려지지 않는다. */
    @Test
    fun stepHoldsOneAndAHalfTimes() {
        assertEquals(listOf(128, 128, 256, 256, 512, 512, PHOTO_FULL, PHOTO_FULL), listOf(32, 85, 86, 170, 171, 341, 342, 0).map(::photoStep))
        for (px in 1..341) assertTrue(photoStep(px) >= px * 1.5f)
    }

    /** 줄여 읽어도 짧은 변이 단계보다 작아지지 않고, 큰 사진은 지금처럼 긴 변 2048 안으로. */
    @Test
    fun sampleKeepsTheShortSide() {
        assertEquals(listOf(4, 2, 1, 1), listOf(128, 256, 512, PHOTO_FULL).map { PhotoDecode.sampleFor(512, 512, it) })
        // 가로로 긴 표지(1200 × 675)는 네모로 잘라 보이므로 짧은 변으로 센다.
        assertEquals(listOf(4, 2, 1, 1), listOf(128, 256, 512, PHOTO_FULL).map { PhotoDecode.sampleFor(1200, 675, it) })
        assertEquals(1, PhotoDecode.sampleFor(100, 100, 128))
        assertEquals(PhotoDecode.sampleFor(8000, 6000), PhotoDecode.sampleFor(8000, 6000, PHOTO_FULL))
        for (w in listOf(130, 512, 900, 4000)) for (h in listOf(200, 675, 3000)) for (step in listOf(128, 256, 512)) {
            val s = PhotoDecode.sampleFor(w, h, step)
            assertTrue(minOf(w, h) / s >= minOf(step, minOf(w, h) / PhotoDecode.sampleFor(w, h)), "$w×$h@$step")
        }
    }

    /** 숨긴 프로젝트에 지운 것이 있어도 설정에 적는 수와 휴지통의 줄 수가 같고, 어느 쪽에도 드러나지 않는다. */
    @Test
    fun trashCountLeavesHiddenOut() {
        fun e(id: String, project: String?, kind: String = TrashKind.Page) = TrashEntry(id, kind, id, "", id.length.toLong(), project, project.orEmpty())
        val all = listOf(e("1", "a"), e("22", "숨김"), e("333", "숨김", TrashKind.Project), e("4444", null, TrashKind.Note))
        assertEquals(listOf("4444", "1"), trashOf(all, listOf("숨김")).map { it.id })
        assertEquals(0, trashOf(all.filter { it.projectId == "숨김" }, listOf("숨김")).size)
    }
}
