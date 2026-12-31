package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.ui.imeTargetBottom
import kotlinx.coroutines.delay

/** 입력란 하나를 바깥(키보드 위 막대 · 이름 후보)에서 다루는 손잡이. */
internal class FieldHandle(
    val value: () -> TextFieldValue,
    /** 글과 커서를 바꾸고 적는다. [picked] = 바꾼 자리(원문 위치): 시트에 초점을 내주면 칸의 고름은 이미 풀려 있다. null이면 짝이 맞는 글이라 다듬지 않는다. */
    val set: (v: TextFieldValue, picked: TextRange?) -> Unit, val bringCursor: () -> Unit,
    /** 커서의 지금 자리(창 기준). */
    val cursorAt: () -> Rect? = { null },
    /** 적지 않고 글과 커서만 바꾸며 초점을 받는다(앞 블록과 합칠 때). */
    val land: (text: String, at: Int) -> Unit,
)

/** 글 속의 각주 번호 하나: 칸의 이름 · 각주 · 그 칸에서 몇 번째로 나온 것인지. */
internal data class NoteLit(val field: String, val id: String, val nth: Int = 0)

/** 각주를 다 적은 뒤 커서가 돌아갈 자리. 비워 두고 닫아 번호가 빠지면 [before], 아니면 [after]. */
internal class NoteBack(val field: String, val before: Int, val after: Int)

/** 키보드 위 막대의 자리에서 적는 각주. [fresh] = 막 넣은 것(비워 두고 닫으면 번호까지 사라진다), [lit] = 본문의 그 번호(없을 수 있다). */
internal class NoteEdit(val id: String, val fresh: Boolean, val lit: NoteLit?, val back: NoteBack?, val mark: Any? = null) { val field = NoteField + id }

/** 각주를 적는 칸의 이름 앞머리. */
internal const val NoteField = "@note:"

/** 다음에 커서를 둘 자리. [at]이 null이면 글의 끝. */
internal class Want(val field: String, val at: Int?)

/**
 * 페이지 한 장의 커서와 떠 있는 것. 칸의 이름은 블록의 글이면 블록 id, 그 밖은 「블록 id:title」 「블록 id:source」,
 * 블록이 아니면 「@…」(제목 · 속성 · 각주). 키보드 위 막대는 블록의 칸에서만 나온다.
 */
@Stable
internal class EditorState {
    var active by mutableStateOf<String?>(null)
    /** 방금 줄 머리의 기호로 바꾼 블록: 바꾸기 전(적은 기호까지)과 커서. 글을 치거나 다른 칸으로 가면 잊는다. */
    internal var typed: Pair<PageBlock, Int>? = null
    var want by mutableStateOf<Want?>(null)
    /** 되돌리기를 여기서 끊는다. 페이지가 채운다. */
    internal var seal: () -> Unit = {}
    /** 이름 후보의 첫 줄을 고른다. 고를 것이 없으면 false. 후보 카드가 채운다. */
    internal var choose: () -> Boolean = { false }
    /** 마지막으로 커서를 놓은 때. */
    internal var landed = 0L
    /** 쓰던 칸이 방금 사라진 자리. 접고 펴며 속성이 다른 자리로 옮겨 가면 새 칸이 이것을 보고 이어받는다. */
    private var left: Pair<Want, Long>? = null

    fun leaving(field: String, at: Int) { left = Want(field, at) to System.currentTimeMillis() }
    fun arriving(field: String) {
        val (w, t) = left ?: return
        if (w.field != field) return
        left = null
        if (System.currentTimeMillis() - t < 400 && want == null) want = w
    }

    /** `[[` 뒤에 이름을 적는 중(후보 카드). */
    var asking by mutableStateOf<Asking?>(null)
    /** 커서의 자리(창 기준). 후보 카드가 이 아래나 위에 뜬다. */
    var caret by mutableStateOf(Rect.Zero)
    val fields = mutableStateMapOf<String, FieldHandle>()
    /** 눌러서 보이게 한 스포일러(칸 → 번호). 페이지를 떠나면 다시 가려진다. */
    val shown = mutableStateMapOf<String, Set<Int>>()
    /** 마지막으로 글을 고르고 있던 모습. 복사하거나 잘라 낼 때는 이미 고름이 풀린 뒤라 이것을 본다. */
    internal var lastPicked: TextFieldValue? = null

    /** 클립보드로 나가는 [raw](고른 원문)의 서식 짝을 맞춘다. 굵은 글의 가운데만 골라도 기호가 드러나지 않게. */
    fun whole(raw: String): String {
        for (v in listOfNotNull(handle?.value(), lastPicked)) {
            val s = v.selection
            if (!s.collapsed && s.max <= v.text.length && v.text.substring(s.min, s.max) == raw) return cutOut(v.text, s.min, s.max)
        }
        return raw
    }

    /** 비어 있어도 보일 선택 칸(인용의 출처 · 이미지의 설명). */
    var opened by mutableStateOf<String?>(null)

    // ── 각주 ──

