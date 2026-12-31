package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 칸에서 일어난 일을 페이지에 적는 길. */
internal interface FieldActs {
    fun write(text: String)
    /** 줄바꿈이 들어와 나눔. 이 칸에 남은 글을 돌려준다. null = 줄바꿈을 받지 않는 칸(빈칸으로 바꾼다). */
    fun split(broken: Broken): String? = null
    /** 줄 머리에 기호([typed])를 적어 블록의 종류를 [type]으로 바꾼다. 받았으면 true, 이 칸에는 [rest]만 남는다. */
    fun turn(type: String, typed: String, rest: String): Boolean = false
    /** 맨 앞에서 지우기. 한 일이 있으면 true. */
    fun join(): Boolean = false
    /** 물리 키보드로 맨 끝에서 Delete: 다음 블록을 끌어와 합친다. 한 일이 있으면 true. */
    fun pull(): Boolean = false
    /** 물리 키보드의 위 · 아래, 맨 앞의 왼쪽 · 맨 끝의 오른쪽: 이웃 칸으로. 갔으면 true. */
    fun step(by: Int): Boolean = false
    /** 키보드의 「완료」 · 「다음」. null이면 줄바꿈 키 그대로. */
    val done: (() -> Unit)? get() = null
    /** 줄바꿈을 글에 그대로 담는 칸. */
    val lines: Boolean get() = false
}

/**
 * 그 자리에서 고치는 글 한 칸. 제목 · 속성의 값 · 블록의 글이 모두 이것이다.
 * [acts]가 null이면 읽기만(잠근 페이지 · 읽기 전용). 어느 쪽이든 링크 · 각주 번호 · 가린 글은 누를 수 있다.
 *
 * - 쓰는 동안에는 칸이 든 글이 기준이다. 밖의 글을 밀어 넣지 않는다(한글 조합이 깨지지 않게). [rewound]가 바뀔 때만 따른다.
 * - 쓰지 않을 때는 위에 덮개가 있어 누른 자리에 커서가 서고, 꾹 누르기와 끌기는 블록의 것이 된다.
 */
