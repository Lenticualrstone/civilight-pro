package app.civilight.pro

import androidx.navigation3.runtime.NavKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceTest {
    private val place = listOf(HomeKey, OverviewKey("prj_a"), ManuscriptKey("prj_a"), ChapterKey("prj_a", "ch_1"))

    @Test
    fun comesBackAsWritten() = assertEquals(place, readPlace(placeText(place)))

    @Test
    fun oneTimeValuesAreNotKept() = assertEquals(
        listOf(HomeKey, OverviewKey("prj_a"), ChapterKey("prj_a", "ch_1"), NodesKey("prj_a"), NoteKey("nt_1")),
        readPlace(placeText(listOf(HomeKey, OverviewKey("prj_a", true), ChapterKey("prj_a", "ch_1", "blk_9"), NodesKey("prj_a", "pg_1"), NoteKey("nt_1", true)))),
    )

    @Test
    fun nothingWrittenIsHome() {
        for (t in listOf(null, "", "[]", "{", "{\"a\":1}", "[1,2]")) assertEquals("$t", listOf(HomeKey), readPlace(t))
    }

    /** 새 버전이 적은 모르는 자리에서 멈추고, 그 앞은 산다. */
    @Test
    fun unknownPlaceCutsThere() {
        val text = placeText(place).replace("ManuscriptKey", "FutureKey")
        assertEquals(place.take(2), readPlace(text))
    }

    @Test
    fun bottomIsAlwaysHome() = assertEquals(listOf(HomeKey, NotesKey), readPlace(placeText(listOf(NotesKey))))

    @Test
    fun lockedOrGoneProjectCutsBeforeIt() {
        assertEquals(4, openable(place, setOf("prj_a"), emptySet()))
        assertEquals("숨김", 1, openable(place, setOf("prj_a"), setOf("prj_a")))
        assertEquals("지움", 1, openable(place, emptySet(), emptySet()))
        assertEquals("목록에서 왔으면 목록까지", 2, openable(listOf(HomeKey, LibraryKey, OverviewKey("prj_a")), emptySet(), emptySet()))
    }

    /** 프로젝트 안의 검색 · 휴지통은 프로젝트 화면이 아니지만 그 안을 보여 준다. */
    @Test
    fun searchAndTrashOfLockedProjectAreCut() {
        assertEquals(1, openable(listOf(HomeKey, SearchKey("prj_h", "비밀")), setOf("prj_h"), setOf("prj_h")))
        assertEquals(2, openable(listOf(HomeKey, HiddenKey, TrashKey("prj_h")), setOf("prj_h"), setOf("prj_h")))
        assertEquals(2, openable(listOf(HomeKey, SearchKey()), emptySet(), emptySet()))
    }

    @Test
    fun deletedPageFallsBackToNearestLivingParent() {
        val gone = setOf("ch_1", "pg_1")
        fun exists(k: NavKey) = when (k) { is ChapterKey -> k.chapterId !in gone; is PageKey -> k.pageId !in gone; else -> true }
        assertEquals(3, living(place, ::exists))
        assertEquals(3, living(listOf(HomeKey, OverviewKey("prj_a"), WikiKey("prj_a"), PageKey("prj_a", "pg_1"), PageKey("prj_a", "pg_2")), ::exists))
        assertEquals("맨 아래는 남는다", 1, living(listOf(HomeKey)) { false })
    }

    /** 켜자마자, 프로젝트 목록을 읽기도 전에: 숨긴 것의 자리만 끊고 나머지는 둔다. */
    @Test
    fun hiddenProjectIsCutBeforeAnythingIsRead() {
        assertEquals(1, unlocked(place, setOf("prj_a")))
        assertEquals(4, unlocked(place, setOf("prj_b")))
        assertEquals("설정을 잃었으면 모두 잠긴 것으로", 1, unlocked(place, null))
        assertEquals(2, unlocked(listOf(HomeKey, NotesKey), null))
        assertEquals(1, unlocked(listOf(HomeKey, TrashKey("prj_a")), setOf("prj_a")))
    }
}
