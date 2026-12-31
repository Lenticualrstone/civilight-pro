package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvConfirm
import app.civilight.pro.core.designsystem.CvNotice
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.OnFlush
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 페이지를 고르면 하는 일(본문의 링크 · 속성의 값 · 관계의 상대). */
internal class PagePick(val title: String, val seat: Seat? = null, /** 고른 글을 이름표로 남긴다. */ val keep: Boolean = false, val prop: Int? = null, val replace: String? = null, val tie: Boolean = false)

/** 이미지 넣기: 새 블록([after] 아래) · 있는 블록의 그림 바꾸기 · 다시 자르기. */
internal class ImageAsk(val after: String?, val block: String?, val recrop: String?)

/** 블록 메뉴. [turn]이면 전환만(키보드 위 막대에서 연 것). */
internal class BlockMenu(val id: String, val turn: Boolean)

/**
 * 페이지 한 장에서 하는 일들과 떠 있는 것. 화면은 그리기만 하고, 고치는 규칙은 여기를 지난다.
 * 모든 고침은 [draft]를 지나므로 「되돌리기」로 차례로 되돌아간다.
 */
@Stable
internal class PageDesk(val store: ProjectStore, val id: String, val note: Boolean, val draft: PageDraft, val ed: EditorState, private val confirm: CvConfirm, private val notice: CvNotice, copy: AppCopy) {
    /** 용어 설정을 바꾸면 따라 바뀐다. */
    internal var copy = copy

    val env = BlockEnv(store, draft, ed, note)
    val page: WikiPage? get() = draft.page

    // ── 떠 있는 것(한 번에 하나) ──
    var menu by mutableStateOf<BlockMenu?>(null)
    var adding by mutableStateOf<String?>(null)
    var pick by mutableStateOf<PagePick?>(null)
    var propEdit by mutableStateOf<Int?>(null)
    var propAdd by mutableStateOf(false)
    var time by mutableStateOf(false)
    var line by mutableStateOf<LineAsk?>(null)
    var tie by mutableStateOf<TieEdit?>(null)
    var type by mutableStateOf(false)
    var portrait by mutableStateOf(false)
    var image by mutableStateOf<ImageAsk?>(null)
    var color by mutableStateOf<ColorPick?>(null)
    var colorShown by mutableStateOf<String?>(null)
    var enlarge by mutableStateOf<String?>(null)

    /** 커서를 거두고 키보드를 내린다. 화면이 채운다. */
    internal var end: () -> Unit = {}

    /** 화면을 떠났는지. 떠난 뒤의 「되돌리기」는 저장소의 지금 페이지를 고친다. */
    internal var gone = false
    /** 이 페이지에서 뺀 그림. 되돌릴 수 있는 동안은 남겨 두고, 떠난 뒤에 쓰는 곳이 없으면 지운다. */
    internal val dropped = LinkedHashSet<String>()
    /** 블록이나 각주를 지우고 마지막으로 띄운 「되돌리기」 알림의 표. */
    private var undo: Any? = null

    /** 지운 것을 되돌릴 알림이 걷힐 때까지 기다린다. 그림 파일과 비운 메모는 그 뒤에 치운다. */
    internal suspend fun awaitUndoGone() = awaitGone(undo) { notice.current }

    private fun change(edit: (WikiPage) -> WikiPage) { if (!gone) draft.edit(change = edit) else store.page(id)?.let { store.updatePage(edit(it)) } }

    // 시트가 물러나는 동안 한 번 더 눌린 것은 아래의 「지금 떠 있는가」에서 걸러진다(속성이 둘 생기거나 이웃이 지워지지 않게).

    // ── 블록 ──

