package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType

/**
 * 장마다 입력란을 기억한다(앱이 켜져 있는 동안 메모리에만).
 * 사이드 패널로 목적지를 바꾸면 쌓인 화면이 비워지므로, 쓰던 글 · 마지막 모드 · 마지막 화자를 여기에 둔다.
 */
internal object ComposerMemory {
    data class Memo(val mode: BlockType, val speaker: String?, val draft: String, val speakerChosen: Boolean)

    private val memos = mutableMapOf<String, Memo>()

    fun get(chapterId: String): Memo? = synchronized(memos) { memos[chapterId] }
    fun put(chapterId: String, memo: Memo) = synchronized(memos) { memos[chapterId] = memo }
}

/** 입력란 상태. 수정 중이면 [editing], 끼워 넣는 중이면 [insertAfter]. */
@Stable
internal class ComposerState(
    private val chapterId: String,
    initialMode: BlockType,
    initialSpeaker: String?,
    initialDraft: String,
    /** 사용자가 화자를 직접 골랐는지(아니면 기본값을 따라간다). */
    speakerChosen: Boolean,
) {
    var mode by mutableStateOf(initialMode)
        private set
    var speaker by mutableStateOf(initialSpeaker)
        private set
    var input by mutableStateOf(TextFieldValue(initialDraft, TextRange(initialDraft.length)))
        private set
    var editing by mutableStateOf<Block?>(null)
        private set
    var insertAfter by mutableStateOf<String?>(null)
        private set
    var speakerChosen by mutableStateOf(speakerChosen)
        private set
    /** 화자가 바뀐 횟수(링 한 번). 처음 열 때는 0. */
    var speakerSwitches by mutableIntStateOf(0)
        private set

    /** 수정을 시작하기 전 입력란(취소하면 되돌린다). */
    private var stash: Triple<BlockType, String?, TextFieldValue>? = null

    val canSend: Boolean get() = input.text.isNotBlank()

    fun setModeTo(m: BlockType) { mode = m; save() }

    fun setSpeakerTo(id: String?, byUser: Boolean = true) {
        if (speaker != id) { speaker = id; speakerSwitches++ }
        if (byUser) speakerChosen = true
        save()
    }

    /** 사용자가 아직 고르지 않았으면 기본 화자를 따라간다(링 없음). */
    fun adoptDefaultSpeaker(id: String?) {
        if (!speakerChosen && editing == null && speaker != id) { speaker = id; save() }
    }

    fun onFieldChange(v: TextFieldValue) { input = v; save() }

    /** 커서 자리에 글을 넣는다(문서 연결 `[[이름]]`). */
    fun insertAtCursor(token: String) {
        val t = input.text
        val start = input.selection.min.coerceIn(0, t.length)
        val end = input.selection.max.coerceIn(0, t.length)
        val next = t.substring(0, start) + token + t.substring(end)
        input = TextFieldValue(next, TextRange(start + token.length))
        save()
    }

    /** 블록 내용을 입력란으로 옮겨 와서 고친다. */
    fun beginEdit(block: Block) {
        if (editing == null) stash = Triple(mode, speaker, input)
        insertAfter = null
        editing = block
        mode = block.type
        if (block.type == BlockType.Dialogue && speaker != block.speaker) { speaker = block.speaker; speakerSwitches++ }
        input = TextFieldValue(block.text, TextRange(block.text.length))
    }

    /** 수정 끝(보냄 또는 취소): 쓰던 글 · 모드 · 화자를 되돌린다. */
    fun endEdit() {
        val s = stash
        editing = null
        stash = null
        if (s != null) {
            mode = s.first
            if (speaker != s.second) { speaker = s.second; speakerSwitches++ }
            input = s.third
        }
        save()
    }

    fun beginInsertAfter(blockId: String) {
        if (editing != null) endEdit()
        insertAfter = blockId
    }

    fun moveInsertAnchor(blockId: String?) { insertAfter = blockId }

    fun clearText() { input = TextFieldValue(""); save() }

    private fun save() {
        if (editing != null) return
        ComposerMemory.put(chapterId, ComposerMemory.Memo(mode, speaker, input.text, speakerChosen))
    }
}