@Composable
internal fun RichField(
    field: String, value: String, name: String, ctx: RichCtx, ed: EditorState, rewound: Int, acts: FieldActs?, style: TextStyle, onSpot: (String, Spot) -> Unit,
    modifier: Modifier = Modifier, hint: String? = null, color: Color = Cv.colors.on, keepHint: Boolean = false, hintColor: Color = Cv.colors.sub, pad: Dp = 0.dp,
) {
    val shown = ed.shown[field].orEmpty()
    if (acts == null) {
        if (value.isEmpty()) { Text(if (keepHint) hint.orEmpty() else "", modifier.padding(vertical = pad), style = style, color = hintColor); return }
        val view = remember(value, ctx, shown) { richView(value, ctx, shown) { onSpot(field, it) } }
        var drawn by remember { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            view.text,
            modifier.padding(vertical = pad)
                .then(if (view.spots.any { it is Spot.Note }) Modifier.noteFace(ed, field, view, { drawn }, Offset.Zero).nearNotes(view, { drawn }) { onSpot(field, it) } else Modifier)
                .semantics { if (view.spots.any { it !is Spot.Page }) contentDescription = view.spoken; spotActions(view, ctx) { onSpot(field, it) } },
            style = style, color = color, onTextLayout = { drawn = it },
        )
        return
    }
    var tfv by remember(field) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var focused by remember { mutableStateOf(false) }
    var seen by remember { mutableIntStateOf(rewound) }
    if ((!focused || seen != rewound) && tfv.text != value) tfv = TextFieldValue(value, TextRange(followCursor(tfv.text, value, tfv.selection.end)))
    if (seen != rewound) seen = rewound

    val view = remember(ctx, focused, shown) { RichTransformation(ctx, if (focused) null else shown) }
    val look by rememberUpdatedState(view)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val requester = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    var line by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val overlay = LocalOverlay.current
    val act by rememberUpdatedState(acts)
    val spot by rememberUpdatedState(onSpot)
    val c = Cv.colors

    fun cursor(): Rect? {
        val l = layout ?: return null
        val t = look.view(tfv.text).mapping.originalToTransformed(tfv.selection.end)
        return if (t > l.layoutInput.text.length) null else l.getCursorRect(t)
    }
    /** 칸 안쪽 위 여백. 누른 자리와 글자의 자리가 이만큼 어긋난다. */
    val inset = with(LocalDensity.current) { Offset(0f, pad.toPx()) }
    fun bringCursor() { cursor()?.let { r -> scope.launch { bring.bringIntoView(r.translate(inset)) } } }
    fun cursorAt(): Rect? = place[0]?.takeIf { it.isAttached }?.let { p -> cursor()?.translate(p.positionInWindow() + inset) }
    /** 이름 후보 카드가 설 자리. */
    fun tellCaret() { if (focused && ed.asking != null) cursorAt()?.let { ed.caret = it } }
    fun watch(v: TextFieldValue) { ed.asking = if (v.selection.collapsed && !field.startsWith("@title")) askingAt(v.text, v.selection.end) else null }
    fun accept(v: TextFieldValue, soft: Boolean = acts.lines, picked: TextRange? = tfv.selection) {
        val old = tfv.text
        if (!tfv.selection.collapsed && (v.text != old || v.selection.collapsed)) ed.lastPicked = tfv
        var next = v
        if (v.text != old) {
            // 이름 후보가 떠 있을 때 화면 키보드의 줄바꿈은 첫 후보를 고른다.
            val end = v.selection.end
            if (!soft && ed.asking != null && end > 0 && v.text.getOrNull(end - 1) == '\n' && v.text.removeRange(end - 1, end) == old && ed.choose()) return
            val broken = if (soft) null else splitLines(old, v.text, picked?.min ?: -1, picked?.max ?: -1, v.selection.end)
            if (broken != null) {
                val left = act.split(broken)
                if (left != null) { tfv = TextFieldValue(left, TextRange(left.length)); ed.asking = null; return }
                next = broken.lines.joinToString(" ").let { TextFieldValue(it, TextRange((v.selection.end).coerceAtMost(it.length))) }
            }
            if (picked != null) WikiText.normalizeEdit(old, next.text, picked.min, picked.max, next.selection.end)?.let { (t, at) -> next = TextFieldValue(t, TextRange(at)) }
        }
        // 한글을 조합하는 중에는 바꾸지 않는다.
        if (!soft && next.composition == null && next.selection.collapsed) headMark(old, next.text, next.selection.end)?.let { (type, rest) ->
            if (act.turn(type, next.text, rest)) { tfv = TextFieldValue(rest, TextRange(0)); ed.asking = null; return }
        }
        tfv = next
        if (next.text != old) act.write(next.text)
        watch(next)
    }
    fun land(at: Int) {
        tfv = tfv.copy(selection = TextRange(at.coerceIn(0, tfv.text.length)))
        ed.landed = System.currentTimeMillis()
        runCatching { requester.requestFocus() }
        // 이미 초점이 있던 칸이 이름만 바뀌었으면(다른 각주로 옮겨 적기) 초점의 알림이 오지 않는다.
        if (focused) ed.active = field
        keyboard?.show()
    }
    val slack = with(LocalDensity.current) { NoteReach.toPx() to 2.dp.toPx() }
    /** 글자 위를 눌렀을 때만(줄 끝의 빈자리는 커서). 이 칸에 커서가 있으면 번호 옆의 글자를 짚기 쉽게 번호의 자리를 좁힌다. */
    fun spotAt(p: Offset): Spot? = layout?.let { l -> pickSpot(spotBoxes(look.view(tfv.text), l), p, if (focused) slack.first / 3 else slack.first, slack.second) }
    // 숨은 서식 기호는 세지 않는다: 보이는 글의 맨 앞 · 맨 끝.
    fun atStart() = look.view(tfv.text).mapping.originalToTransformed(tfv.selection.end) == 0
    fun atEnd() = look.view(tfv.text).let { it.mapping.originalToTransformed(tfv.selection.end) >= it.text.length }
    fun keys(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val sel = tfv.selection
        val hot = e.isCtrlPressed || e.isMetaPressed
        return when {
            e.key == Key.Backspace && !hot && sel.collapsed && sel.end == 0 && tfv.composition == null -> act.join()
            (e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isShiftPressed && ed.asking != null && ed.choose() -> true
            (e.key == Key.Enter || e.key == Key.NumPadEnter) && act.done != null -> { act.done?.invoke(); true }
            (e.key == Key.Enter || e.key == Key.NumPadEnter) && e.isShiftPressed -> { accept(TextFieldValue(tfv.text.replaceRange(sel.min, sel.max, "\n"), TextRange(sel.min + 1)), soft = true); true }
            hot && e.key == Key.B -> { ed.toggle(Mark.Bold); true }
            hot && e.key == Key.I -> { ed.toggle(Mark.Italic); true }
            hot || e.isShiftPressed || e.isAltPressed || !sel.collapsed || ed.asking != null -> false
            e.key == Key.Delete && atEnd() && tfv.composition == null -> act.pull()
            e.key == Key.DirectionLeft -> atStart() && act.step(-1)
            e.key == Key.DirectionRight -> atEnd() && act.step(1)
            e.key == Key.DirectionUp -> line0(layout, cursor(), first = true) && act.step(-1)
            e.key == Key.DirectionDown -> line0(layout, cursor(), first = false) && act.step(1)
            else -> false
        }
    }

    val mine = remember { arrayOfNulls<FieldHandle>(1) }
    DisposableEffect(field) {
        ed.fields[field] = FieldHandle({ tfv }, { v, at -> accept(v, soft = true, picked = at) }, { bringCursor() }, { cursorAt() }) { text, at -> tfv = TextFieldValue(text); land(at) }.also { h -> mine[0] = h }
        ed.arriving(field)
        onDispose {
            // 새 자리의 같은 칸이 먼저 들어와 있으면 그것은 그대로 둔다.
            if (ed.fields[field] === mine[0]) ed.fields.remove(field)
            if (ed.active == field) { ed.leaving(field, tfv.selection.end); ed.active = null; ed.asking = null }
        }
    }
    LaunchedEffect(ed.want) {
        val w = ed.want ?: return@LaunchedEffect
        if (w.field != field) return@LaunchedEffect
        land(w.at ?: tfv.text.length)
        withFrameNanos { }
        // 시트의 입력란에 넘어간 초점은 시트가 다 물러난 뒤에야 돌아올 수 있다. 물러난 그때 바로 받아야 키보드가 접히지 않는다.
        if (!focused && overlay.open) {
            snapshotFlow { overlay.open }.first { !it }
            land(w.at ?: tfv.text.length)
            withFrameNanos { }
            if (!focused) land(w.at ?: tfv.text.length)
        }
        if (ed.want === w) ed.want = null
    }
    LaunchedEffect(ed.asking, layout) { tellCaret() }

    Box(modifier) {
        BasicTextField(
            tfv, { accept(it) },
            Modifier.fillMaxWidth().noteFace(ed, field, view.view(tfv.text), { layout }, inset).focusRequester(requester).bringIntoViewRequester(bring)
                .onGloballyPositioned { place[0] = it; tellCaret() }
                .onFocusChanged {
                    if (it.isFocused == focused) return@onFocusChanged
                    focused = it.isFocused
                    line = -1
                    if (it.isFocused) { ed.active = field; if (ed.typed?.first?.id != field) ed.typed = null; watch(tfv) }
                    else if (ed.active == field) { ed.active = null; ed.asking = null }
                }
                .onPreviewKeyEvent { keys(it) }
                .semantics {
                    // 이름만 주면 읽어 주기가 글 대신 이름을 읽는다. 글이 있으면 글을(가린 글은 빼고) 읽는다.
                    val v = view.view(tfv.text)
                    contentDescription = v.spoken.ifEmpty { name }
                    spotActions(v, ctx) { spot(field, it) }
                }
                // 쓰는 중에도 링크와 각주 번호는 눌린다: 입력란이 커서를 옮기기 전에 먼저 본다.
                .pointerInput(field) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val hit = spotAt(down.position - inset)?.takeIf { it !is Spot.Spoiler }
                        if (hit == null && !(ed.guarded && !field.startsWith(NoteField))) return@awaitEachGesture
                        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            var end = down
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull null
                                if (e.changedToUp()) { end = e; break }
                                if ((e.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull null
                            }
                            end
                        } ?: return@awaitEachGesture
                        up.consume()
                        if (hit != null) spot(field, hit)
                    }
                },
            textStyle = style.copy(color = color), cursorBrush = SolidColor(c.accent), visualTransformation = view,
            keyboardOptions = KeyboardOptions(imeAction = if (acts.done != null) ImeAction.Done else ImeAction.Default),
            keyboardActions = KeyboardActions(onDone = { act.done?.invoke() }),
            onTextLayout = { l ->
                layout = l
                if (focused) cursor()?.let { r -> l.getLineForVerticalPosition(r.center.y).let { if (it != line) { line = it; bringCursor() } } }
            },
        ) { inner ->
            Box(Modifier.padding(vertical = pad)) {
                if (tfv.text.isEmpty() && hint != null) Text(hint, Modifier.clearAndSetSemantics {}, style = style, color = if (focused) c.sub else hintColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                inner()
            }
        }
        if (!focused) Box(Modifier.matchParentSize().pointerInput(field) {
            detectTapGestures { at ->
                val p = at - inset
                val s = spotAt(p)
                if (s != null) spot(field, s) else if (!ed.guarded || field.startsWith(NoteField)) land(layout?.getOffsetForPosition(p)?.let { look.view(tfv.text).mapping.transformedToOriginal(it) } ?: tfv.text.length)
            }
        })
    }
}

