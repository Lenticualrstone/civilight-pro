package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Mark
import kotlinx.coroutines.launch

// ───────────────────── 편집기 상태(문서 하나) ─────────────────────

/** 막대 위에 뜨는 것(늘 막대에 붙고 높이가 정해져 있다). */
internal sealed interface Popup {
    /** 링크할 문서 후보. 원문 [start, end)를 링크로 바꾼다. [label]이 있으면 고른 글을 이름표로. */
    data class Links(val field: String, val start: Int, val end: Int, val query: String, val label: String?, val typed: Boolean) : Popup
    /** 방금 넣은 각주의 내용 칸. */
    data class Note(val field: String, val noteId: String) : Popup
    /** 지금 블록을 다른 글 블록으로 바꾸기. */
    data class Change(val blockId: String) : Popup
    /** 콜아웃 종류 · 접어 두기. */
    data class CalloutKind(val blockId: String) : Popup
    /** 커서가 링크 위: 「열기」. */
    data class OpenLink(val pageId: String, val title: String) : Popup
}

/** 칸 하나를 바깥(막대 · 팝업)에서 다루는 손잡이. */
internal class FieldHandle(
    val blockId: String,
    val value: () -> TextFieldValue,
    val set: (TextFieldValue) -> Unit,
    val focus: () -> Unit,
    val bringCursor: () -> Unit,
)

@Stable
internal class EditorState {
    /** 커서가 있는 칸(키 = 블록 id 또는 「블록 id:title」 등). */
    var activeField by mutableStateOf<String?>(null)
    var popup by mutableStateOf<Popup?>(null)
    /** 글쇠판 자리에 연 「블록 넣기」 판과 그 높이. */
    var sheet by mutableStateOf(false)
    var sheetHeightPx by mutableIntStateOf(0)
    /** 잠긴 문서에서 「이 블록 고치기」로 연 블록. */
    var lockedEdit by mutableStateOf<String?>(null)
    /** 「블록 넣기」가 넣을 자리(이 블록 아래). null이면 커서 블록 아래. */
    var insertAfter by mutableStateOf<String?>(null)
    /** 다음에 초점을 줄 칸과 커서(원문 위치, null이면 끝). */
    var pendingFocus by mutableStateOf<Pair<String, Int?>?>(null)
    val fields = HashMap<String, FieldHandle>()

    val activeBlockId: String? get() = activeField?.substringBefore(':')
    fun handle(): FieldHandle? = activeField?.let { fields[it] }

    fun focus(field: String, at: Int? = null) { pendingFocus = field to at }

    /** 커서가 움직였을 때: `[[` 후보 · 링크 「열기」. */
    fun onCursor(field: String, v: TextFieldValue, ctx: RichCtx) {
        val p = popup
        if (p is Popup.Note || p is Popup.Change || p is Popup.CalloutKind) return
        if (p is Popup.Links && !p.typed) return // 버튼으로 연 후보는 고를 때까지 둔다
        val sel = v.selection
        if (sel.collapsed) {
            val c = sel.end
            val text = v.text
            val open = text.lastIndexOf("[[", c - 1)
            if (open >= 0 && c - open >= 2) {
                val q = text.substring(open + 2, c)
                if (!q.contains("]]") && !q.contains('\n') && !q.contains("[[") && q.length <= 40) {
                    popup = Popup.Links(field, open, c, q, null, typed = true)
                    return
                }
            }
            // 링크 덩어리에 붙은 커서: 「열기」
            val seg = WikiText.parse(text).filterIsInstance<WikiText.Seg.Link>().firstOrNull { c in it.srcStart..it.srcEnd }
            val target = seg?.let { ctx.target(it.ref) }
            popup = if (seg != null && target != null) Popup.OpenLink(target.id, ctx.label(seg)) else null
            return
        }
        if (p is Popup.Links || p is Popup.OpenLink) popup = null
    }
}

/**
 * 커서 띠: 위 = 위 끝에서 한 줄 아래, 아래 = 막대(또는 팝업) 한 줄 위.
 * 띠 안이면 움직이지 않고, 넘으면 넘은 만큼만(가운데로 다시 맞추지 않는다).
 */
@OptIn(ExperimentalFoundationApi::class)
internal class CursorBandSpec(private val marginPx: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val top = marginPx.coerceAtMost(containerSize / 3)
        val bottom = containerSize - top
        val end = offset + size
        return when {
            // 띠보다 크면: 이미 띠를 덮고 있으면 그대로, 아니면 앞 끝을 맞춘다.
            size > bottom - top -> if (offset <= top && end >= bottom) 0f else if (offset > top) offset - top else end - bottom
            offset < top -> offset - top
            end > bottom -> end - bottom
            else -> 0f
        }
    }
}

