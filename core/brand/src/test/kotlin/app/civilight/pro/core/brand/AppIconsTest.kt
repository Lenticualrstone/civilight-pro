package app.civilight.pro.core.brand

import app.civilight.pro.core.brand.AliasState.Default
import app.civilight.pro.core.brand.AliasState.Off
import app.civilight.pro.core.brand.AliasState.On
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class AppIconsTest {
    /** 별칭 접미어로 상태를 적는다(런처가 보는 이름). 적지 않은 것은 손대지 않음. */
    private fun states(vararg s: Pair<String, AliasState>) = AppIcons.All.associateWith { s.toMap()[it.aliasSuffix] ?: Default }

    /** 계획을 따른 뒤 켜져 있는 별칭. 도중에 하나도 없는 순간이 없어야 한다. */
    private fun run(states: Map<AppIcon, AliasState>, plan: AliasPlan): List<String> {
        val now = states.toMutableMap()
        fun lit() = AppIcons.All.filter { now[it] == On || (now[it] == Default && it.id == AppIcons.DEFAULT_ID) }.map { it.id }
        plan.on.forEach { now[it] = On }
        plan.off.forEach { now[it] = Off; assertTrue(lit().isNotEmpty(), "하나도 없는 순간") }
        return lit()
    }

    private fun match(states: Map<AppIcon, AliasState>, saved: String): String {
        val plan = matchAliases(states, saved)
        assertEquals(listOf(plan.icon.id), run(states, plan))
        return plan.icon.id
    }

    @Test
    fun untouchedStaysOnTheSameAlias() {
        // 새로 설치 · 옛 기본을 쓰던 사람: 켜져 있던 별칭 그대로, 그림만 책.
        assertEquals("book", match(states(), "book"))
        assertEquals("NibFlameMono", AppIcons.byId(AppIcons.DEFAULT_ID).aliasSuffix)
        assertEquals(0, matchAliases(states(), "book").let { it.on.size + it.off.size })
    }

    @Test
    fun chosenIconIsKept() {
        assertEquals("flame-ink", match(states("NibFlameMono" to Off, "FlameInk" to On), "flame-ink"))
    }

    @Test
    fun oldBookOfFireIsNotTheNewBook() {
        // 0.5의 「책에서 오르는 불」은 설정에 book으로 남아 있다.
        assertEquals("book-flame", match(states("NibFlameMono" to Off, "Book" to On), "book"))
    }

    @Test
    fun switchedBackToOldDefault() {
        assertEquals("book", match(states("NibFlameMono" to On, "Nib" to Off), "book"))
    }

    @Test
    fun brokenOffHalfway() {
        assertEquals("nib", match(states("Nib" to On), "nib"))
        assertEquals("nib", match(states("Nib" to On), "flame2"))
    }

    @Test
    fun nothingLitBringsTheDefaultBack() {
        assertEquals("book", match(states("NibFlameMono" to Off), "nib"))
    }

    @Test
    fun turningLeavesExactlyOne() {
        for (now in AppIcons.All) for (target in AppIcons.All) {
            val start = if (now.id == AppIcons.DEFAULT_ID) states() else states("NibFlameMono" to Off, now.aliasSuffix to On)
            val plan = turnAliases(start, now, target)
            assertEquals(listOf(target.id), run(start, plan))
            if (now != target) assertEquals(now, plan.off.last())
        }
    }

    @Test
    fun namesAreUniqueAndOldAliasesStay() {
        assertEquals(9, AppIcons.All.map { it.id }.toSet().size)
        val old = setOf("NibFlameMono", "Nib", "NibFlame", "Book", "Flame2", "FlameInk", "NibInk", "BookInk")
        assertTrue(AppIcons.All.map { it.aliasSuffix }.containsAll(old))
        assertEquals(AppIcons.DEFAULT_ID, AppIcons.byId("없는 것").id)
    }
}