/** 각주 번호의 좌우로 넓힌 누르는 자리. 커서가 그 칸에 있으면 3분의 1. */
private val NoteReach = 12.dp

private fun spotBoxes(view: RichView, l: TextLayoutResult): List<SpotBox> {
    val n = l.layoutInput.text.length
    return view.spots.map { s ->
        val boxes = ArrayList<Rect>(1)
        for (i in s.range) if (i < n) l.getBoundingBox(i).let { b ->
            val last = boxes.lastOrNull()
            if (last != null && last.top == b.top) boxes[boxes.lastIndex] = Rect(minOf(last.left, b.left), b.top, maxOf(last.right, b.right), b.bottom) else boxes += b
        }
        SpotBox(s, boxes)
    }
}

/** 읽어 주기로도 글 속의 것을 열 수 있게: 글에 나오는 차례대로. */
private fun SemanticsPropertyReceiver.spotActions(view: RichView, ctx: RichCtx, onSpot: (Spot) -> Unit) {
    val covers = view.spots.mapNotNull { (it as? Spot.Spoiler)?.no }.distinct()
    val list = view.spots.distinctBy { if (it is Spot.Spoiler) it.no else it }.map { s ->
        val label = when (s) {
            is Spot.Page -> "「${ctx.names[s.id]}」 열기"
            is Spot.Note -> "각주 ${ctx.note(s.id)} 열기"
            is Spot.Spoiler -> if (covers.size > 1) "가린 글 ${covers.indexOf(s.no) + 1} 보기" else "가린 글 보기"
        }
        CustomAccessibilityAction(label) { onSpot(s); true }
    }
    if (list.isNotEmpty()) customActions = list
}