// ───────────────────── 블록 몸짓 ─────────────────────

/**
 * 블록 몸짓 하나로: 누름(짧게) · 꾹(메뉴) · 꾹 누른 채 움직이기(끌기).
 * 짧게 누른 뒤 움직이면 아무것도 하지 않는다(문서 스크롤에 맡김).
 */
internal suspend fun PointerInputScope.blockGestures(
    onTap: ((Offset) -> Unit)?,
    onLong: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onRelease: (dragged: Boolean) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        var moved = false
        val tapUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull null
                if (c.changedToUp()) return@withTimeoutOrNull c
                if ((c.position - down.position).getDistance() > slop || c.isConsumed) { moved = true; return@withTimeoutOrNull null }
            }
            @Suppress("UNREACHABLE_CODE") null
        }
        if (tapUp != null) {
            if (onTap != null && !tapUp.isConsumed) { onTap(tapUp.position); tapUp.consume() }
            return@awaitEachGesture
        }
        if (moved) return@awaitEachGesture
        // 꾹
        onLong()
        var dragging = false
        var total = 0f
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            if (c.changedToUp() || !c.pressed) { c.consume(); break }
            val dy = c.position.y - c.previousPosition.y
            total += dy
            if (!dragging && (c.position - down.position).getDistance() > slop) { dragging = true; onDragStart() }
            if (dragging) onDrag(dy)
            c.consume()
        }
        onRelease(dragging)
    }
}

/** 블록 몸짓 묶음(블록 · 칸이 같이 쓴다). */
internal class BlockActions(
    val onLong: () -> Unit,
    val onDragStart: () -> Unit,
    val onDrag: (Float) -> Unit,
    val onRelease: (Boolean) -> Unit,
)

// ───────────────────── 글 칸 ─────────────────────

