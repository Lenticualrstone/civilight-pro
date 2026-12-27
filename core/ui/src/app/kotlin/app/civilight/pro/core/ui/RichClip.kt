package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.ui.CompositionLocalProvider

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Seg

/*
 * 앱의 글을 복사하고 붙이는 규칙. 글 속의 기호(`[[page:…]]` · `[^1]` · `**`)는 앱 밖으로 나가지 않고,
 * 앱 안에서 붙일 때는 원문으로 되돌려 링크와 각주를 잃지 않는다.
 */

/** 위첨자 숫자: 12 → ¹². */
fun superscript(n: Int): String = n.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")

/**
 * 밖으로 나가는 글: 링크는 보이는 이름, 각주는 위첨자 번호(나란하면 쉼표), 서식 기호는 뺀다. [number]가 null인 각주는 뺀다.
 * [literal] = 서식을 쓰지 않는 글(원고): 「안녕~~」 · 「*속삭임*」의 기호는 쓴 그대로의 글이므로 링크만 바꾼다.
 */
fun outgoing(raw: String, name: (String) -> String?, number: (String) -> Int?, literal: Boolean = false): String {
    var note = false
    return WikiText.parse(raw).joinToString("") { s ->
        if (literal && s !is Seg.Link) return@joinToString raw.substring(s.srcStart, s.srcEnd)
        when (s) {
            is Seg.Hidden -> ""
            is Seg.Plain -> { note = false; s.text }
            is Seg.Link -> { note = false; s.label ?: when (val r = s.ref) { is WikiText.Ref.ById -> name(r.id).orEmpty(); is WikiText.Ref.ByTitle -> r.title } }
            is Seg.Note -> number(s.id)?.let { n -> (if (note) "," else "") + superscript(n) }.orEmpty().also { if (it.isNotEmpty()) note = true }
        }
    }
}

/** 마지막으로 앱에서 복사한 것: 원문 · 그때 내보낸 글 · 복사한 페이지나 메모(원고면 null). [literal] = 서식을 쓰지 않는 글에서 왔다. */
internal class Copied(val raw: String, val out: String, val page: String?, val literal: Boolean = false)

/**
 * 붙일 글 [text]를 [page](원고면 null)에 넣을 원문으로. 앱에서 마지막으로 복사한 그대로일 때만 되돌린다.
 * 같은 페이지거나 서식을 쓰지 않는 글(원고)에서 온 것이면 그대로, 다른 페이지 · 메모면 각주 번호를 빼고, 원고면 서식 기호까지 뺀다. 링크는 어디서나 산다.
 */
internal fun incoming(text: String, held: Copied?, page: String?): String = when {
    held == null || text != held.out -> text
    held.literal || page != null && page == held.page -> held.raw
    else -> {
        val kept = ArrayList<Seg>()
        for (s in WikiText.parse(held.raw)) when {
            s is Seg.Note || (page == null && s is Seg.Hidden) -> Unit
            // 각주만 감싸던 서식은 짝째로 사라진다(빈 짝은 기호가 글에 드러난다).
            s is Seg.Hidden && (kept.lastOrNull() as? Seg.Hidden)?.mark == s.mark -> kept.removeAt(kept.lastIndex)
            else -> kept += s
        }
        kept.joinToString("") { held.raw.substring(it.srcStart, it.srcEnd) }
    }
}

private var held: Copied? = null

private class RichBoard(val base: Clipboard, private val get: (String) -> String, private val put: (String) -> String) : Clipboard by base {
    override suspend fun getClipEntry(): ClipEntry? {
        val entry = base.getClipEntry() ?: return null
        val text = clipText(entry) ?: return entry
        val raw = get(text)
        return if (raw == text) entry else plainTextClip("글", raw)
    }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val raw = clipEntry?.let(::clipText) ?: return base.setClipEntry(clipEntry)
        val out = put(raw)
        base.setClipEntry(if (out == raw) clipEntry else plainTextClip("글", out))
    }
}

/**
 * 이 안의 입력란은 위의 규칙으로 복사하고 붙인다. [page] = 지금 적는 페이지나 메모의 id, 원고는 null.
 * [plain]이면 어느 쪽도 바꾸지 않는다(제목처럼 기호를 담지 않는 칸). [whole] = 복사한 조각의 서식 짝을 맞춘 것. [literal] = 서식을 쓰지 않는 글(원고).
 */
@Composable
fun RichClipboard(page: String?, name: (String) -> String?, number: (String) -> Int? = { null }, plain: Boolean = false, whole: (String) -> String = { it }, literal: Boolean = false, content: @Composable () -> Unit) {
    val outer = LocalClipboard.current
    val base = (outer as? RichBoard)?.base ?: outer
    val names by rememberUpdatedState(name)
    val numbers by rememberUpdatedState(number)
    val pairs by rememberUpdatedState(whole)
    val board = remember(base, page, plain, literal) {
        if (plain) RichBoard(base, { it }) { held = null; it }
        else RichBoard(base, { incoming(it, held, page) }) { cut -> val raw = pairs(cut); outgoing(raw, { names(it) }, { numbers(it) }, literal).also { held = Copied(raw, it, page, literal) } }
    }
    CompositionLocalProvider(LocalClipboard provides board, content = content)
}