    /** 지금 블록(없으면 맨 끝) 아래에 넣는다. 지금 블록이 빈 텍스트면 그 자리를 바꾼다. */
    fun insert(type: String, after: String?, image: String? = null, color: Long? = null) {
        val blocks = page?.blocks ?: return
        val i = blocks.indexOfFirst { it.id == after }
        val here = blocks.getOrNull(if (i >= 0) i else blocks.lastIndex)
        val swap = here != null && here.isBare && here.shownType == PageBlock.Paragraph && !(note && here === blocks.first() && type != PageBlock.Paragraph)
        val made = PageBlock(
            if (swap) here!!.id else Ids.pageBlock(), type, image = image, color = color,
            kind = PageBlock.Memo.takeIf { type == PageBlock.Callout }, scope = PageBlock.ScopePage.takeIf { type == PageBlock.Node },
        )
        val next = blocks.toMutableList()
        if (swap) next[blocks.indexOf(here)] = made else next.add(if (i >= 0) i + 1 else blocks.size, made)
        if (next != blocks) draft.blocks { next }
        when (type) {
            PageBlock.Image, PageBlock.Node -> Unit
            PageBlock.Swatch -> ed.focus("${made.id}:title")
            else -> ed.focus(made.id, 0)
        }
    }

    /** 「블록 추가」에서 고른 것. 이미지와 색상은 고른 다음에 블록이 생긴다. */
    fun add(type: String) {
        val after = adding ?: return
        adding = null
        when (type) {
            PageBlock.Image -> image = ImageAsk(after, null, null)
            PageBlock.Swatch -> color = ColorPick(after.orEmpty(), null, true)
            else -> insert(type, after)
        }
    }

    fun turn(b: PageBlock, type: String) {
        val had = ed.block == b.id
        val next = turned(b, type)
        draft.block(b.id) { turned(it, type) }
        // 이름 · 출처가 글에 합쳐졌으면 커서가 있던 칸도 합친 글을 들어야 다음 글자에서 사라지지 않는다.
        if (next.text != b.text) draft.follow()
        if (had) ed.focus(b.id)
    }

    fun step(id: String, by: Int) { page?.blocks?.let { stepBlock(it, id, by) }?.let { next -> draft.blocks { next } } }

    /** 마지막 일을 되돌린다. 커서가 있던 블록이 함께 사라지면 이웃으로 옮겨 키보드가 내려가지 않는다. */
    fun undo() {
        val at = ed.block
        val was = page?.blocks.orEmpty()
        draft.undo()
        if (at != null) afterUndo(was, page?.blocks.orEmpty(), at)?.let { (id, spot) ->
            // 커서를 먼저 옮긴다: 쓰던 칸이 먼저 사라지면 키보드가 내려갔다 올라온다.
            page?.blocks?.firstOrNull { it.id == id }?.let { ed.fields[id]?.land?.invoke(it.text, spot) }
            ed.focus(id, spot)
        }
    }

    /** 옮긴 차례를 적는다. */
    fun order(ids: List<String>) {
        val now = page?.blocks ?: return
        val by = now.associateBy { it.id }
        val next = ids.mapNotNull(by::get)
        if (next.size == now.size && next != now) draft.blocks { next }
    }

    fun deleteBlock(b: PageBlock) {
        fun go() {
            val at = page?.blocks?.indexOfFirst { it.id == b.id } ?: return
            if (at < 0) return
            val was = page!!.blocks[at]
            val accent = page?.accent == b.id
            draft.edit { p -> p.copy(blocks = p.blocks.filter { it.id != b.id }, accent = p.accent?.takeIf { it != b.id }) }
            was.image?.let(dropped::add)
            if (!b.isBare) {
                notice.show("${blockName(b.shownType, copy)} 삭제됨", "되돌리기") {
                    change { p -> if (p.blocks.any { it.id == was.id }) p else p.copy(blocks = p.blocks.toMutableList().apply { add(at.coerceAtMost(size), was) }, accent = if (accent) was.id else p.accent) }
                }
                undo = notice.current
            }
        }
        if (b.isBare) { go(); return }
        val words = WikiPlain(b.title.orEmpty().ifBlank { b.text }) { store.page(it)?.title }.replace('\n', ' ').trim()
        val name = blockName(b.shownType, copy) + if (words.isEmpty()) "" else " 「${if (words.length > 16) words.take(16) + "…" else words}」"
        confirm.ask("$name 삭제", "이 ${if (note) copy.memo else "페이지"}에서만 · 휴지통에 남지 않음", "삭제", danger = true) { go() }
    }

