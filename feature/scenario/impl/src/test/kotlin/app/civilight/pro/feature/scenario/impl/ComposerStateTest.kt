package app.civilight.pro.feature.scenario.impl

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType.Dialogue
import app.civilight.pro.core.model.BlockType.Direction
import app.civilight.pro.core.model.BlockType.Scene
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ComposerStateTest {
    private val a = Block("a", Dialogue, "하늬", "첫 대사")
    private val b = Block("b", Direction, null, "지침 글")
    private val find: (String) -> Block? = { id -> listOf(a, b).firstOrNull { it.id == id } }
    private fun ComposerState.type(t: String) = onInput(TextFieldValue(t, TextRange(t.length)))

    @Test fun `모드를 바꿔도 쓰던 글과 화자가 남는다`() {
        val s = ComposerState().apply { speak("하늬"); type("쓰던 글") }
        s.turn(Direction); s.turn(Scene); s.turn(Dialogue)
        assertEquals("쓰던 글", s.input.text)
        assertEquals("하늬", s.speaker)
    }

    @Test fun `편집이 끝나면 쓰던 새 글 · 모드 · 화자 · 끼울 자리로 돌아간다`() {
        val s = ComposerState().apply { speak("무진"); turn(Scene); type("새 장면"); insertAfter("b") }
        s.begin(a)
        assertEquals(listOf("첫 대사", Dialogue, "하늬", null), listOf(s.input.text, s.mode, s.speaker, s.after))
        s.end()
        assertEquals(listOf("새 장면", Scene, "무진", "b"), listOf(s.input.text, s.mode, s.speaker, s.after))
    }

    @Test fun `이어서 다른 블록을 편집해도 쓰던 새 글을 잃지 않는다`() {
        val s = ComposerState().apply { type("새 글") }
        s.begin(a); s.type("고친 대사")
        s.begin(b); s.type("고친 지침")
        s.end()
        assertEquals("새 글", s.input.text)
        assertNull(s.editing)
    }

    @Test fun `사람이 고른 화자는 기본 화자가 덮지 않는다`() {
        val s = ComposerState()
        s.suggest("하늬"); assertEquals("하늬", s.speaker)
        s.suggest("무진"); assertEquals("무진", s.speaker)
        s.speak("라온"); s.suggest("하늬"); assertEquals("라온", s.speaker)
        s.forget { it != "라온" }; assertNull(s.speaker)
        s.suggest("하늬"); assertEquals("하늬", s.speaker)
    }

    @Test fun `보관한 인물의 대사를 편집해도 원래 화자가 남는다`() {
        val s = ComposerState().apply { speak("무진") }
        s.begin(a)
        s.forget { it != "하늬" }
        assertEquals("하늬", s.speaker)
        s.speak("무진"); s.forget { it == "하늬" }
        assertNull(s.speaker) // 편집하다 새로 고른 화자는 없어지면 비운다
        s.end(); s.speak("하늬"); s.forget { it != "하늬" }
        assertNull(s.speaker) // 새 대사에는 없는 인물이 남지 않는다
    }

    @Test fun `보낸 뒤에는 글이 비고 끼울 자리가 걷힌다`() {
        val s = ComposerState().apply { speak("하늬"); type("말"); insertAfter("a") }
        s.sent()
        assertEquals(listOf("", Dialogue, "하늬", null), listOf(s.input.text, s.mode, s.speaker, s.after))
    }

    @Test fun `링크는 커서 자리에 들어가고 반만 지우면 통째로 지워진다`() {
        val s = ComposerState()
        s.onInput(TextFieldValue("앞뒤", TextRange(1)))
        s.insert("[[page:pg_a]]")
        assertEquals("앞[[page:pg_a]]뒤", s.input.text)
        val cut = s.input.text.replace("a]]", "a]")
        s.onInput(TextFieldValue(cut, TextRange(cut.length - 1)))
        assertEquals("앞뒤", s.input.text)
        assertEquals(1, s.input.selection.start)
    }

    @Test fun `지워진 블록을 편집하거나 가리키지 않는다`() {
        val s = ComposerState().apply { type("새 글"); insertAfter("a") }
        s.begin(b)
        s.prune { it == "z" }
        assertNull(s.editing); assertNull(s.after)
        assertEquals("새 글", s.input.text)
    }

    @Test fun `껐다 켜면 쓰던 글 · 모드 · 화자 · 커서 · 끼울 자리가 돌아온다`() {
        val s = ComposerState().apply { turn(Direction); speak("무진"); onInput(TextFieldValue("쓰던 지침", TextRange(2))); insertAfter("a") }
        val t = ComposerState().apply { restore(s.draft(), s.keptDraft(), find) }
        assertEquals(listOf("쓰던 지침", Direction, "무진", "a", 2), listOf(t.input.text, t.mode, t.speaker, t.after, t.input.selection.start))
    }

    @Test fun `편집하다 껐다 켜면 고치던 글과 옆에 둔 새 글이 모두 돌아온다`() {
        val s = ComposerState().apply { turn(Scene); type("새 장면") }
        s.begin(a); s.type("고치던 대사")
        val t = ComposerState().apply { restore(s.draft(), s.keptDraft(), find) }
        assertEquals("a", t.editing?.id)
        assertEquals("고치던 대사", t.input.text)
        t.end()
        assertEquals(listOf("새 장면", Scene), listOf(t.input.text, t.mode))
    }

    @Test fun `따라가던 화자는 껐다 켜도 계속 따라간다`() {
        val s = ComposerState().apply { suggest("하늬"); type("쓰던 글") }
        val t = ComposerState().apply { restore(s.draft(), s.keptDraft(), find); suggest("무진") }
        assertEquals("무진", t.speaker)
        // 편집하던 채로 꺼졌어도, 편집을 마치면 새 글의 화자가 비지 않는다.
        s.begin(a)
        val u = ComposerState().apply { restore(s.draft(), s.keptDraft(), find); suggest("무진"); end() }
        assertEquals("무진", u.speaker)
        assertEquals("쓰던 글", u.input.text)
    }

    @Test fun `편집하던 블록이 없어졌어도 글은 남는다`() {
        val s = ComposerState(); s.begin(a); s.type("고치던 대사")
        val t = ComposerState().apply { restore(s.draft(), s.keptDraft()) { null } }
        assertNull(t.editing)
        assertEquals("고치던 대사", t.input.text)
    }

    private fun ComposerState.pick(a: Int, b: Int) = onInput(input.copy(selection = TextRange(a, b)))
    private fun ComposerState.put(t: String, at: Int) = onInput(TextFieldValue(t, TextRange(at)))
    private val one = "[[page:pg_a]]"
    private val two = "[[page:pg_b]]"

    @Test fun `링크가 있는 글에 링크를 붙이거나 갈아 끼워도 둘 다 산다`() {
        val s = ComposerState().apply { type("${one}와 ") }
        s.type("${one}와 $two"); assertEquals("${one}와 $two", s.input.text)
        s.pick(0, one.length); s.put("[[page:zz_c]]와 $two", 13)
        assertEquals("[[page:zz_c]]와 $two", s.input.text)
    }

    @Test fun `나란한 링크 가운데 하나만 지우면 이웃은 남는다`() {
        val s = ComposerState().apply { type(one + two) }
        s.pick(0, one.length); s.put(two, 0); assertEquals(two, s.input.text)
        s.type(one + two); s.pick(one.length, one.length); s.put(two, 0); assertEquals(two, s.input.text) // 한꺼번에 지우는 글쇠
        s.type(one + two); s.pick(one.length, one.length); s.put(one.dropLast(1) + two, one.length - 1); assertEquals(two, s.input.text)
        assertEquals(0, s.input.selection.start)
        s.type(one + two); s.put(one + two.dropLast(1), (one + two).length - 1); assertEquals(one, s.input.text)
    }

    @Test fun `원고에서 물결과 별표는 글이라 하나씩 지워진다`() {
        val s = ComposerState().apply { type("안녕~~ 반가워~~ $one *쉿*") }
        s.put("안녕~ 반가워~~ $one *쉿*", 3); assertEquals("안녕~ 반가워~~ $one *쉿*", s.input.text)
        s.put("안녕~ 반가워~~ $one 쉿*", s.input.text.length - 2); assertEquals("안녕~ 반가워~~ $one 쉿*", s.input.text)
    }

    @Test fun `링크 이름의 가운데를 골라 덮어 쓰면 그 링크만 갈린다`() {
        val s = ComposerState().apply { type("가 $one 나") }
        s.pick(1, 6); s.put("가라" + "가 $one 나".drop(6), 2)
        assertEquals("가라 나", s.input.text); assertEquals(2, s.input.selection.start)
    }
}
