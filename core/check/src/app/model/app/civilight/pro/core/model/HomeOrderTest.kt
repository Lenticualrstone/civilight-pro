package app.civilight.pro.core.model; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals

/** 홈 순서(정리 모드 · 서재 「즐겨찾기 맨 앞」 공용). */
class HomeOrderTest {
    @Test
    fun newFavoriteGoesLast() {
        // 저장한 차례 뒤에 새 즐겨찾기가 붙는다 — 한 번 저장하면 그 자리에 머문다.
        val saved = listOf("a", "b")
        val now = HomeOrder.arrange(listOf("b", "n", "a"), saved)
        assertEquals(listOf("a", "b", "n"), now)
        // 즐겨찾기에서 빠진 id는 버려진다.
        assertEquals(listOf("b", "n"), HomeOrder.arrange(listOf("b", "n"), now))
    }

    @Test
    fun normalizeKeepsHiddenDropsUnfavorited() {
        // h = 가린 즐겨찾기(자리 유지), x = 즐겨찾기 해제(버림), n = 새 즐겨찾기(맨 뒤).
        val out = HomeOrder.normalize(listOf("a", "h", "x", "b"), favorites = setOf("a", "h", "b", "n"), shown = listOf("b", "n", "a"))
        assertEquals(listOf("a", "h", "b", "n"), out)
        assertEquals(listOf("a", "b", "n"), out.filter { it in setOf("a", "b", "n") })
        assertEquals(HomeOrder.arrange(listOf("b", "n", "a"), out), out.filter { it != "h" })
    }

    @Test
    fun moveByOne() {
        val o = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), HomeOrder.move(o, "b", -1))
        assertEquals(listOf("a", "c", "b"), HomeOrder.move(o, "b", 1))
        // 끝에서는 멈춘다.
        assertEquals(o, HomeOrder.move(o, "a", -1))
        assertEquals(o, HomeOrder.move(o, "c", 1))
        assertEquals(o, HomeOrder.move(o, "x", 1))
    }

    @Test
    fun dragTo() {
        val o = listOf("a", "b", "c", "d")
        assertEquals(listOf("c", "a", "b", "d"), HomeOrder.moveTo(o, 2, 0))
        assertEquals(listOf("a", "c", "d", "b"), HomeOrder.moveTo(o, 1, 3))
        assertEquals(o, HomeOrder.moveTo(o, 1, 9))
    }

    @Test
    fun removeAndUndo() {
        val o = listOf("a", "b", "c")
        val removed = HomeOrder.remove(o, "b")
        assertEquals(listOf("a", "c"), removed)
        assertEquals(o, HomeOrder.insert(removed, "b", 1))
        assertEquals(listOf("a", "c", "b"), HomeOrder.insert(removed, "b", 9))
    }
}