    fun imageDone(ask: ImageAsk, path: String) {
        val id = ask.block
        if (id == null) insert(PageBlock.Image, ask.after, image = path)
        else { page?.blocks?.firstOrNull { it.id == id }?.image?.takeIf { it != path }?.let(dropped::add); draft.block(id) { it.copy(image = path) } }
    }

    fun colorDone(ask: ColorPick, argb: Long) {
        if (ask.fresh) insert(PageBlock.Swatch, ask.id.ifEmpty { null }, color = argb) else draft.block(ask.id) { it.copy(color = argb) }
    }

    // ── 링크 ──

    /** 고르지 않고 닫으면 쓰던 자리로 돌아간다. */
    fun closePick() { val seat = pick?.seat; pick = null; seat?.let { ed.focus(it.field, it.range.max) } }

    /** 고른 페이지를 물었던 자리에 넣는다. */
    fun picked(p: WikiPage) {
        val ask = pick ?: return
        pick = null
        val seat = ask.seat
        when {
            ask.tie -> tie = TieEdit(p, null)
            ask.prop != null -> linkProp(ask.prop, p, ask.replace)
            seat != null -> {
                val over = if (ask.keep) ed.fields[seat.field]?.value()?.text?.let { it.substring(seat.range.min.coerceAtMost(it.length), seat.range.max.coerceAtMost(it.length)) }.orEmpty() else ""
                put(seat, if (over.isEmpty()) WikiText.linkToken(p.id) else linkOver(over, p.id, p.title) { store.page(it)?.title })
            }
        }
    }

    /** 글을 한 번에 되돌아가는 한 걸음으로 끼운다(앞뒤로 친 글과 묶이지 않게). */
    fun put(seat: Seat, token: String) { draft.seal(); ed.put(seat, token); draft.seal() }

    private fun linkProp(i: Int, p: WikiPage, replace: String?) = draft.edit { x ->
        x.copy(infobox = x.infobox.mapIndexed { k, f ->
            if (k != i) return@mapIndexed f
            val raw = f.raw()
            val token = WikiText.linkToken(p.id)
            val links = linksOnly(raw)
            val next = when {
                links != null && replace != null -> links.map { if (it == replace) p.id else it }.distinct().joinToString(", ") { WikiText.linkToken(it) }
                raw.isBlank() -> token
                links != null -> if (p.id in links) raw else "$raw, $token"
                else -> "${raw.trimEnd()} $token"
            }
            f.withRaw(next) { id -> if (id == p.id) p.title else store.page(id)?.title }
        })
    }

    // ── 각주 ──

    /** 커서 앞의 글자에 각주 번호를 붙이고, 키보드 위 막대의 자리에서 내용을 적는다. 한 번에 되돌아간다. */
    fun addNote() {
        val seat = ed.seat()?.takeIf { !it.field.startsWith("@") } ?: return
        val handle = ed.fields[seat.field] ?: return
        val made = nextFootnoteId(page ?: return)
        val token = WikiText.noteToken(made)
        val text = handle.value().text
        val at = seat.range.max.coerceAtMost(text.length)
        val spot = noteSpot(text, at)
        val mark = draft.mark()
        draft.seal()
        // 빈칸 뒤에 있던 커서는 그 빈칸 뒤에 남는다. 각주는 [followNotes]가 번호를 보고 만든다.
        handle.set(TextFieldValue(text.replaceRange(spot, spot, token), TextRange(at + token.length)), TextRange(spot))
        draft.seal()
        note(NoteEdit(made, true, NoteLit(seat.field, made), NoteBack(seat.field, at, at + token.length), mark))
    }

    private fun note(e: NoteEdit) {
        ed.reading = null
        ed.flash = null
        ed.noting = e
        ed.focus(e.field)
    }

    /** 번호를 누름: 그 곁에 풍선. 같은 번호를 다시 누르면 닫는다. */
    fun readNote(field: String, s: Spot.Note) {
        val lit = NoteLit(field, s.id, s.nth)
        if (ed.reading == lit) { ed.reading = null; return }
        closeNote(back = false)
        ed.flash = null
        ed.reading = lit
    }

