@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class, ExperimentalWasmJsInterop::class)

package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.window.LocalActiveClipEventsTarget
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlinx.coroutines.await
import kotlin.js.Promise
import org.w3c.dom.HTMLElement

/*
 * 앱의 복사 · 붙이기 규칙(RichClip.kt)을 브라우저에 잇는다. 브라우저에서는 길이 둘이다.
 * - 메뉴의 「복사」 「붙여넣기」: Compose의 Clipboard. 그 안의 글은 나중에야(Promise) 읽히는데 규칙은 바로 읽어야 하므로,
 *   만들 때 글을 적어 두고([clipText]) 읽을 때는 글을 꺼내 다시 만든다([WebClipboard]).
 * - 자판(Ctrl/⌘ + C · X · V): 입력란이 브라우저의 사건에서 글을 바로 넣고 꺼낸다. 그 사이에 규칙을 끼운다([CompositionLocalProvider]).
 */

/** 웹 앱의 뿌리에 두는 클립보드. */
@Composable
fun rememberWebClipboard(): Clipboard { val base = LocalClipboard.current; return remember(base) { WebClipboard(base) } }

/** 클립보드에 든 것의 글. 이 창에서 만든 것과 [WebClipboard]가 읽어 준 것만 안다. */
fun clipText(entry: ClipEntry): String? = runCatching { entryText(entry.clipboardItems) }.getOrNull()

private class WebClipboard(private val real: Clipboard) : Clipboard by real {
    init { keepTexts() }

    /** 자판의 사건을 규칙에 통과시키는 동안: 진짜 클립보드 대신 여기서 주고받는다. */
    private var passing = false
    private var slot: ClipEntry? = null

    override suspend fun getClipEntry(): ClipEntry? {
        if (passing) return slot
        val entry = real.getClipEntry() ?: return null
        if (clipText(entry) != null) return entry
        val text = runCatching { readText(entry.clipboardItems).await<JsString?>()?.toString() }.getOrNull() ?: return entry
        return plainTextClip("글", text)
    }

    override suspend fun setClipEntry(clipEntry: ClipEntry?) { if (passing) slot = clipEntry else real.setClipEntry(clipEntry) }

    /** [text]를 [board]의 규칙에 통과시킨다. 통과하지 못하면 그대로. */
    fun pass(board: Clipboard, text: String, out: Boolean): String {
        if (text.isEmpty()) return text
        var got: String? = null
        passing = true
        try {
            slot = plainTextClip("글", text)
            val step: suspend () -> Unit = { if (out) board.setClipEntry(slot) else slot = board.getClipEntry() }
            step.startCoroutine(Continuation(EmptyCoroutineContext) { r -> if (r.isSuccess) got = slot?.let(::clipText) })
        } catch (_: Throwable) {
            got = null
        } finally { passing = false; slot = null }
        return got ?: text
    }
}

/**
 * RichClip.kt의 `CompositionLocalProvider(LocalClipboard provides …)`가 웹에서는 이것으로 불린다(tools/sync-app.py의 WEB_TWIN).
 * 그 안의 입력란이 브라우저의 복사 · 잘라내기 · 붙이기 사건을 듣는 자리에, 규칙을 거치는 자리를 끼운다.
 */
@Composable
internal fun CompositionLocalProvider(value: ProvidedValue<Clipboard>, content: @Composable () -> Unit) {
    val root = LocalClipboard.current.let { it as? WebClipboard ?: LocalWebRoot.current }
    val real = LocalRealTarget.current ?: LocalActiveClipEventsTarget.current
    androidx.compose.runtime.CompositionLocalProvider(value) {
        val board = LocalClipboard.current
        if (root == null) content()
        else {
            val target = remember(root, board, real) { { real()?.let { el -> tap(el, { root.pass(board, it, out = true) }, { root.pass(board, it, out = false) }) } } }
            androidx.compose.runtime.CompositionLocalProvider(LocalWebRoot provides root, LocalRealTarget provides real, LocalActiveClipEventsTarget provides target, content = content)
        }
    }
}

private val LocalWebRoot = androidx.compose.runtime.staticCompositionLocalOf<WebClipboard?> { null }
/** 겹쳐 두었을 때 안쪽 것이 바깥 규칙을 한 번 더 거치지 않게, 진짜 자리를 넘긴다. */
private val LocalRealTarget = androidx.compose.runtime.staticCompositionLocalOf<(() -> HTMLElement?)?> { null }

/** 글로 만든 Blob과 ClipboardItem의 글을 적어 둔다(브라우저는 그 자리에서 되읽게 해 주지 않는다). 한 번만. */
private fun keepTexts(): Unit = js("""{
    if (!window.civilightTexts && typeof ClipboardItem !== 'undefined') {
        const texts = window.civilightTexts = new WeakMap();
        const B = window.Blob, C = window.ClipboardItem;
        window.Blob = class Blob extends B {
            constructor(parts, options) { super(parts || [], options); if (parts && parts.length === 1 && typeof parts[0] === 'string') texts.set(this, parts[0]); }
        };
        window.ClipboardItem = class ClipboardItem extends C {
            constructor(data, options) {
                super(data, options);
                const t = data && data['text/plain'];
                const s = typeof t === 'string' ? t : t && typeof t === 'object' ? texts.get(t) : undefined;
                if (s !== undefined) texts.set(this, s);
            }
        };
    }
}""")

private fun entryText(items: JsAny?): String? = js("""(() => {
    const it = items && items[0], s = it && window.civilightTexts && window.civilightTexts.get(it);
    return s === undefined ? null : s;
})()""")

private fun readText(items: JsAny?): Promise<JsString?> = js("""(async () => {
    const it = items && items[0];
    return it && it.types.includes('text/plain') ? await (await it.getType('text/plain')).text() : null;
})()""")

/** [el] 대신 입력란에 건네는 자리. 듣는 이를 [el]에 달되, 사건의 글이 [out] · [into]를 거치게 한다. */
private fun tap(el: HTMLElement, out: (String) -> String, into: (String) -> String): HTMLElement = js("""(() => {
    const own = new Map();
    const through = (d, name, value) => Object.defineProperty(d, name, { configurable: true, value });
    // 화면에 달지 않는 빈 요소. 코틀린이 HTMLElement인지 확인하므로 모양만 같은 것을 건네면 그 자리에서 멎는다.
    return Object.assign(document.createElement('span'), {
        addEventListener(type, listener) {
            const f = (e) => {
                const d = e.clipboardData;
                if (d) {
                    const set = d.setData.bind(d), get = d.getData.bind(d);
                    through(d, 'setData', (k, v) => set(k, k === 'text/plain' ? out(v) : v));
                    through(d, 'getData', (k) => k === 'text/plain' ? into(get(k)) : get(k));
                }
                try { typeof listener === 'function' ? listener(e) : listener.handleEvent(e); }
                finally { if (d) { delete d.setData; delete d.getData; } }
            };
            own.set(listener, f); el.addEventListener(type, f);
        },
        removeEventListener(type, listener) { el.removeEventListener(type, own.get(listener)); own.delete(listener); }
    });
})()""")
