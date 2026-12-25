package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.TrashEntry
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.TrashKind
import app.civilight.pro.core.ui.listName
import app.civilight.pro.core.ui.trashOf
import org.junit.Test
import kotlin.test.assertEquals

class TrashListTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun e(id: String, kind: String, title: String, place: String, days: Int, project: String?, type: BlockType? = null) =
        TrashEntry(id, kind, title, place, now - days * day, project, project?.let { "프로젝트 $it" }.orEmpty(), type)

    private val all = listOf(
        e("1", TrashKind.Page, "겨울섬의 선장", "인물", 2, "a"), e("2", TrashKind.Block, "거기 누구야", "1장 · 첫 번째 등", 18, "a", BlockType.Dialogue),
        e("3", TrashKind.Page, "숨은 사람", "인물", 1, "h"), e("4", TrashKind.Project, "숨은 프로젝트", "프로젝트", 1, "h"),
        e("5", TrashKind.Note, "버린 메모", "", 5, null), e("6", TrashKind.Project, "첫 습작", "프로젝트", 3, "p"),
    )

    @Test fun `숨긴 프로젝트의 것은 그 프로젝트의 휴지통에서만`() {
        assertEquals(listOf("1", "6", "5", "2"), trashOf(all, listOf("h"), null).map { it.id })
        assertEquals(listOf("3"), trashOf(all, listOf("h"), "h").map { it.id })
        assertEquals(listOf("1", "2"), trashOf(all, listOf("h"), "a").map { it.id })
    }

    @Test fun `숨긴 채 지운 프로젝트는 숨긴 프로젝트 목록에만`() {
        assertEquals(listOf("4"), hiddenTrash(all, listOf("h")).map { it.id })
        assertEquals(emptyList(), hiddenTrash(all, emptyList()).map { it.id })
    }

    @Test fun `프로젝트가 섞였을 때만 이름을 적음`() {
        assertEquals(false, mixed(trashOf(all, listOf("h"), null)))
        assertEquals(true, mixed(all))
        assertEquals("인물 · 28일 남음", trashLine(all[0], "원고", now, false))
        assertEquals("인물 · 28일 남음 · 프로젝트 a", trashLine(all[0], "원고", now, true))
        assertEquals("메모 · 25일 남음", trashLine(all[4], "원고", now, true))
        assertEquals("프로젝트 · 27일 남음", trashLine(all[5], "원고", now, true))
        assertEquals("인물 · 곧 영구 삭제", trashLine(all[0].copy(deletedAt = 0), "원고", now, false))
    }

    @Test fun `블록은 종류와 글로, 장 이름은 번호 없이`() {
        assertEquals("대사 「거기 누구야」", all[1].listName())
        assertEquals("첫 번째 등 · 12일 남음", trashLine(all[1], "원고", now, false))
        assertEquals("지침 「거기…」", all[1].copy(blockType = BlockType.Direction).listName(2))
        assertEquals("버린 결말", e("7", TrashKind.Chapter, "4장 · 버린 결말", "원고", 0, "a").listName())
        assertEquals("4장", e("7", TrashKind.Chapter, "4장", "원고", 0, "a").listName())
    }
}
