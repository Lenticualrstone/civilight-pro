package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.ScrollMark
import app.civilight.pro.core.data.SessionStore
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category

/** 한 장을 쓰는 손. 입력 막대([pen])의 것을 저장소에 넣고, 쓰던 글과 보던 자리를 기억한다. */
@Stable
internal class Writer(private val store: ProjectStore, private val session: SessionStore, val chapterId: String, private val notice: CvNotice) {
    val pen = ComposerState()

    /** 막 보냈거나 옮긴 블록: 목록이 바뀐 뒤 따라가고 빛을 켜는 데 한 번 쓴다. */
    var sent: String? = null
    /** 올라오는 움직임을 아직 하지 않은 새 블록. */
    var fresh: String? = null
    /** 보낼 때 맨 아래를 보고 있었는가. */
    var trailing = true
    var atEnd: () -> Boolean = { true }
    /** 블록 id → 테두리 빛을 켠 횟수. */
    val lights = mutableStateMapOf<String, Int>()
    /** 대사가 아니게 된 블록의 화자. 자료층이 지워도 다시 대사로 바꿀 때 돌려준다. */
    private val spoke = HashMap<String, String>()

    private val asideKey = "$chapterId+new"
    private fun blocks(): List<Block> = store.blocks(chapterId).value
    fun block(id: String): Block? = blocks().firstOrNull { it.id == id }
    fun indexOf(id: String): Int = blocks().indexOfFirst { it.id == id }
    fun live(id: String): Boolean = store.page(id)?.let { !it.archived && it.kind == Category.Character } == true

    fun light(id: String) { lights[id] = (lights[id] ?: 0) + 1 }

    // ── 쓰던 글 ──
    fun restore() {
        val empty = blocks().isEmpty()
        val d = session.draft(chapterId)
        if (d == null && empty) pen.turn(BlockType.Scene)
        pen.restore(d, session.draft(asideKey), ::block)
    }

    fun remember() {
        session.setDraft(chapterId, pen.draft())
        session.setDraft(asideKey, pen.keptDraft())
    }

    /** null = 맨 아래. */
    fun look(mark: ScrollMark?) = session.setScroll(chapterId, mark)

    // ── 보내기 ──
    /** 새 글이면 넣고, 편집 중이면 고쳐 넣는다. */
    fun send() {
        if (pen.editing != null) { finish(); return }
        val text = pen.input.text.trim()
        if (text.isEmpty() || store.readOnly) return
        val speaker = if (pen.mode == BlockType.Dialogue) pen.speaker?.takeIf(::live) else null
        val after = pen.after?.takeIf { block(it) != null }
        trailing = atEnd()
        val b = store.addBlock(chapterId, pen.mode, text, speaker, after)
        pen.sent(b.id)
        fresh = b.id
        sent = b.id
        remember()
    }

    // ── 편집 ──
    fun begin(b: Block) {
        if (store.readOnly || pen.editing?.id == b.id) return
        leaveEdit()
        pen.begin(block(b.id) ?: return)
        remember()
    }

    private fun result(): Block? = pen.editing?.let { edited(it, pen.input.text, pen.speaker?.takeIf(::live)) }

    /**
     * 고친 글을 저장소에. 비웠거나 원래대로 돌려놓았으면 원래 글로. 편집은 이어진다(앱이 잠깐 뒤로 갈 때) — 여러 번 불려도 된다.
     * 저장하지 못했으면 false.
     */
    fun saveEdit(): Boolean {
        val from = pen.editing ?: return true
        val next = result() ?: from
        return block(from.id).let { it == null || it == next } || store.updateBlock(chapterId, next)
    }

    /** 「편집 완료」. */
    fun finish() {
        val from = pen.editing ?: return
        val changed = result() != null
        if (!saveEdit()) return
        pen.end()
        remember()
        if (changed) light(from.id)
    }

    /** 완료를 누르지 않고 떠날 때: 고친 글로 저장하고, 되돌릴 길을 남긴다. */
    fun leaveEdit() {
        val from = pen.editing ?: return
        val changed = result() != null
        val saved = saveEdit()
        // 저장하지 못했으면 편집을 끝내지 않는다 — 고친 글이 쓰던 글로 남는다.
        if (saved) pen.end()
        remember()
        if (saved && changed) notice.show("고친 ${from.type.label()} 저장됨", "되돌리기") { store.updateBlock(chapterId, from) }
    }

    fun cancel() {
        val from = pen.editing ?: return
        if (block(from.id).let { it != null && it != from }) store.updateBlock(chapterId, from)
        pen.end()
        remember()
    }

    // ── 블록 ──
    fun turn(b: Block, type: BlockType) {
        val now = block(b.id) ?: return
        now.speaker?.let { spoke[now.id] = it }
        val speaker = if (type == BlockType.Dialogue) voiceFor(now, blocks(), spoke[now.id], pen.speaker, ::live) else now.speaker
        store.updateBlock(chapterId, now.copy(type = type, speaker = speaker))
    }

    fun voice(b: Block, speaker: String) { block(b.id)?.let { if (it.speaker != speaker) store.updateBlock(chapterId, it.copy(speaker = speaker)) } }

    fun move(id: String, to: Int): Boolean {
        val from = blocks().indexOfFirst { it.id == id }
        if (from < 0 || from == to || !store.moveBlock(chapterId, id, to)) return false
        notice.show("${block(id)?.type?.label() ?: "블록"} 옮김", "되돌리기") { store.moveBlock(chapterId, id, from) }
        return true
    }
}
