package app.civilight.pro.feature.home.impl

import kotlin.math.roundToInt

/**
 * 메인 홈에 놓이는 것의 높이(px). [name] = 앱 이름이 꼭 차지하는 만큼, [blocks] = 늘 다 보이는 것(검색 · 새로 만들기 · 이어 쓰기),
 * [head] = 「최근」의 머리, [rows] = 그 아래의 줄마다. [near] = 머리 바로 위가 이어 쓰기 카드라 가까이 붙는다.
 */
internal class HomeSizes(val name: Int, val blocks: List<Int>, val head: Int = 0, val rows: List<Int> = emptyList(), val near: Boolean = false, private val density: Float = 1f) {
    fun px(dp: Int): Int = (dp * density).roundToInt()

    /** 앱 이름의 높이. 감췄으면 0. */
    fun nameTall(f: HomeFit): Int = if (f.name == 0) 0 else maxOf(name, px(f.name))
    /** 「최근」의 머리 위. */
    fun aboveHead(f: HomeFit): Int = px(if (near) TIGHT else f.gap)

    /** [f]대로 놓았을 때의 전체 높이. */
    fun tall(f: HomeFit): Int {
        val top = nameTall(f) + blocks.sum() + px(f.gap) * (blocks.size - 1).coerceAtLeast(0)
        if (f.rows == 0) return top
        return top + aboveHead(f) + head + px(HEAD_GAP) + rows.take(f.rows).sum() + px(TILE_GAP) * (f.rows - 1)
    }
}

/** 놓는 법. [name] · [gap]은 dp(이름 0 = 감춤), [rows] = 보일 줄 수(0 = 묶음째 감춤). [fits]가 false면 넘겨 보아야 한다. */
internal data class HomeFit(val name: Int, val gap: Int, val rows: Int, val fits: Boolean = true)

/** [room](px) 안에 온전히 들어가는 가장 넉넉한 놓기. 사이 → 앱 이름의 높이 → 타일의 줄 → 앱 이름의 차례로 줄인다. */
internal fun homeFit(room: Int, s: HomeSizes): HomeFit {
    val all = s.rows.size
    val ways = buildList {
        add(HomeFit(NAME, WIDE, all))
        add(HomeFit(NAME, TIGHT, all))
        for (rows in all downTo 0) add(HomeFit(NAME_LOW, TIGHT, rows))
        add(HomeFit(0, TIGHT, 0))
    }
    return ways.firstOrNull { s.tall(it) <= room } ?: HomeFit(0, TIGHT, all, fits = false)
}

private const val NAME = 104
private const val NAME_LOW = 72
private const val WIDE = 24
private const val TIGHT = 16
/** 「최근」의 머리와 첫 줄 사이. */
internal const val HEAD_GAP = 4
internal const val TILE_GAP = 12
/** 맨 아래에 꼭 비우는 만큼(dp). */
internal const val HOME_FLOOR = 16
