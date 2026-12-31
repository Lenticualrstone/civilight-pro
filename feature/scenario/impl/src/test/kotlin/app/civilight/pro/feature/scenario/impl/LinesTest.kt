package app.civilight.pro.feature.scenario.impl

import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType.Dialogue
import app.civilight.pro.core.model.BlockType.Direction
import app.civilight.pro.core.model.BlockType.Scene
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LinesTest {
    private fun say(id: String, who: String?, text: String = "말") = Block(id, Dialogue, who, text)
    private val blocks = listOf(
        Block("1", Scene, text = "갑판"), say("2", "하늬"), say("3", "하늬"), say("4", "무진"), Block("5", Direction, text = "멈춘다"), say("6", "무진"), Block("7", Scene, text = "선실"),
    )

    @Test fun `같은 화자가 이어지면 얼굴과 이름을 빼고 사이를 좁힌다`() {
        val l = linesOf(blocks)
        assertEquals(listOf(false, true, false, true, false, true, false), l.map { it.head })
        assertEquals(listOf(0, GapBlock, GapNear, GapBlock, GapBlock, GapBlock, GapScene), l.map { it.gap })
    }

    @Test fun `이름 없는 대사도 이어지면 한 번만`() = assertEquals(listOf(true, false), linesOf(listOf(say("1", null), say("2", null))).map { it.head })

    @Test fun `글만 고치면 다른 줄은 같은 값으로 남는다`() {
        val a = linesOf(blocks)
        val b = linesOf(blocks.map { if (it.id == "4") it.copy(text = "새 말") else it })
        assertEquals(6, a.zip(b).count { (x, y) -> x == y })
    }

    @Test fun `끄는 동안에는 얼굴이 생기거나 없어지지 않는다`() {
        val l = linesOf(blocks)
        val out = arranged(l, listOf("1", "3", "2", "4", "5", "6", "7"))!!
        assertEquals(listOf("1", "3", "2"), out.take(3).map { it.block.id })
        assertEquals(listOf(false, false, true), out.take(3).map { it.head })
    }

    @Test fun `맨 앞으로 끌면 위의 빈칸이 없고 원래 맨 앞은 빈칸을 얻는다`() {
        val out = arranged(linesOf(blocks), listOf("2", "1", "3", "4", "5", "6", "7"))!!
        assertEquals(listOf(0, GapBlock), out.take(2).map { it.gap })
    }

    @Test fun `끄는 사이 블록이 사라지면 옛 차례를 쓰지 않는다`() {
        assertNull(arranged(linesOf(blocks), listOf("1", "2")))
        assertNull(arranged(linesOf(blocks), listOf("1", "2", "3", "4", "5", "6", "없음")))
    }

    @Test fun `전환은 셋을 한 바퀴 돈다`() =
        assertEquals(listOf(Direction, Scene, Dialogue), listOf(Dialogue, Direction, Scene).map { it.next() })

    @Test fun `옮긴 차례`() {
        assertEquals(listOf("나", "다", "가"), moved(listOf("가", "나", "다"), "가", "다"))
        assertEquals(listOf("다", "가", "나"), moved(listOf("가", "나", "다"), "다", "가"))
        assertNull(moved(listOf("가", "나"), "가", "제목"))
        assertNull(moved(listOf("가", "나"), "가", "가"))
    }

    @Test fun `글자 수는 보이는 글로 센다`() {
        val titles = mapOf("pg_a" to "유리등")
        assertEquals("유리등이 꺼지면".length, charsOf(listOf(say("1", null, "[[page:pg_a]]이 꺼지면"))) { titles[it] })
        assertEquals("등을 봐 *정말*".length, charsOf(listOf(say("1", null, "[[page:pg_a|등]]을 봐 *정말*"))) { titles[it] })
        assertEquals("없는 페이지", shownText("[[page:pg_x]]") { titles[it] })
    }

    @Test fun `비워서 끝내거나 그대로면 저장하지 않는다`() {
        val b = say("1", "하늬", "처음")
        assertEquals(b, merged(b, b, b, "   ", "무진"))
        assertEquals(b, merged(b, b, b, " 처음 ", "하늬"))
        assertEquals("다음", merged(b, b, b, "다음\n", "하늬")?.text)
        assertEquals("무진", merged(b, b, b, "처음", "무진")?.speaker)
    }

    @Test fun `지침을 고쳐도 대사였을 때의 화자를 지우지 않는다`() =
        assertEquals("하늬", Block("1", Direction, "하늬", "처음").let { merged(it, it, it, "다음", null) }?.speaker)

    @Test fun `내보내는 글`() {
        val t = chapterText("1장 · 첫 번째 등", listOf(blocks[0], say("2", "a", "안녕"), Block("5", Direction, text = "멈춘다"), say("6", null, "누구?"))) { if (it == "a") "하늬" else null }
        assertEquals("1장 · 첫 번째 등\n\n# 갑판\n\n하늬: 안녕\n\n(멈춘다)\n\n누구?", t)
    }

    @Test fun `입력란의 커서는 링크를 한 덩어리로 넘는다`() {
        val text = "가[[page:pg_a]]나"
        val p = piecesOf(text)
        val m = LinkOffsets(p, p.map { it.shown { "유리등" }.length })
        assertEquals(1, m.originalToTransformed(1))
        assertEquals(4, m.originalToTransformed(text.length - 1))
        assertEquals(5, m.originalToTransformed(text.length))
        assertEquals(text.length, m.transformedToOriginal(5))
        assertEquals(text.length - 1, m.transformedToOriginal(4))
        assertEquals(1, m.transformedToOriginal(1))
        assertEquals(1, m.transformedToOriginal(2))
        assertEquals(text.length - 1, m.transformedToOriginal(3))
        for (i in 0..text.length) assertEquals(true, m.originalToTransformed(i) in 0..5)
    }

    @Test fun `링크가 든 글에서 누른 자리는 원문의 자리로 옮겨진다`() {
        val raw = "그가 [[page:pg_a]]를 봤다"
        val name = { id: String -> if (id == "pg_a") "하늬" else null }
        assertEquals(2, rawOffset(raw, 2, name))
        assertEquals(raw.indexOf("를"), rawOffset(raw, 5, name))
        assertEquals(raw.length, rawOffset(raw, 99, name))
        assertEquals(3, rawOffset("그냥 글", 3, name))
    }
}