    /** 있는 각주를 적는다(풍선이나 목록의 글을 누름). 쓰던 문장이 있었으면 다 적은 뒤 그 자리로 돌아간다. */
    fun writeNote(id: String) {
        val lit = ed.reading?.takeIf { it.id == id } ?: page?.blocks?.let { firstNoteField(it, id) }?.let { NoteLit(it, id) }
        closeNote(back = false)
        val seat = ed.seat()?.takeIf { ed.block != null }
        note(NoteEdit(id, false, lit, seat?.let { NoteBack(it.field, it.range.max, it.range.max) }))
    }

    /** 목록의 번호를 누름: 본문의 그 번호로 넘기고 잠깐 밝힌다. 화면이 [seek]를 보고 넘긴다. */
    fun seekNote(id: String) {
        val field = page?.blocks?.let { firstNoteField(it, id) } ?: return
        closeNote(back = false)
        ed.reading = null
        ed.flash = NoteLit(field, id)
        seek = NoteSeek(ed.flash!!)
    }

    var seek by mutableStateOf<NoteSeek?>(null)

    fun saveNote(id: String, body: String) = draft.edit("$NoteField$id") { p ->
        p.copy(footnotes = if (p.footnotes.any { it.id == id }) p.footnotes.map { if (it.id == id) it.copy(body = body) else it } else p.footnotes + Footnote(id, body))
    }

    /** 다 적음. 저장은 이미 되어 있다. 막 넣은 것이 비어 있으면 번호까지 없던 일로 한다. [back]이면 쓰던 문장으로 커서를 돌려준다. */
    fun closeNote(back: Boolean = true) {
        val now = ed.noting ?: return
        ed.noting = null
        val empty = now.fresh && page?.footnotes?.firstOrNull { it.id == now.id }?.body.isNullOrBlank()
        if (empty) draft.forget(now.mark) { dropNote(it, now.id) }
        val to = now.back
        if (back && to != null) ed.focus(to.field, if (empty) to.before else to.after) else if (back) end()
    }

    fun deleteNote(id: String) {
        if (ed.noting?.id != id) return
        val p = page ?: return
        val body = p.footnotes.firstOrNull { it.id == id }?.body.orEmpty()
        val n = noteNumbers(p.blocks)[id]
        fun go() {
            val was = page ?: return
            val to = ed.noting?.back
            val at = to?.let { ed.fields[it.field]?.value()?.text?.take(it.after)?.replace(WikiText.noteToken(id), "")?.length }
            ed.noting = null
            draft.edit { dropNote(it, id) }
            if (to != null && at != null) ed.focus(to.field, at) else end()
            notice.show("각주 삭제됨", "되돌리기") {
                // 그사이 본문을 고쳤으면 번호를 되돌려 둘 자리를 알 수 없으므로 내용만 되살린다.
                change { now -> if (now.blocks == dropNote(was, id).blocks) now.copy(blocks = was.blocks, footnotes = was.footnotes) else if (now.footnotes.any { it.id == id }) now else now.copy(footnotes = now.footnotes + Footnote(id, body)) }
            }
            undo = notice.current
        }
        val only = "이 ${if (note) copy.memo else "페이지"}에서만"
        if (body.isBlank()) go()
        else if (n != null) confirm.ask("각주 $n 삭제", "본문의 번호도 함께 · $only", "삭제", danger = true) { go() }
        else confirm.ask("각주 삭제", "본문에 없는 각주 · $only", "삭제", danger = true) { go() }
    }

    // ── 글 아래의 빈자리 ──

    /** 빈자리를 눌러 만든 빈 블록. 그대로 떠나면 치운다. */
    internal var spare: String? = null

    /** 마지막 글의 끝에 커서. 마지막이 글 블록이 아니면 빈 블록을 하나 둔다. */
    fun writeAtEnd() {
        val last = (page ?: return).blocks.lastOrNull()
        if (last?.isText == true) { ed.focus(last.id); return }
        val made = textBlock()
        // 아직 한 일이 없으므로 되돌리기에 넣지 않는다.
        draft.flag { it.copy(blocks = it.blocks + made) }
        spare = made.id
        ed.focus(made.id, 0)
    }

