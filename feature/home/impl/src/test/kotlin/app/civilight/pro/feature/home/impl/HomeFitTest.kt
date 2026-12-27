package app.civilight.pro.feature.home.impl

import org.junit.Test
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeFitTest {
    /** 글자 크기 [font]배에서의 높이(dp = px). 화면의 부품과 같은 셈. */
    private fun sizes(font: Float, wide: Boolean = false, tiles: Int = if (wide) 3 else 4, resume: Boolean = true): HomeSizes {
        fun t(line: Int) = (line * font).roundToInt()
        val big = font >= BIG_TEXT
        val columns = (if (wide) 3 else 2) - (if (big) 1 else 0)
        val button = maxOf(48, t(22) + 16)
        val card = 32 + if (big) t(44) + 12 + button else maxOf(t(44), button)
        return HomeSizes(
            maxOf(44, t(40)) + 8, listOfNotNull(maxOf(56, t(28) + 16), 68 + t(20), card.takeIf { resume }), maxOf(48, t(24)),
            List((tiles + columns - 1) / columns) { maxOf(72, t(40) + 24) }, near = resume,
        )
    }

    /** 창의 높이에서 상태표시줄 · 위 막대 · 제스처 막대 · 맨 아래 여백을 뺀 자리. */
    private fun room(window: Int, float: Int = 0) = window - 40 - 64 - 24 - HOME_FLOOR - float

    @Test fun `커버 화면은 글자를 키워도 네 타일이 다 들어간다`() {
        for (font in listOf(1f, 1.15f, 1.3f)) assertEquals(HomeFit(104, 24, 2), homeFit(room(980), sizes(font)))
    }

    @Test fun `낮은 커버 화면은 사이부터 줄인다`() {
        assertEquals(HomeFit(104, 24, 2), homeFit(room(751), sizes(1f)))
        assertEquals(HomeFit(104, 16, 2), homeFit(room(740), sizes(1f)))
    }

    @Test fun `펼친 화면은 한 줄에 셋`() {
        for (font in listOf(1f, 1.3f)) assertEquals(HomeFit(104, 24, 1), homeFit(room(900), sizes(font, wide = true)))
    }

    @Test fun `모자라면 이름을 낮추고, 줄을 빼고, 묶음을 감추고, 이름을 감춘다`() {
        val s = sizes(1f)
        val seen = (800 downTo 0).map { homeFit(it, s) }.distinct()
        assertEquals(
            listOf(HomeFit(104, 24, 2), HomeFit(104, 16, 2), HomeFit(72, 16, 2), HomeFit(72, 16, 1), HomeFit(72, 16, 0), HomeFit(0, 16, 0), HomeFit(0, 16, 2, fits = false)),
            seen,
        )
    }

    @Test fun `들어간다고 한 것은 넘치지 않고 늘 보일 것이 빠지지 않는다`() {
        for (font in listOf(1f, 1.3f, 1.5f, 2f)) for (wide in listOf(false, true)) for (resume in listOf(false, true)) for (tiles in 0..4) {
            val s = sizes(font, wide, tiles, resume)
            for (room in 0..1200) {
                val f = homeFit(room, s)
                if (f.fits) assertTrue(s.tall(f) <= room) else assertTrue(s.tall(HomeFit(0, 16, 0)) > room)
                assertTrue(s.tall(f) >= s.blocks.sum())
            }
        }
    }

    @Test fun `가로로 돌린 낮은 화면은 들어가고, 글자까지 크면 넘긴다`() {
        assertEquals(HomeFit(0, 16, 0), homeFit(room(411), sizes(1f)))
        val big = homeFit(room(411), sizes(2f))
        assertFalse(big.fits)
        // 넘길 수 있으면 아무 줄도 빼지 않는다.
        assertEquals(4, big.rows)
    }

    @Test fun `웹 연결 막대가 떠 있어도 자른 줄은 없다`() {
        assertEquals(HomeFit(72, 16, 1), homeFit(room(751, float = 80), sizes(1f)))
    }

    @Test fun `처음 화면과 다 읽기 전`() {
        assertEquals(HomeFit(104, 24, 0), homeFit(room(751), HomeSizes(52, listOf(245))))
        assertEquals(HomeFit(72, 16, 0), homeFit(330, HomeSizes(52, listOf(245))))
        assertEquals(HomeFit(104, 24, 0), homeFit(room(751), HomeSizes(52, emptyList())))
    }

    @Test fun `화면의 촘촘함이 달라도 같은 놓기`() {
        val s = HomeSizes(182, listOf(196, 308, 280), 168, listOf(252, 252), near = true, density = 3.5f)
        assertEquals(HomeFit(104, 24, 2), homeFit((607 * 3.5f).roundToInt(), s))
        assertEquals((600 * 3.5f).roundToInt(), s.tall(HomeFit(104, 24, 2)))
    }
}
