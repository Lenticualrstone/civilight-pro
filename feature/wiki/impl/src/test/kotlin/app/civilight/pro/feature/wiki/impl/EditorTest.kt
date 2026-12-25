package app.civilight.pro.feature.wiki.impl

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.format.WikiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorTest {
    private var now = TextFieldValue("")
    private val ed = EditorState().apply { fields["1"] = FieldHandle({ now }, { v, p -> now = p?.let { WikiText.normalizeEdit(now.text, v.text, p.min, p.max, v.selection.end) }?.let { (t, at) -> TextFieldValue(t, TextRange(at)) } ?: v }, {}) { t, at -> now = TextFieldValue(t, TextRange(at)) }; active = "1" }
    private fun field(text: String, a: Int, b: Int) { now = TextFieldValue(text, TextRange(a, b)) }

    @Test fun `고른 글을 링크로 바꾸고 그 뒤에 커서`() {
        field("낡은 등이 켜졌다", 0, 4)
        ed.put(ed.seat()!!, "[[page:x|낡은 등]]")
        assertEquals("[[page:x|낡은 등]]이 켜졌다", now.text)
        assertEquals("1" to 15, ed.want!!.field to ed.want!!.at)
    }

    @Test fun `시트에 초점을 내주며 고름이 풀려도 고른 링크만 바뀐다`() {
        field("[[page:pg_a]][[page:pg_b]]", 13, 26)
        val seat = ed.seat()!!
        field(now.text, 26, 26)
        ed.put(seat, "[[page:zz_c]]")
        assertEquals("[[page:pg_a]][[page:zz_c]]", now.text); assertEquals(26, ed.want!!.at)
    }

    @Test fun `다른 서식의 끝을 물고 서식을 켜도 앞의 서식이 풀리지 않는다`() {
        field("**가나** 다", 3, 8)
        ed.toggle(WikiText.Mark.Italic)
        assertEquals("**가*나** 다*", now.text); assertEquals("가나 다", WikiText.plain(now.text))
        ed.toggle(WikiText.Mark.Italic)
        assertEquals("**가나** 다", now.text)
    }

    @Test fun `서식의 한쪽만 물고 있던 글을 바꾸면 짝을 맞추고 커서도 따라간다`() {
        field("앞 **가나** 뒤", 5, 9)
        ed.put(ed.seat()!!, "[[page:x]]")
        assertEquals(now.selection.end, ed.want!!.at)
        assertEquals(false, "*" in WikiText.plain(now.text))
    }

    @Test fun `고름이 풀리거나 글이 잘린 뒤에도 무엇을 골랐는지 안다`() {
        field("**가나다**", 3, 4)
        assertEquals("**나**", ed.whole("나"))
        ed.lastPicked = now
        field("**가다**", 3, 3)
        assertEquals("**나**", ed.whole("나"))
        // 다른 데서 온 글은 그대로.
        assertEquals("2**3", ed.whole("2**3"))
    }

    @Test fun `밝힐 번호는 읽는 것 · 적는 것 · 찾아간 것의 차례`() {
        assertNull(ed.lit)
        ed.flash = NoteLit("1", "a"); assertEquals("a", ed.lit!!.id); assertEquals(false, ed.guarded)
        ed.noting = NoteEdit("b", false, NoteLit("1", "b"), null); assertEquals("b", ed.lit!!.id)
        ed.reading = NoteLit("1", "c"); assertEquals("c", ed.lit!!.id); assertEquals(true, ed.guarded)
        assertNull(ed.seatOf(ed.lit))
    }
}
