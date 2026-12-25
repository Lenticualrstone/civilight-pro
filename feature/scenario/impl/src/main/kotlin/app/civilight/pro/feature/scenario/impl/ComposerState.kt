package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.format.WikiText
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
    /** 얼굴 셋 가운데 셋째 자리에 앉은 사람([stripOf]). */
    var third by mutableStateOf<String?>(null)
        private set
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
        val fixed = if (v.text == input.text) null else WikiText.normalizeEdit(input.text, v.text)?.takeIf { "[[" in input.text }
        input = if (fixed == null) v else TextFieldValue(fixed.first, TextRange(fixed.second))
    }

    /** 모드를 바꿔도 쓰던 글과 화자는 그대로. */
    fun turn(m: BlockType) { mode = m }

    fun speak(id: String?, voices: List<String> = emptyList()) {
        speaker = id
        chosen = true
        if (id != null && id !in voices.take(3)) third = id
    }

    /** 사람이 고르기 전에는 이 장의 화자를 따라간다. */
    fun suggest(id: String?) { if (!chosen && editing == null && id != null) speaker = id }

    /** 없어진 인물이 화자로 남지 않게. */
    fun forget(live: (String) -> Boolean) {
        if (speaker?.let(live) == false) { speaker = null; chosen = false }
        if (third?.let(live) == false) third = null
        kept?.let { k -> if (k.speaker?.let(live) == false) kept = k.copy(speaker = null) }
    }

    /** 커서 자리에 글을 넣는다(페이지 링크). */
    fun insert(token: String) {
        val t = input.text
        val a = input.selection.min.coerceIn(0, t.length)
        val b = input.selection.max.coerceIn(0, t.length)
        input = TextFieldValue(t.substring(0, a) + token + t.substring(b), TextRange(a + token.length))
    }

    fun begin(b: Block) {
        if (editing == null) kept = Kept(input, mode, speaker, after)
        after = null
        editing = b
        mode = b.type
        if (b.type == BlockType.Dialogue) speaker = b.speaker
        input = TextFieldValue(b.text, TextRange(b.text.length))
    }

    /** 편집을 끝내고 쓰던 새 글로 돌아간다. */
    fun end() {
        if (editing == null) return
        editing = null
        val k = kept ?: Kept(TextFieldValue(""), mode, speaker, null)
        kept = null
        input = k.input; mode = k.mode; speaker = k.speaker; after = k.after
    }

    fun insertAfter(id: String?) { after = id }

    /** 보낸 뒤: 글만 비우고 모드와 화자는 그대로. */
    fun sent(id: String) {
        input = TextFieldValue("")
        if (after != null) after = id
    }

    /** 지워진 블록을 가리키지 않게. */
    fun prune(alive: (String) -> Boolean) {
        if (editing?.let { alive(it.id) } == false) end()
        if (after?.let(alive) == false) after = null
        kept?.let { k -> if (k.after?.let(alive) == false) kept = k.copy(after = null) }
    }

    // ── 앱을 껐다 켜도 남는 것 ──

    fun draft(): Draft = Draft(input.text, mode, speaker, editing?.id, after, input.selection.end)

    /** 편집하는 동안 옆에 둔 새 글. */
    fun keptDraft(): Draft? = kept?.let { Draft(it.input.text, it.mode, it.speaker, null, it.after, it.input.selection.end) }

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
        if (d.speaker != null) { speaker = d.speaker; chosen = true }
        if (editing == null) after = d.after?.takeIf { block(it) != null }
    }
}
