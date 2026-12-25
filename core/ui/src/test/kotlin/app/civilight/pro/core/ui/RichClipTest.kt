package app.civilight.pro.core.ui

import org.junit.Test
import kotlin.test.assertEquals

class RichClipTest {
    private val raw = "**[[page:a]]**의 [[page:b|낡은 등]][^7][^8] ||목소리||[^9]"
    private val out = outgoing(raw, { if (it == "a") "라온" else null }, { mapOf("7" to 1, "8" to 12)[it] })

    @Test fun `밖으로 나가는 글에는 기호가 없다`() {
        // 번호를 모르는 각주는 뺀다.
        assertEquals("라온의 낡은 등¹,¹² 목소리", out)
        assertEquals("2*3 [가]", outgoing("2*3 [가]", { null }, { null }))
    }

    @Test fun `같은 페이지에 붙이면 원문 그대로`() = assertEquals(raw, incoming(out, Copied(raw, out, "p"), "p"))

    @Test fun `다른 페이지에는 링크와 서식만, 원고에는 링크만`() {
        assertEquals("**[[page:a]]**의 [[page:b|낡은 등]] ||목소리||", incoming(out, Copied(raw, out, "p"), "q"))
        assertEquals("[[page:a]]의 [[page:b|낡은 등]] 목소리", incoming(out, Copied(raw, out, "p"), null))
        // 원고에서 온 글을 원고에.
        assertEquals("[[page:a]]에게", incoming("라온에게", Copied("[[page:a]]에게", "라온에게", null), null))
    }

    @Test fun `서식을 쓰지 않는 원고에서는 쓴 기호가 글 그대로 오간다`() {
        val said = "*속삭임* 안녕~~ 반가워~~ [[page:a]]에게"
        val shown = outgoing(said, { "라온" }, { null }, literal = true)
        assertEquals("*속삭임* 안녕~~ 반가워~~ 라온에게", shown)
        // 잘라 내어 다시 붙여도, 위키에 붙여도 한 글자도 잃지 않는다.
        assertEquals(said, incoming(shown, Copied(said, shown, null, literal = true), null))
        assertEquals(said, incoming(shown, Copied(said, shown, null, literal = true), "p"))
    }

    @Test fun `각주만 감싸던 서식은 짝째로 사라진다`() =
        assertEquals("가나", incoming("가¹나", Copied("가**[^1]**나", "가¹나", "p"), "q"))

    @Test fun `다른 앱에서 온 글은 손대지 않는다`() {
        assertEquals("다른 글", incoming("다른 글", Copied(raw, out, "p"), "p"))
        assertEquals("다른 글", incoming("다른 글", null, "p"))
    }
}
