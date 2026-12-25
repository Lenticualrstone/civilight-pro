package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** 접거나 펴거나 앱이 되살아나도 이어질 것. */
@Stable
internal class Kept(list: Boolean = false, picked: String? = null, line: String? = null, from: String? = null, to: String? = null, label: String = "", way: Way = Way.Both, renaming: Boolean = false, writing: String? = null, draft: String = "", focused: Boolean = false, old: String = "", listed: Boolean = false, base: String = "") {
    /** 리스트로 보는 중. */
    var list by mutableStateOf(list)
    /** 리스트의 줄을 눌러 판으로 옴: 뒤로 한 번이면 리스트의 그 줄로 돌아간다. 판에서 다른 일을 하면 잊는다. */
    var listed = listed
    /** 고른 카드 · 고른 선. 둘 가운데 하나만. */
    var picked by mutableStateOf(picked)
    var line by mutableStateOf(line)
    /** 강조한 선. 리스트에서 고른 것은 메뉴 없이 강조만. */
    var lit by mutableStateOf(line)
    /** 잇는 중: 어디서([from]) 어디로([to] — 정해지면 관계 시트). */
    var from by mutableStateOf(from)
    var to by mutableStateOf(to)
    var label by mutableStateOf(label)
    var way by mutableStateOf(way)
    /** 고른 선의 이름을 고치는 중. */
    var renaming by mutableStateOf(renaming)
    /** 고치기 전의 이름(그만두면 돌아갈 것). */
    var old = old
    /** 글을 쓰는 중인 카드와 그 글. */
    var writing by mutableStateOf(writing)
    var draft by mutableStateOf(TextFieldValue(draft, TextRange(draft.length)))
    /** 그 카드에 마지막으로 읽었거나 적은 글. 저장소의 글이 이것과 다르면 다른 곳에서 고친 것이다. */
    var base = base
    /** 부른 화면이 가리킨 페이지로 이미 갔는지. */
    var focused = focused

    companion object {
        val Keep: Saver<Kept, Any> = listSaver(
            { listOf(it.list, it.picked, it.line, it.from, it.to, it.label, it.way.name, it.renaming, it.writing, it.draft.text, it.focused, it.old, it.listed, it.base) },
            { Kept(it[0] as Boolean, it[1] as String?, it[2] as String?, it[3] as String?, it[4] as String?, it[5] as String, Way.valueOf(it[6] as String), it[7] as Boolean, it[8] as String?, it[9] as String, it[10] as Boolean, it.getOrNull(11) as String? ?: "", it.getOrNull(12) as Boolean? ?: false, it.getOrNull(13) as String? ?: it[9] as String) },
        )
    }
}
