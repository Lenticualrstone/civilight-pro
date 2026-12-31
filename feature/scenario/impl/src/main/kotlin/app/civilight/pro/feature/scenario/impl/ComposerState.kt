package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType

/**
 * 입력 막대가 들고 있는 것: 쓰던 글 · 모드 · 화자, 편집 중인 블록, 끼울 자리.
 * 편집을 시작하면 쓰던 새 글은 옆에 두었다가([kept]) 편집이 끝나면 돌려준다.
 */
@Stable
internal class ComposerState(mode: BlockType = BlockType.Dialogue) {
    var input by mutableStateOf(TextFieldValue(""))
        private set
    var mode by mutableStateOf(mode)
        private set
    var speaker by mutableStateOf<String?>(null)
        private set
    /** 얼굴 줄에 앉은 사람들([rowOf]). 그리는 쪽이 적는다 — 모드나 막대가 바뀌었다 돌아와도 차례가 그대로다. */
    var seated: List<String> = emptyList()
    /** 고치기 전의 블록. 취소와 되돌리기는 이것으로 돌아간다. */
    var editing by mutableStateOf<Block?>(null)
        private set
    /** 이 블록 아래에 추가. null이면 맨 끝. */
    var after by mutableStateOf<String?>(null)
        private set

    private data class Kept(val input: TextFieldValue, val mode: BlockType, val speaker: String?, val after: String?)
    private var kept: Kept? = null
    private var chosen = false

    fun onInput(v: TextFieldValue) {
        val fixed = if (v.text == input.text) null else mended(input.text, input.selection, v.text, v.selection.end)
        input = if (fixed == null) v else TextFieldValue(fixed.first, TextRange(fixed.second))
    }

    /** 모드를 바꿔도 쓰던 글과 화자는 그대로. */
    fun turn(m: BlockType) { mode = m }

    fun speak(id: String?) {
        speaker = id
        if (editing == null) chosen = true
    }

    /** 사람이 고르기 전에는 이 장의 화자를 따라간다. */
    fun suggest(id: String?) {
        if (chosen || id == null) return
        if (editing == null) speaker = id else kept = kept?.copy(speaker = id)
    }

    /** 없어진 인물이 화자로 남지 않게. 편집하는 블록의 원래 화자는 그대로 둔다(인물을 복원하면 돌아오도록). */
    fun forget(live: (String) -> Boolean) {
        if (speaker != editing?.speaker && speaker?.let(live) == false) { speaker = null; chosen = false }
        kept?.let { k -> if (k.speaker?.let(live) == false) kept = k.copy(speaker = null) }
    }

    /** 커서 자리에 글을 넣는다(페이지 링크). */
    fun insert(token: String) {
        val t = input.text
        val a = input.selection.min.coerceIn(0, t.length)
        val b = input.selection.max.coerceIn(0, t.length)
        input = TextFieldValue(t.substring(0, a) + token + t.substring(b), TextRange(a + token.length))
    }

    /** [at] = 커서를 둘 자리(누른 글자). null이면 글 끝. */
    fun begin(b: Block, at: Int? = null) {
        if (editing == null) kept = Kept(input, mode, speaker, after)
        after = null
        editing = b
        mode = b.type
        if (b.type == BlockType.Dialogue) speaker = b.speaker
        input = TextFieldValue(b.text, TextRange((at ?: b.text.length).coerceIn(0, b.text.length)))
    }

    /** 고치고 있는 줄을 또 눌렀다: 화면의 글과 쥔 글이 같을 때만 그 글자로. */
    fun aim(at: Int, seen: String) { if (input.text == seen) input = input.copy(selection = TextRange(at.coerceIn(0, seen.length))) }

    /** 편집 중인 블록이 다른 곳에서 바뀌었다: 종류와 화자를 맞추고, 고치지 않은 글이면([text]) 글도 새것으로. 커서는 되도록 그 자리. */
    fun follow(b: Block, voice: String?, text: String?) {
        if (editing?.id != b.id) return
        if (editing?.type != b.type) mode = b.type
        editing = b
        if (b.type == BlockType.Dialogue) speaker = voice
        if (text != null && text != input.text) input = TextFieldValue(text, TextRange(input.selection.end.coerceAtMost(text.length).let { if (it == input.text.length) text.length else it }))
    }

    /** 편집을 끝내고 쓰던 새 글로 돌아간다. */
    fun end() {
        if (editing == null) return
        editing = null
        val k = kept ?: Kept(TextFieldValue(""), mode, speaker, null)
        kept = null
        input = k.input; mode = k.mode; speaker = k.speaker; after = k.after
    }

    /** 취소한 편집을 다시 열었다: 버렸던 글과 화자를 돌려준다. */
    fun regain(text: TextFieldValue, voice: String?) {
        input = text.copy(composition = null)
        if (mode == BlockType.Dialogue) speaker = voice
    }

    fun insertAfter(id: String?) { after = id }

    /** 보낸 뒤: 글을 비우고 끼울 자리를 걷는다(한 번 넣으면 끝). 모드와 화자는 그대로. */
    fun sent() {
        input = TextFieldValue("")
        after = null
    }

    /** 막 거두어 온 글. 손대지 않은 동안의 Ctrl + Z는 입력란에 넘기지 않는다 — 입력란은 이 글을 넣은 줄 몰라 더 옛 글로 덮는다. */
    private var retaken: String? = null
    val untouched: Boolean get() = editing == null && input.text.isNotEmpty() && input.text == retaken

    /** 보냈던 것을 도로 입력란에. */
    fun retake(b: Block, below: String?) {
        input = TextFieldValue(b.text, TextRange(b.text.length))
        retaken = b.text
        mode = b.type
        if (b.type == BlockType.Dialogue) speak(b.speaker)
        after = below
    }

    /** 지워진 블록을 가리키지 않게. */
    fun prune(alive: (String) -> Boolean) {
        if (editing?.let { alive(it.id) } == false) end()
        if (after?.let(alive) == false) after = null
        kept?.let { k -> if (k.after?.let(alive) == false) kept = k.copy(after = null) }
    }

    // ── 앱을 껐다 켜도 남는 것 ──
    // 화자는 사람이 고른 것만 적는다. 따라가던 화자를 적으면 되살린 뒤로 이 장의 화자를 따라가지 않는다.

    fun draft(): Draft = Draft(input.text, mode, speaker.takeIf { chosen || editing != null }, editing?.id, after, input.selection.end)

    /** 편집하는 동안 옆에 둔 새 글. */
    fun keptDraft(): Draft? = kept?.let { Draft(it.input.text, it.mode, it.speaker.takeIf { _ -> chosen }, null, it.after, it.input.selection.end) }

    fun restore(now: Draft?, aside: Draft?, block: (String) -> Block?) {
        val edit = now?.editing?.let(block)
        if (edit != null) {
            if (aside != null) load(aside, block)
            begin(edit)
            load(now, block)
        } else if (now != null) {
            // 편집하던 블록이 없어졌으면 옆에 둔 새 글을 먼저 돌려주고, 그것도 비었으면 고치던 글을 새 글로 남긴다.
            load(if (now.editing != null && !aside?.text.isNullOrBlank()) aside else now, block)
        }
    }

    private fun load(d: Draft, block: (String) -> Block?) {
        input = TextFieldValue(d.text, TextRange(d.cursor.coerceIn(0, d.text.length)))
        d.type?.let { mode = it }
        if (d.speaker != null) { speaker = d.speaker; if (editing == null) chosen = true }
        if (editing == null) after = d.after?.takeIf { block(it) != null }
    }
}