    /** 지금 읽는 각주: 번호 곁의 풍선. */
    var reading by mutableStateOf<NoteLit?>(null)
    /** 지금 적는 각주: 키보드 위 막대의 자리. */
    var noting by mutableStateOf<NoteEdit?>(null)
    /** 목록에서 찾아간 번호. 잠깐 밝아진다. */
    var flash by mutableStateOf<NoteLit?>(null)
    /** 옅은 면을 깔 번호. */
    val lit: NoteLit? get() = reading ?: noting?.lit ?: flash
    /** [lit] 번호의 자리(창 기준: 좌우는 번호, 위아래는 그 줄). 그 번호를 그리는 칸이 알려 준다. */
    var litAt by mutableStateOf<Pair<NoteLit, Rect>?>(null)
    fun seatOf(l: NoteLit?): Rect? = litAt?.takeIf { it.first == l }?.second
    /** 각주를 읽거나 적는 동안 본문을 누르면 커서를 놓지 않고 닫기만 한다. */
    val guarded: Boolean get() = reading != null || noting != null
    /** 이름 후보 카드와 각주 막대의 자리(창 기준). 여기를 누른 것은 바깥 누름이 아니다. */
    internal var askAt = Rect.Zero
    internal var noteAt = Rect.Zero
    /** 키보드 위 막대와 각주 막대의 높이(창 끝의 여백은 뺀 것). 알림이 이 위에 뜬다. */
    internal var barTall by mutableIntStateOf(0)
    internal var noteTall by mutableIntStateOf(0)

    val block: String? get() = active?.takeIf { !it.startsWith("@") }?.substringBefore(':')
    val handle: FieldHandle? get() = active?.let { fields[it] }

    fun focus(field: String, at: Int? = null) { want = Want(field, at) }
    fun reveal(field: String, no: Int) { shown[field] = shown[field].orEmpty() + no }

    /** 막대와 시트가 글을 고칠 칸: 지금 칸, 시트에 초점이 넘어갔으면 마지막 칸. */
    fun seat(): Seat? = active?.let { f -> fields[f]?.value()?.selection?.let { Seat(f, it) } }

    /** [seat]의 고른 글(또는 커서 자리)을 [token]으로 바꾸고 그 뒤에 커서를 둔다. */
    fun put(seat: Seat, token: String) {
        val h = fields[seat.field] ?: return
        val v = h.value().text
        val a = seat.range.min.coerceIn(0, v.length)
        val b = seat.range.max.coerceIn(a, v.length)
        h.set(TextFieldValue(v.replaceRange(a, b, token), TextRange(a + token.length)), TextRange(a, b))
        // 고른 글이 서식의 한쪽만 물고 있었으면 칸이 짝을 맞추며 자리를 옮긴다.
        focus(seat.field, h.value().selection.end)
    }

    fun toggle(m: Mark) {
        val h = handle ?: return
        val v = h.value()
        if (v.selection.collapsed) return
        val (t, a, b) = WikiText.toggleMark(v.text, v.selection.min, v.selection.max, m)
        // 앞뒤로 친 글과 따로 되돌린다.
        seal()
        h.set(TextFieldValue(t, TextRange(a, b)), null)
        seal()
    }
}

/** 시트를 여는 순간의 칸과 고른 범위. */
internal class Seat(val field: String, val range: TextRange)

/** 접고 펴거나 앱이 다시 만들어져도 쓰던 칸과 커서로 돌아온다. */
@Composable
internal fun rememberEditor(id: String): EditorState = rememberSaveable(
    id, saver = listSaver<EditorState, Any?>({ e -> listOf(e.active, e.handle?.value()?.selection?.end) }, { l -> EditorState().apply { (l[0] as String?)?.takeIf { !it.startsWith(NoteField) }?.let { focus(it, l[1] as Int?) } } }),
) { EditorState() }

/**
 * 키보드를 내리면(뒤로) 쓰기를 마친 것으로 보고 커서도 거둔다. 물리 키보드처럼 처음부터 화면 키보드가 없었거나,
 * 접고 펴느라 잠깐 내려갔거나, 시트가 떠서 내려간 것은 그대로 둔다.
 */
@Composable
internal fun EndWithKeyboard(ed: EditorState, size: Any, end: () -> Unit) {
    val up = imeTargetBottom() > 0
    val overlay = LocalOverlay.current
    val done by rememberUpdatedState(end)
    val seen = remember { arrayOf(false, size) }
    LaunchedEffect(up, size) {
        val was = seen[0] as Boolean
        val same = seen[1] == size
        seen[0] = up
        seen[1] = size
        if (was && !up && same) {
            delay(250)
            // 막 커서를 놓았으면 키보드가 곧 다시 올라온다.
            if (ed.active != null && ed.want == null && !overlay.open && System.currentTimeMillis() - ed.landed > 800) done()
        }
    }
}

/**
 * 커서가 있는 줄을 보이는 자리의 띠 안에 둔다: 위 · 아래 끝에서 한 줄 안쪽.
 * 띠 안이면 움직이지 않고, 벗어나면 벗어난 만큼만 넘긴다.
 * [writing] = 글을 쓰는 중. 그때 [tall]보다 큰 것은 커서가 아니라 칸 전체이므로 따라가지 않는다(키보드가 오를 때 문단 끝까지 또 넘기지 않게).
 */
internal class CursorBand(private val line: Float, private val tall: Float = Float.MAX_VALUE, private val writing: () -> Boolean = { false }) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (size > tall && writing()) return 0f
        val top = line.coerceAtMost(containerSize / 4)
        val bottom = containerSize - top
        val end = offset + size
        return when {
            size > bottom - top -> if (offset > top) offset - top else if (end < bottom) end - bottom else 0f
            offset < top -> offset - top
            end > bottom -> end - bottom
            else -> 0f
        }
    }
}

internal val CursorLine = 28.dp