    fun dropSpare() {
        val id = spare ?: return
        spare = null
        if (page?.blocks?.any { it.id == id && it.isBare && it.shownType == PageBlock.Paragraph } == true) draft.flag { p -> p.copy(blocks = p.blocks.filter { it.id != id }) }
    }

    // ── 속성 ──

    fun addProp(name: String) {
        if (!propAdd) return
        propAdd = false
        val at = page?.infobox?.size ?: return
        draft.edit { it.copy(infobox = it.infobox + InfoField(name, "")) }
        ed.focus("@prop:$at", 0)
    }

    fun moveProp(by: Int) {
        val i = propEdit ?: return
        val to = i + by
        if (to !in page?.infobox.orEmpty().indices) return
        draft.edit { it.copy(infobox = it.infobox.moved(i, to)) }
        propEdit = to
    }

    fun deleteProp(i: Int) {
        if (propEdit != i) return
        val f = page?.infobox?.getOrNull(i) ?: return
        val value = WikiPlain(f.raw()) { store.page(it)?.title }.trim()
        val name = f.label.ifBlank { "이름 없음" }
        fun go() {
            propEdit = null
            val had = page?.infobox.orEmpty().count { it == f }
            draft.edit { p -> p.copy(infobox = p.infobox.filterIndexed { k, _ -> k != i }) }
            notice.show("속성 「$name」 삭제됨", "되돌리기") { 
                // 위 막대의 되돌리기로 이미 돌아와 있으면 둘로 만들지 않는다.
                change { p -> if (p.infobox.count { it == f } >= had) p else p.copy(infobox = p.infobox.toMutableList().apply { add(i.coerceAtMost(size), f) }) }
            }
        }
        if (value.isEmpty()) go()
        else confirm.ask("속성 「$name」 삭제", "값 「${if (value.length > 24) value.take(24) + "…" else value}」도 함께 · 이 페이지에서만", "삭제", danger = true) { go() }
    }

    // ── 관계 ──

    /** 두 페이지를 함께 고친다. 되돌리면 상대 페이지의 관계도 함께 돌아간다(그사이 상대가 바뀌었으면 건드리지 않는다). */
    private fun both(otherId: String, change: (WikiPage, WikiPage) -> Pair<WikiPage, WikiPage>): Boolean {
        val me = page ?: return false
        val other = store.page(otherId) ?: return false
        val (mine, theirs) = change(me, other)
        if (theirs.relations != other.relations && !store.updatePage(theirs)) { notice.show("고치지 못함 · 읽기 전용이거나 저장할 수 없음"); return false }
        val back = if (theirs.relations == other.relations) null else ({
            store.page(otherId)?.takeIf { it.relations == theirs.relations }?.let { store.updatePage(it.copy(relations = other.relations)) }
            Unit
        })
        draft.edit(back = back) { it.copy(relations = mine.relations) }
        return true
    }

    fun saveTie(e: TieEdit, label: String, way: Way) {
        tie = null
        both(e.other.id) { a, b -> if (e.old == null) tie(a, b, label, way) else retie(a, b, e.old.label, label, way) }
    }

    fun cutTie(t: Tie) {
        val a = page?.title.orEmpty().ifBlank { "이름 없음" }
        val b = t.page.title.ifBlank { "이름 없음" }
        confirm.ask("$a · $b 연결 끊기", (if (t.label.isBlank()) "" else "관계 「${t.label}」도 함께 삭제 · ") + "두 페이지는 그대로", "연결 끊기", danger = true) {
            tie = null
            if (both(t.page.id) { x, y -> untie(x, y, t.label) }) notice.show("연결 끊김", "되돌리기") {
                if (!gone) both(t.page.id) { x, y -> tie(x, y, t.label, t.way) }
                else { val x = store.page(id); val y = store.page(t.page.id); if (x != null && y != null) tie(x, y, t.label, t.way).let { (m, o) -> store.updatePage(m); store.updatePage(o) } }
            }
        }
    }