/**
 * 블록 안 글 칸 하나(제자리 편집).
 * - 칸이 가진 [TextFieldValue]가 기준이다. 초점이 있는 동안 문서 쪽 글을 밀어 넣지 않는다(한글 조합이 깨지지 않게).
 * - 링크 · 각주 덩어리, 서식 기호는 [WikiEditTransformation]으로 숨기고 모양만 보인다.
 * - 초점이 없을 때는 위에 덮개: 누르면 그 자리에 커서, 꾹 누르면 블록 메뉴 · 끌기.
 * - 커서 줄이 바뀔 때만 커서를 띠 안으로 맞춘다(글쇠 하나 · 조합마다 하지 않는다).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlockField(
    field: String,
    blockId: String,
    value: String,
    onValue: (String) -> Unit,
    ctx: RichCtx,
    editor: EditorState,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = false,
    onNext: (() -> Unit)? = null,
    onEmptyBackspace: (() -> Unit)? = null,
    actions: BlockActions? = null,
    formatting: Boolean = true,
) {
    var tfv by remember(field) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var focused by remember { mutableStateOf(false) }
    // 초점이 없을 때만 문서 쪽 글을 받아들인다.
    if (!focused && tfv.text != value) tfv = TextFieldValue(value, TextRange(value.length))
    val transformation = remember(ctx) { WikiEditTransformation(ctx) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val focusRequester = remember { FocusRequester() }
    val bring = remember { BringIntoViewRequester() }
    var lastLine by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val onValueLatest by rememberUpdatedState(onValue)
    val accent = Cv.colors.accent

    fun cursorRect(v: TextFieldValue = tfv): Rect? {
        val l = layout ?: return null
        val t = transformation.view(v.text).transformed.offsetMapping.originalToTransformed(v.selection.end)
        return l.getCursorRect(t.coerceIn(0, l.layoutInput.text.length))
    }

    fun bringCursor() {
        val r = cursorRect() ?: return
        scope.launch { bring.bringIntoView(r) }
    }

    fun accept(v: TextFieldValue) {
        val old = tfv.text
        var next = v
        if (v.text != old) WikiText.normalizeEdit(old, v.text)?.let { (t, c) -> next = TextFieldValue(t, TextRange(c)) }
        tfv = next
        if (next.text != old) onValueLatest(next.text)
        editor.onCursor(field, next, ctx)
    }

    DisposableEffect(field) {
        editor.fields[field] = FieldHandle(
            blockId = blockId,
            value = { tfv },
            set = { v -> accept(v) },
            focus = { runCatching { focusRequester.requestFocus() }; keyboard?.show() },
            bringCursor = { bringCursor() },
        )
        onDispose { editor.fields.remove(field) }
    }
    LaunchedEffect(editor.pendingFocus) {
        val pf = editor.pendingFocus ?: return@LaunchedEffect
        if (pf.first != field) return@LaunchedEffect
        editor.pendingFocus = null
        val at = (pf.second ?: tfv.text.length).coerceIn(0, tfv.text.length)
        tfv = tfv.copy(selection = TextRange(at))
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    val spoilerColor = Cv.colors.subtle
    Box(modifier) {
        BasicTextField(
            value = tfv,
            onValueChange = { accept(it) },
            textStyle = style.copy(color = if (style.color.isUnspecifiedColor()) MaterialTheme.colorScheme.onSurface else style.color),
            cursorBrush = SolidColor(accent),
            visualTransformation = transformation,
            singleLine = singleLine,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                imeAction = if (onNext != null) ImeAction.Next else ImeAction.Default,
            ),
            keyboardActions = KeyboardActions(onNext = { onNext?.invoke() }),
            onTextLayout = { l ->
                layout = l
                if (focused) {
                    val t = transformation.view(tfv.text).transformed.offsetMapping.originalToTransformed(tfv.selection.end)
                    val line = l.getLineForOffset(t.coerceIn(0, l.layoutInput.text.length))
                    if (line != lastLine) { lastLine = line; bringCursor() }
                }
            },
            modifier = Modifier
                .focusRequester(focusRequester)
                .bringIntoViewRequester(bring)
                .onFocusChanged {
                    focused = it.isFocused
                    lastLine = -1
                    if (it.isFocused) {
                        editor.activeField = field
                        editor.onCursor(field, tfv, ctx)
                    }
                }
                .onPreviewKeyEvent { e ->
                    if (onEmptyBackspace != null && e.type == KeyEventType.KeyDown && e.key == Key.Backspace && tfv.text.isEmpty()) {
                        onEmptyBackspace(); true
                    } else false
                }
                .then(
                    if (formatting) Modifier.appendTextContextMenuComponents {
                        val sel = tfv.selection
                        if (!sel.collapsed) {
                            for (m in Mark.entries) {
                                val on = WikiText.hasMark(tfv.text, sel.min, sel.max, m)
                                item(key = "fmt-${m.name}", label = if (on) "${m.label()} 풀기" else m.label()) {
                                    val (t, a, b) = WikiText.toggleMark(tfv.text, sel.min, sel.max, m)
                                    accept(TextFieldValue(t, TextRange(a, b)))
                                    close()
                                }
                            }
                            separator()
                        }
                    } else Modifier,
                )
                .drawBehind {
                    // 편집 중 스포일러 = 점선 면
                    val l = layout ?: return@drawBehind
                    val spoilers = transformation.view(tfv.text).spoilers
                    if (spoilers.isEmpty()) return@drawBehind
                    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                    for (r in spoilers) {
                        if (r.isEmpty() || r.last >= l.layoutInput.text.length) continue
                        val path = l.getPathForRange(r.first, r.last + 1)
                        drawPath(path, spoilerColor.copy(alpha = 0.12f))
                        drawPath(path, spoilerColor, style = Stroke(width = 1.dp.toPx(), pathEffect = dash))
                    }
                },
            decorationBox = { inner ->
                Box {
                    if (tfv.text.isEmpty() && placeholder != null) {
                        Text(placeholder, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)))
                    }
                    inner()
                }
            },
        )
        // 초점이 없을 때 덮개: 누르면 그 자리에 커서, 꾹 = 블록 메뉴 · 끌기.
        if (!focused) Box(
            Modifier
                .matchParentSize()
                .pointerInput(field, actions) {
                    blockGestures(
                        onTap = { pos ->
                            val l = layout
                            val at = if (l == null) tfv.text.length else {
                                val t = l.getOffsetForPosition(pos)
                                transformation.view(tfv.text).transformed.offsetMapping.transformedToOriginal(t)
                            }
                            tfv = tfv.copy(selection = TextRange(at.coerceIn(0, tfv.text.length)))
                            runCatching { focusRequester.requestFocus() }
                            keyboard?.show()
                        },
                        onLong = { actions?.onLong?.invoke() },
                        onDragStart = { actions?.onDragStart?.invoke() },
                        onDrag = { actions?.onDrag?.invoke(it) },
                        onRelease = { actions?.onRelease?.invoke(it) },
                    )
                },
        )
    }
}

private fun androidx.compose.ui.graphics.Color.isUnspecifiedColor() = this == androidx.compose.ui.graphics.Color.Unspecified

internal fun Mark.label(): String = when (this) {
    Mark.Bold -> "굵게"
    Mark.Italic -> "기울임"
    Mark.Strike -> "취소선"
    Mark.Spoiler -> "스포일러"
}