/**
 * 열린 각주 번호 뒤의 옅은 면. 글자 밖으로 2만 번지고 자리는 차지하지 않는다. 그리면서 그 번호의 자리를 [EditorState.litAt]에 알린다 —
 * 풍선이 여기에 붙고, 목록에서 찾아갈 때도 이것을 본다. [shift] = 칸 안쪽 위 여백.
 */
@Composable
private fun Modifier.noteFace(ed: EditorState, field: String, view: RichView, layout: () -> TextLayoutResult?, shift: Offset): Modifier {
    val mine by remember(ed, field) { derivedStateOf { ed.lit?.takeIf { it.field == field } } }
    val now = mine
    var last by remember { mutableStateOf<NoteLit?>(null) }
    // 목록에서 찾아간 번호만 한 번 옅어지며 사라진다.
    val sought = remember { booleanArrayOf(false) }
    if (now != null) { last = now; sought[0] = ed.reading == null && ed.noting == null }
    val face by animateFloatAsState(if (now != null) 1f else 0f, if (now == null && sought[0]) CvMotion.vanish() else snap(), label = "찾아간 각주")
    val l = last ?: return this
    val spot = view.spots.firstOrNull { it is Spot.Note && it.id == l.id && it.nth == l.nth } as? Spot.Note ?: return this
    val color = Cv.colors.tones[0].container
    // 상태로 두지 않는다: 키보드가 오르내리면 매 장면 바뀌어 칸 전체를 다시 짜게 한다.
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // 같은 칸의 다른 번호로 옮겨 가면 자리는 그대로이므로 배치를 기다리지 않고 바로 알린다.
    val drawn = if (now != null) layout() else null
    fun tell() {
        val at = place[0]
        val t = layout()
        if (now != null && t != null && at != null && at.isAttached && spot.digits.last < t.layoutInput.text.length) ed.litAt = now to digitsBox(t, spot).translate(at.positionInWindow() + shift)
    }
    if (drawn != null) SideEffect { tell() }
    return this
        .then(if (now == null) Modifier else Modifier.onGloballyPositioned { place[0] = it; tell() })
        .drawBehind {
            val t = layout()
            if (face == 0f || t == null || spot.digits.last >= t.layoutInput.text.length) return@drawBehind
            val b = digitsBox(t, spot)
            val size = t.layoutInput.style.fontSize.toPx()
            // 위첨자의 글자 네모: 밑선에서 올린 만큼 위, 높이는 그 크기의 글자 하나.
            val base = t.getLineBaseline(t.getLineForOffset(spot.digits.first)) - size * 0.31f
            val top = base - size * 0.72f
            val out = 2.dp.toPx()
            drawRoundRect(color, shift + Offset(b.left - out, top - out), Size(b.width + out * 2, base + size * 0.18f - top + out * 2), CornerRadius(4.dp.toPx()), alpha = face)
        }
}

private fun digitsBox(l: TextLayoutResult, s: Spot.Note): Rect {
    val a = l.getBoundingBox(s.digits.first)
    val b = l.getBoundingBox(s.digits.last)
    return Rect(minOf(a.left, b.left), a.top, maxOf(a.right, b.right), a.bottom)
}

/** 각주 번호는 작으므로 좌우 12까지 누르는 자리로 삼는다(번호 위와 다른 링크는 글이 스스로 받는다). */
private fun Modifier.nearNotes(view: RichView, layout: () -> TextLayoutResult?, onNote: (Spot) -> Unit): Modifier = pointerInput(view) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val l = layout() ?: return@awaitEachGesture
        val hit = pickSpot(spotBoxes(view, l), down.position, NoteReach.toPx(), 0f) as? Spot.Note ?: return@awaitEachGesture
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        up.consume()
        onNote(hit)
    }
}

/** 커서가 첫 줄(또는 끝 줄)에 있는지. */
private fun line0(l: TextLayoutResult?, r: Rect?, first: Boolean): Boolean {
    if (l == null || r == null) return false
    val at = l.getLineForVerticalPosition(r.center.y)
    return if (first) at == 0 else at == l.lineCount - 1
}
