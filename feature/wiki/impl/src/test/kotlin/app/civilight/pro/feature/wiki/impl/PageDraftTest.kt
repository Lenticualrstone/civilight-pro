package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageDraftTest {
    private var clock = 0L
    private val saved = mutableListOf<WikiPage>()
    private var accept = true
    private val start = WikiPage("p", "term", "유리등", blocks = listOf(PageBlock("1", text = "가")))
    // 모아 저장하는 때는 시험에서 흐르지 않는다 — flush로만 적힌다.
    private val draft = PageDraft(start, CoroutineScope(Dispatchers.Unconfined), { clock }) { saved += it; accept }
    private fun type(text: String) = draft.block("1", "1") { it.copy(text = text) }
    private val text get() = draft.page!!.blocks[0].text

    @Test fun `이어 친 글은 한 번에, 쉬었다 친 글은 따로 되돌린다`() {
        clock = 0; type("가나"); clock = 500; type("가나다")
        clock = 5000; type("가나다라")
        draft.undo(); assertEquals("가나다", text)
        draft.undo(); assertEquals("가", text)
        assertFalse(draft.canUndo)
        draft.undo(); assertEquals("가", text)
    }

    @Test fun `치던 글은 떠날 때 바로 적는다`() {
        type("가나")
        assertTrue(saved.isEmpty() && draft.pending)
        draft.flush()
        assertEquals("가나", saved.last().blocks[0].text)
        assertFalse(draft.pending)
    }

    @Test fun `저장소가 받지 않으면 글을 쥐고 있다가 다시 적는다`() {
        accept = false; type("가나"); draft.flush()
        assertTrue(draft.stuck && draft.pending)
        // 옛 글로 덮이지 않는다.
        draft.adopt(start); assertEquals("가나", text)
        accept = true; draft.flush()
        assertFalse(draft.stuck)
        assertEquals("가나", saved.last().blocks[0].text)
    }

    @Test fun `막힌 사이 저장소의 글이 바뀌면 합쳐 적는다`() {
        accept = false; type("가나"); draft.flush()
        draft.adopt(start.copy(blocks = listOf(PageBlock("1", text = "가"), PageBlock("2", text = "웹에서 쓴 글"))))
        val before = draft.rewound
        accept = true; draft.flush()
        assertEquals(listOf("가나", "웹에서 쓴 글"), saved.last().blocks.map { it.text })
        assertEquals(before + 1, draft.rewound); assertFalse(draft.stuck || draft.pending || draft.canUndo)
    }

    @Test fun `치는 동안 제 저장이 되돌아와도 합치지 않는다`() {
        type("가나"); draft.flush(); val first = saved.last()
        type("가나다"); draft.adopt(first); draft.flush()
        assertEquals(listOf("가나다"), saved.last().blocks.map { it.text }); assertTrue(draft.canUndo)
    }

    @Test fun `되돌려도 보낸 기록과 연표의 순서는 그대로다`() {
        type("가나"); draft.flush()
        draft.adopt(saved.last().copy(order = 3))
        draft.undo()
        assertEquals("가", text); assertEquals(3, draft.page!!.order)
    }

    @Test fun `잠금과 즐겨찾기는 되돌리기에 들지 않고 되돌려도 그대로다`() {
        type("가나")
        draft.flag { it.copy(locked = true, favorite = true) }
        draft.undo()
        assertEquals("가", text)
        assertTrue(draft.page!!.locked && draft.page!!.favorite)
    }

    @Test fun `저장한 것이 되돌아온 것과 밖에서 바뀐 것을 가린다`() {
        type("가나"); draft.flush()
        val before = draft.rewound
        draft.adopt(saved.last().copy(updatedAt = 99))
        assertTrue(draft.canUndo); assertEquals(before, draft.rewound)
        draft.adopt(saved.last().copy(title = "다른 곳에서 바꿈"))
        assertFalse(draft.canUndo); assertEquals(before + 1, draft.rewound)
    }

    @Test fun `함께 되돌릴 일을 부른다`() {
        var back = 0
        draft.edit(back = { back++ }) { it.copy(subtitle = "등") }
        draft.undo()
        assertEquals(1, back); assertEquals("", draft.page!!.subtitle)
    }

    @Test fun `빈 제목은 떠날 때만 채운다`() {
        draft.edit("title") { it.copy(title = "  ") }
        draft.flush(); assertEquals("  ", saved.last().title)
        draft.finish(); assertEquals("제목 없음", saved.last().title)
    }

    @Test fun `끊은 뒤에 친 글은 따로 되돌린다`() {
        clock = 0; type("가나"); draft.seal(); clock = 100; type("가나[^1]"); draft.seal(); clock = 200; type("가나[^1]다")
        assertEquals(listOf("1"), draft.page!!.footnotes.map { it.id })
        draft.undo(); assertEquals("가나[^1]", text)
        // 번호와 각주가 한 걸음에 함께 사라진다.
        draft.undo(); assertEquals("가나", text); assertTrue(draft.page!!.footnotes.isEmpty())
        draft.undo(); assertEquals("가", text)
    }

    @Test fun `넣자마자 거둔 각주는 되돌릴 일에 남지 않는다`() {
        clock = 0; type("가나")
        val mark = draft.mark()
        draft.seal(); type("가나[^1]"); draft.seal()
        draft.edit("@note:1") { it.copy(footnotes = it.footnotes.map { f -> f.copy(body = "적다가") }) }
        draft.forget(mark) { dropNote(it, "1") }
        assertEquals("가나", text); assertTrue(draft.page!!.footnotes.isEmpty())
        draft.undo(); assertEquals("가", text); assertFalse(draft.canUndo)
    }

    @Test fun `아무 일도 없던 페이지에서 거둔 각주`() {
        val mark = draft.mark()
        draft.seal(); type("가[^1]")
        draft.forget(mark) { dropNote(it, "1") }
        assertEquals("가", text); assertFalse(draft.canUndo)
    }

    @Test fun `번호를 지웠다가 되돌리면 각주도 돌아온다`() {
        type("가[^1]"); draft.seal(); type("가")
        assertTrue(draft.page!!.footnotes.isEmpty())
        draft.undo(); assertEquals(listOf("1"), draft.page!!.footnotes.map { it.id })
    }

    @Test fun `글을 치는 사이 타임라인에서 옮긴 때와 순서는 뒤늦은 저장이 덮지 않는다`() {
        var shelf = start.copy(time = EventTime(312), order = 2)
        val d = PageDraft(shelf, CoroutineScope(Dispatchers.Unconfined), { clock }, { shelf }) { shelf = it; true }
        d.block("1", "1") { it.copy(text = "가나") }
        shelf = shelf.copy(time = EventTime(320), order = null); d.adopt(shelf); d.flush()
        assertEquals("가나", shelf.blocks[0].text); assertEquals(EventTime(320), shelf.time); assertEquals(null, shelf.order)
        d.adopt(shelf); assertEquals(EventTime(320), d.page!!.time)
        // 되돌려도 옮긴 것은 남는다.
        d.block("1", "1") { it.copy(text = "가나다") }; d.undo()
        assertEquals("가나", shelf.blocks[0].text); assertEquals(EventTime(320), shelf.time)
        // 여기서 고친 때는 여기 것이 이긴다.
        d.edit("@time") { it.copy(time = EventTime(400)) }; shelf = shelf.copy(time = EventTime(1)); d.flush()
        assertEquals(EventTime(400), shelf.time)
    }

    @Test fun `글을 치는 사이 다른 데서 바꾼 관계와 즐겨찾기를 뒤늦은 저장이 덮지 않는다`() {
        var shelf = start
        val d = PageDraft(shelf, CoroutineScope(Dispatchers.Unconfined), { clock }, { shelf }) { shelf = it; true }
        d.block("1", "1") { it.copy(text = "가나") }
        shelf = shelf.copy(favorite = true, subtitle = "다른 데서"); d.flush()
        assertEquals("가나", shelf.blocks[0].text); assertEquals("다른 데서", shelf.subtitle); assertTrue(shelf.favorite)
        // 화면도 저장한 것과 같다.
        assertEquals(shelf, d.page)
        // 목록에서만 바뀐 것이면 되돌릴 일이 남는다.
        d.block("1", "1") { it.copy(text = "가나다") }; shelf = shelf.copy(favorite = false); d.flush()
        assertFalse(shelf.favorite); assertTrue(d.canUndo); d.undo(); assertEquals("가나", shelf.blocks[0].text); assertFalse(shelf.favorite)
    }
}