    // ── 페이지 ──

    private val name get() = page?.title.orEmpty().ifBlank { "이름 없음" }

    fun archive() {
        draft.flag { it.copy(archived = true) }
        notice.show("「$name」 ${copy.archived}으로 이동됨", "되돌리기") { if (!gone) draft.flag { it.copy(archived = false) } else store.setPageArchived(id, false) }
    }

    /** 보관함에서 되돌리기는 어디서나 한 번 묻는다. */
    fun restore() {
        val kind = store.meta.value?.categories?.firstOrNull { it.id == page?.kind }?.name ?: "페이지"
        confirm.ask("「$name」 복원", "${copy.wiki} › $kind 목록으로", "복원") { draft.flag { it.copy(archived = false) }; notice.show("「$name」 복원됨") }
    }

    fun accent(b: PageBlock, on: Boolean) = draft.edit { it.copy(accent = if (on) b.id else null) }
}

/** [mine] 알림이 떠 있지 않게 될 때까지 기다린다. 알림의 수명은 접근성 설정과 손짓에 따라 달라 시간으로 어림하지 않는다. */
internal suspend fun awaitGone(mine: Any?, current: () -> Any?) {
    if (mine != null) snapshotFlow(current).first { it !== mine }
}

/** 본문의 번호로 넘어가 달라는 부탁. 같은 번호를 거듭 눌러도 새 부탁이다. */
internal class NoteSeek(val lit: NoteLit)

/** 글 한 줄을 묻는 시트. */
internal class LineAsk(val title: String, val name: String, val hint: String, val now: String, val url: Boolean = false, val save: (String) -> Unit)

/** 링크 · 서식 · 각주를 뺀 글. */
internal fun WikiPlain(text: String, name: (String) -> String? = { null }): String = WikiText.parse(text).joinToString("") { s ->
    when (s) {
        is WikiText.Seg.Plain -> s.text
        is WikiText.Seg.Link -> s.label ?: when (val r = s.ref) { is WikiText.Ref.ById -> name(r.id).orEmpty(); is WikiText.Ref.ByTitle -> r.title }
        else -> ""
    }
}

@Composable
internal fun rememberPageDesk(store: ProjectStore, id: String, note: Boolean): PageDesk {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    val copy = LocalAppCopy.current
    val ed = rememberEditor(id)
    val desk = remember(store, id) { PageDesk(store, id, note, PageDraft(store.page(id), scope, stored = { store.page(id) }, write = store::updatePage), ed, confirm, notice, copy) }
    SideEffect { desk.copy = copy }
    OnFlush { desk.draft.flush() }
    DisposableEffect(desk) {
        onDispose {
            desk.closeNote(back = false)
            desk.dropSpare()
            desk.draft.finish()
            desk.gone = true
            // 웹에서 편집하는 중이라 적지 못한 글은 풀릴 때까지 쥐고 있다가 웹이 고친 글과 합쳐 적는다.
            if (desk.draft.stuck) app.scope.launch {
                app.webEdit.active.first { it == null }
                store.page(id)?.let(desk.draft::adopt)
                desk.draft.flush()
            }
            // 되돌리기 알림이 떠 있는 동안은 기다린다. 걷힌 뒤의 틈은 막 누른 되돌리기가 블록을 다시 적을 때까지.
            val paths = desk.dropped.toList()
            if (paths.isNotEmpty()) app.scope.launch { desk.awaitUndoGone(); delay(2_000); paths.forEach(store::deleteImageIfUnused) }
        }
    }
    return desk
}

/** 저장소의 페이지를 따라간다: 관계도나 다른 화면, 웹에서 고친 것. */
@Composable
internal fun FollowStore(desk: PageDesk, stored: WikiPage?, readOnly: Boolean) {
    LaunchedEffect(stored) { desk.store.page(desk.id)?.let(desk.draft::adopt) }
    LaunchedEffect(readOnly) { if (!readOnly && desk.draft.stuck) desk.draft.flush() }
}
