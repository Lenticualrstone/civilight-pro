package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import app.civilight.pro.core.data.BlockMove
import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.ScrollMark
import app.civilight.pro.core.data.SessionStore
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.ui.ro
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** 한 장을 쓰는 손. 입력 막대([pen])의 것을 저장소에 넣고, 쓰던 글과 보던 자리를 기억한다. */
@Stable
internal class Writer(
    private val store: ProjectStore, private val session: SessionStore, val chapterId: String,
    /** 되돌릴 것이 없는 알림(하지 못한 까닭). */
    private val tell: (String) -> Unit = {},
    /** 이미 되돌렸거나 더 볼 것 없는 알림을 걷는다(그 글일 때만). */
    private val hush: (String) -> Unit = {},
    /** 한 일의 알림과 되돌리는 길. */
    private val undoable: (text: String, undo: () -> Unit) -> Unit,
) {
    val pen = ComposerState()

    /** 막 보냈거나 막대로 옮긴 블록. 목록이 바뀐 뒤 한 번 따라간다. 테두리 빛([light])은 옮겼거나 되돌아온 것에만. */
    class Sent(val id: String, val light: Boolean)
    var sent: Sent? = null
    /** 보낼 때 맨 아래를 보고 있었는가. */
    var trailing = true
    var atEnd: () -> Boolean = { true }
    /** 위를 읽으며 맨 아래로 보냈다: 읽던 자리는 두고 알리기만 한다. */
    var below: (String) -> Unit = {}
    /** 블록 id → 테두리 빛을 켠 횟수. */
    val lights = mutableStateMapOf<String, Int>()
    /** 대사가 아니게 된 블록의 화자. 자료층이 지워도 다시 대사로 바꿀 때 돌려준다. */
    private val spoke = HashMap<String, String>()

    private val asideKey = "$chapterId+new"
    private val oldKey = "$chapterId+old"
    private val baseKey = "$chapterId+base"
    private fun blocks(): List<Block> = store.blocks(chapterId).value
    fun block(id: String): Block? = blocks().firstOrNull { it.id == id }
    fun indexOf(id: String): Int = blocks().indexOfFirst { it.id == id }
    fun live(id: String): Boolean = store.page(id)?.let { !it.archived && it.kind == Category.Character } == true

    // ── 되돌리기 ──
    private val history = History()
    /** 고치는 동안에는 쉰다 — 그때의 되돌리기는 막대의 「취소」다. */
    val canUndo: Boolean get() = history.canUndo && pen.editing == null && coming == 0
    /** 휴지통에서 돌아오는 중인 블록 수. 다 돌아온 뒤에야 그 앞의 일을 되돌릴 수 있다. */
    private var coming by mutableIntStateOf(0)

    /** 마지막에 한 일을 되돌린다. 그 일을 알리던 알림이 떠 있으면 함께 걷는다. */
    fun undo() {
        if (!canUndo || store.readOnly) return
        history.undo()?.text?.let(hush)
    }

    /** 한 일을 적어 둔다. [text]가 있으면 알리고, 그 알림에서도 되돌릴 수 있다. */
    private fun did(text: String? = null, back: () -> Unit) {
        val step = history.add(text, back)
        if (text != null) undoable(text) { history.undo(step) }
    }

    /** 휴지통으로 간 블록([id])을 [restore]로 되돌린다. 돌려준 것은 되돌리기의 처음(true)과 끝(false)에 불린다. */
    fun deleted(id: String, restore: () -> Unit): (Boolean) -> Unit {
        val step = history.add(back = restore)
        // 알림에서 되돌렸으면 적어 둔 것도 함께 지운다.
        return { on -> if (on) { coming++; history.drop(step); show(id) } else { coming--; if (block(id) == null) sent = null } }
    }

    /** 되돌아온 블록을 한 번 따라가 보인다. */
    private fun show(id: String) { sent = Sent(id, light = true); trailing = true }

    /** 되돌리지 못했으면 되돌린 것처럼 두지 않고 까닭을 말한다. */
    private fun back(done: Boolean) { if (!done) tell("되돌리지 못함 · $LOCKED") }
    /** 못 했으면 따라가 보일 것도 없다. */
    private fun shown(done: Boolean) { if (!done) sent = null; back(done) }
    private fun stale() = tell("되돌리지 못함 · 그 뒤에 바뀐 블록")

    fun light(id: String) { lights[id] = (lights[id] ?: 0) + 1 }

    // ── 쓰던 글 ──
    fun restore() {
        val empty = blocks().isEmpty()
        val d = session.draft(chapterId)
        if (d == null && empty) pen.turn(BlockType.Scene)
        val id = d?.editing
        val old = session.draft(oldKey)
        val now = id?.let(::block)
        if (d != null && id != null) {
            fun Draft.block() = (now ?: Block(id, type ?: BlockType.Scene, null, "")).let { it.copy(text = text, type = type ?: it.type, speaker = speaker) }
            // 고치기 전의 글을 모르고 블록도 없으면 빈 글에서 시작한 것으로 본다 — 쥔 글이 새 블록으로 남는다.
            val start = old?.block() ?: now ?: d.copy(text = "").block()
            val saved = session.draft(baseKey)?.block() ?: start
            origin = start
            fun Block.sameAs(b: Block) = text == b.text && speaker == b.speaker && type == b.type
            base = when {
                // 글이 같으면 화자까지 같은 쪽을 먼저 — 화자만 바꾼 저장이 닿지 못했을 때 고른 화자를 잃지 않게.
                now?.sameAs(saved) == true -> saved
                now?.sameAs(start) == true -> start
                now?.text == saved.text -> saved
                // 저장이 디스크에 닿지 못했거나, 넣어 둔 것이 적히기 전에 꺼졌다. 다른 곳의 글이 아니다.
                now?.text == start.text -> start
                now != null && now.text == d.text.trim() -> now
                // 다른 곳에서 고쳤는지, 마지막 저장이 디스크에 닿지 못했는지 가를 수 없다. 고친 글이면 저장된 것으로 보지 않는다(아래에 따로 살린다).
                else -> start
            }
            above = listOfNotNull(old?.after)
        }
        // 편집하던 블록이 그 사이 없어졌어도 쥔 채로 되살린다. 어디에 둘지는 화면이 뜬 뒤 [tidy]가 정한다.
        pen.restore(d, session.draft(asideKey)) { if (it == id) origin else block(it) }
    }

    fun remember() {
        session.setDraft(chapterId, pen.draft())
        session.setDraft(asideKey, pen.keptDraft())
        val on = pen.editing != null
        session.setDraft(oldKey, origin?.takeIf { on }?.let { Draft(it.text, it.type, it.speaker, after = above.lastOrNull()) })
        session.setDraft(baseKey, base?.takeIf { on }?.let { Draft(it.text, it.type, it.speaker) })
    }

    /** null = 맨 아래. */
    fun look(mark: ScrollMark?) = session.setScroll(chapterId, mark)

    // ── 보내기 ──
    /** 편집을 마치며 입력란에 돌아온 쓰던 글과 그때. */
    private var returned: Pair<TextFieldValue, TimeMark>? = null

    /** 새 글이면 넣고, 편집 중이면 고쳐 넣는다. 빈 글은 어느 쪽이든 아무 일 없음(지우는 길은 블록 메뉴의 「삭제」). */
    fun send() {
        val text = pen.input.text.trim()
        if (text.isEmpty() || store.readOnly) return
        if (pen.editing != null) {
            finish()
            if (pen.editing == null) returned = pen.input to TimeSource.Monotonic.markNow()
            return
        }
        // 「편집 완료」를 잇달아 두 번 누르면 막 돌아온 쓰던 글이 보내지지 않게.
        if (returned?.let { (t, at) -> t.text == pen.input.text && at.elapsedNow() < TWICE } == true) return
        val speaker = if (pen.mode == BlockType.Dialogue) pen.speaker?.takeIf(::live) else null
        val after = pen.after?.takeIf { block(it) != null }
        trailing = atEnd()
        val b = store.addBlock(chapterId, pen.mode, text, speaker, after)
        // 저장소가 받지 않았으면(방금 지운 장 등) 쓴 글을 비우지 않는다.
        if (block(b.id) == null) return
        pen.sent()
        sent = Sent(b.id, light = false)
        remember()
        if (after == null && !trailing) below("${b.type.label()} 추가됨")
        did { unsend(b, after) }
    }

    /** 보낸 것을 도로 거둔다. 입력란이 비어 있으면 글을 거기 돌려놓고, 쓰던 글이 있으면 그 글을 지키고 거둔 것은 휴지통으로. */
    private fun unsend(b: Block, after: String?) {
        val now = block(b.id)
        if (now == null || now.text != b.text) return stale()
        if (pen.input.text.isBlank()) {
            if (!store.takeBlock(chapterId, b.id)) return back(false)
            pen.retake(now, after?.takeIf { block(it) != null })
            remember()
        } else if (store.deleteBlock(chapterId, b.id) == null) back(false)
        else tell("보낸 ${b.type.label()} 휴지통으로 이동됨 · 쓰던 글 유지")
    }

    // ── 편집 ──
    /** 고치기 전의 블록. 취소와 되돌리기가 돌아갈 글. 그 사이 다른 곳에서 바뀐 것은 여기에도 옮긴다. */
    private var origin: Block? = null
    /** 편집을 시작하거나 마지막으로 저장했을 때 저장소에 있던 블록. 지금 것이 이것과 다르면 다른 곳에서 바뀐 것이다. */
    private var base: Block? = null
    /** 편집 중인 블록의 위에 있던 블록들. 그 블록이 지워지면 고친 글을 이 자리에 살린다. */
    private var above: List<String> = emptyList()

    /** [at] = 누른 글자. null이면 커서는 글 끝. */
    fun begin(b: Block, at: Int? = null) {
        if (store.readOnly) return
        if (pen.editing?.id == b.id) { if (at != null) block(b.id)?.let { pen.aim(at, it.text) }; return }
        leaveEdit()
        // 앞에서 고치던 글을 저장하지 못했으면 그 글을 놓지 않는다.
        if (pen.editing != null) return
        val now = block(b.id) ?: return
        origin = now
        base = now
        above = aboveOf(now.id)
        pen.begin(now, at)
        remember()
    }

    private fun aboveOf(id: String) = blocks().takeWhile { it.id != id }.map { it.id }

    /** 편집을 내려놓는다. */
    private fun close() {
        pen.end()
        origin = null
        base = null
    }

    /** 보관하거나 지운 인물의 대사도 원래 화자는 지킨다. 새로 고른 화자만 살아 있는지 보고, 그 사이 없어졌으면 원래 화자로. */
    private fun voice(): String? = pen.speaker?.takeIf(::live) ?: pen.editing?.speaker

    /**
     * 고친 글을 저장소에. 비웠거나 원래대로 돌려놓았으면 원래 글로. 편집은 이어진다(앱이 잠깐 뒤로 갈 때) — 여러 번 불려도 된다.
     * 그 사이 다른 곳에서 바뀐 글은 덮지 않는다: 내가 고치지 않았으면 새 글을 따르고, 둘 다 고쳤거나 블록이 지워졌으면 쥔 글을 새 블록으로 살리고 편집을 끝낸다.
     * 저장하지 못했으면 false.
     */
    fun saveEdit(): Boolean {
        val id = pen.editing?.id ?: return true
        val from = origin ?: return true
        val was = base ?: return true
        val text = pen.input.text.trim()
        val now = block(id)
        if (now == null) {
            // 원고를 읽지 못해 비어 보이는 것이면 지워진 것이 아니다.
            if (blocks().isEmpty() && store.chapters.value.firstOrNull { it.id == chapterId }?.order?.contains(id) == true) return false
            if (text.isEmpty() || text == was.text.trim() || text == from.text.trim()) { close(); remember(); return true }
            return aside(text, from.type, above.lastOrNull { block(it) != null }, GONE)
        }
        val next = merged(from, was, now, text, voice()) ?: return aside(text, from.type, id, CLASH)
        if (next != now && !store.updateBlock(chapterId, next)) return false
        settle(from, was, now, next)
        remember()
        return true
    }

    /** 저장소의 [now]가 [next]가 되었다. 다른 곳에서 바뀐 것이 있으면 막대도 그것을 따른다 — 옛 글을 쥔 채면 다음 저장이 덮는다. */
    private fun settle(from: Block, was: Block, now: Block, next: Block) {
        val text = !sameText(now.text, was.text)
        val speaker = now.speaker != was.speaker
        origin = now.copy(text = if (text) now.text else from.text, speaker = if (speaker) now.speaker else from.speaker)
        base = next
        if (text || speaker || now.type != was.type)
            pen.follow(origin!!, if (speaker || was.type != now.type) next.speaker else pen.speaker, next.text.takeIf { text && it.trim() != pen.input.text.trim() })
    }

    /**
     * 쥔 글을 [after] 아래(null = 맨 위)의 새 블록으로 살리고 편집을 끝낸다. 넣지 못했으면 편집을 그대로 쥔다.
     * 이미 살린 것([twin])이면 두 벌로 만들지 않는다.
     */
    private fun aside(text: String, type: BlockType, after: String?, why: String): Boolean {
        val there = twin(text, type, after)
        val b = there ?: store.addBlock(chapterId, type, text, voiceOf(type), after)
        if (block(b.id) == null) return false
        if (there == null && after == null) store.moveBlock(chapterId, b.id, 0)
        close()
        remember()
        // 어디에 들어갔는지 보이게 한 번 따라간다.
        sent = Sent(b.id, light = false)
        trailing = true
        tell(why)
        return true
    }

    private fun voiceOf(type: BlockType) = if (type == BlockType.Dialogue) voice() else null

    /** 살릴 자리에 이미 있는 똑같은 블록. 살린 뒤 쓰던 글을 치우기 전에 앱이 꺼졌거나, 같은 장의 화면이 잠깐 둘이라 앞 화면이 먼저 살린 것이다. */
    private fun twin(text: String, type: BlockType, after: String?): Block? =
        blocks().getOrNull(if (after == null) 0 else indexOf(after) + 1)?.takeIf { it.text == text && it.type == type && it.speaker == voiceOf(type) }

    /** 목록이 바뀌었거나 잠금이 풀렸다: 없어진 블록을 가리키지 않게 하고, 아직 고치지 않은 편집은 다른 곳에서 바뀐 글을 따른다. 고친 편집은 저장할 때 견준다. */
    fun tidy() {
        val from = origin
        val was = base
        pen.editing?.id?.let { id ->
            val now = block(id)
            if (now == null) saveEdit()
            else {
                above = aboveOf(id)
                if (from != null && was != null && (now.text != was.text || now.speaker != was.speaker || now.type != was.type) &&
                    // 저장소의 글이 쥔 글과 같아졌으면(같은 장의 앞 화면이 떠나며 저장한 것 등) 거기서부터 고친 것으로 본다 — 더 쓴 뒤에 제 글과 부딪히지 않게.
                    (sameText(pen.input.text, now.text) || sameText(pen.input.text, was.text) && (was.type != BlockType.Dialogue || voice() == was.speaker))
                ) { settle(from, was, now, now); remember() }
                else if (from != null && was != null) pen.input.text.trim().let { if (merged(from, was, now, it, voice()) == null && twin(it, from.type, id) != null) saveEdit() }
            }
        }
        // 넣지 못해 쥐고 있는 글은 블록이 없어도 놓지 않는다.
        pen.prune { it == pen.editing?.id || block(it) != null }
    }

    /** 「편집 완료」. */
    fun finish() {
        if (pen.editing == null || !saveEdit()) return
        val from = origin
        val next = base
        close()
        remember()
        if (from != null && next != null && changed(from, next)) did { unsave(from, next) }
    }

    private fun changed(from: Block, next: Block) = from.text != next.text || from.speaker != next.speaker

    /** 완료를 누르지 않고 떠날 때: 고친 글로 저장하고, 되돌릴 길을 남긴다. */
    fun leaveEdit() {
        if (pen.editing == null) return
        // 저장하지 못했으면 편집을 끝내지 않는다 — 고친 글이 쓰던 글로 남는다.
        val saved = saveEdit()
        val from = origin
        val next = base
        if (!saved || pen.editing == null || from == null || next == null) { remember(); return }
        close()
        remember()
        if (changed(from, next)) "고친 ${from.type.label()} 저장됨".let { told = it; did(it) { unsave(from, next) } }
    }

    /** 고친 글을 알리는 중인 글. */
    private var told: String? = null

    /** 다음 글을 치기 시작했다: 줄을 옮겨 가며 고칠 때마다 알림이 남아 가리지 않게. 되돌리는 길은 위 막대에 남아 있다. */
    fun typed() { told?.let(hush); told = null }

    /** 고친 글([next])을 고치기 전([from])으로. 그 뒤에 또 고쳤으면 나중 글을 덮지 않고, 그 사이 바꾼 종류나 화자는 그대로 둔다. */
    private fun unsave(from: Block, next: Block) {
        val now = block(from.id)
        if (now == null || now.text != next.text) stale()
        else revert(now.copy(text = from.text, speaker = if (now.speaker == next.speaker) from.speaker else now.speaker))
    }

    private fun revert(b: Block) { show(b.id); shown(store.updateBlock(chapterId, b)) }

    /** 고치기 전의 글로. 내가 넣어 둔 것만 걷고 다른 곳에서 바뀐 것은 그대로 둔다. 되돌려 적지 못하면 편집을 끝내지 않는다. */
    fun cancel() {
        val now = block((pen.editing ?: return).id)
        val from = origin
        val was = base
        if (now != null && from != null && was != null) {
            val back = now.copy(text = if (now.text == was.text) from.text else now.text, speaker = if (now.speaker == was.speaker) from.speaker else now.speaker)
            if (back != now && !store.updateBlock(chapterId, back)) { tell("취소하지 못함 · $LOCKED"); return }
        }
        val lost = pen.input
        val voice = pen.speaker
        close()
        remember()
        // 고친 글이 말없이 사라지지 않게. 고친 것이 없으면 알리지 않는다.
        if (now != null && from != null && (!sameText(lost.text, from.text) || from.type == BlockType.Dialogue && voice != from.speaker)) undoable("고친 글 버림") {
            block(from.id)?.let(::begin)
            if (pen.editing?.id == from.id) { pen.regain(lost, voice); remember() }
        }
    }

    /** 읽기 전용이 되었다. 껍데기가 바로 앞에서 고친 글을 저장했으면 편집을 끝낸다. 저장하지 못한 글이면 풀릴 때까지 쥐고 있는다. */
    fun lock() = finish()

    // ── 블록 ──
    /** 편집 중인 블록이면 먼저 편집을 끝낸다 — 나중에 「완료」가 옛 종류로 되돌리지 않게. */
    fun turn(b: Block, type: BlockType) {
        if (pen.editing?.id == b.id) { leaveEdit(); if (pen.editing != null) return }
        val now = block(b.id) ?: return
        now.speaker?.let { spoke[now.id] = it }
        val speaker = if (type == BlockType.Dialogue) voiceFor(now, blocks(), spoke[now.id], pen.speaker, ::live) else now.speaker
        if (now.type == type || !store.updateBlock(chapterId, now.copy(type = type, speaker = speaker))) return
        did {
            val here = block(now.id)
            if (here == null || here.type != type) stale()
            else revert(here.copy(type = now.type, speaker = if (here.speaker == speaker) now.speaker else here.speaker))
        }
    }

    fun voice(b: Block, speaker: String) {
        if (pen.editing?.id == b.id) { pen.speak(speaker); return }
        val now = block(b.id) ?: return
        if (now.speaker == speaker || !store.updateBlock(chapterId, now.copy(speaker = speaker))) return
        did {
            val here = block(now.id)
            if (here == null || here.speaker != speaker) stale() else revert(here.copy(speaker = now.speaker))
        }
    }

    /** 블록을 다른 장([to], 보일 이름 [name])의 맨 끝으로. 고치던 블록이면 고친 글을 먼저 저장하고, 저장하지 못하면 옮기지 않는다. */
    fun sendTo(id: String, to: String, name: String): Boolean {
        val editing = pen.editing?.id == id
        if (editing && !saveEdit()) { tell("옮기지 못함 · 고친 글을 저장할 수 없음"); return false }
        // 다른 곳에서 고친 글이라 쥔 글을 따로 넣었다. 그 알림을 덮지 않고, 무엇을 옮길지는 다시 고르게.
        if (editing && pen.editing == null) return false
        val above = blocks().getOrNull(indexOf(id) - 1)?.id
        val moved = when (val m = store.moveBlockTo(chapterId, id, to)) {
            is BlockMove.Moved -> m
            BlockMove.Locked -> { tell("옮기지 못함 · $LOCKED"); return false }
            BlockMove.Missing -> { tell("옮기지 못함 · 블록이나 장이 없음"); return false }
            BlockMove.SameChapter -> return false
        }
        if (editing) close()
        if (pen.after == id) pen.insertAfter(above)
        remember()
        did("${name.ro()} 이동됨") {
            when (val b = store.moveBack(moved)) {
                is BlockMove.Moved -> { sent = Sent(b.blockId, light = true); trailing = true }
                BlockMove.Locked -> back(false)
                else -> tell("되돌리지 못함 · 있던 장이나 블록이 없음")
            }
        }
        return true
    }

    /** [index] 자리로. 이미 그 자리거나(맨 위에서 「위로」 등) 저장소가 받지 않았으면 false — 옮겼다고 말하지 않는다. */
    fun move(id: String, index: Int): Boolean {
        val from = indexOf(id)
        val to = index.coerceIn(0, blocks().lastIndex.coerceAtLeast(0))
        val above = blocks().getOrNull(from - 1)?.id
        if (from < 0 || from == to || !store.moveBlock(chapterId, id, to)) return false
        did("${block(id)?.type?.label() ?: "블록"} 옮김") {
            // 그 사이 앞뒤가 바뀌었어도 위에 있던 블록을 보고 찾는다.
            val rest = blocks().filter { it.id != id }
            val at = if (above == null) 0 else rest.indexOfFirst { it.id == above }.let { if (it < 0) from else it + 1 }
            if (block(id) == null) stale() else { show(id); shown(store.moveBlock(chapterId, id, at)) }
        }
        return true
    }

    private companion object {
        const val CLASH = "다른 곳에서 고친 글 유지 · 쓰던 글은 아래에 추가됨"
        const val GONE = "다른 곳에서 삭제된 블록 · 쓰던 글은 새 블록으로 추가됨"
        const val LOCKED = "읽기 전용이거나 웹에서 편집 중"
        /** 이 안에 다시 누른 것은 같은 누름으로 본다. */
        val TWICE = 400.milliseconds
    }
}
