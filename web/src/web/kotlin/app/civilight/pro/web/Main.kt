package app.civilight.pro.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeViewport
import app.civilight.pro.CivilightRoot
import app.civilight.pro.core.designsystem.CvFonts
import app.civilight.pro.core.designsystem.WebBack
import app.civilight.pro.core.designsystem.WebFonts
import app.civilight.pro.weblink.LocalWebLink
import app.civilight.pro.weblink.WebKeys
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.civilight.pro.core.ui.LocalInFlight
import app.civilight.pro.core.ui.rememberWebClipboard
import app.civilight.pro.core.ui.toByteArray
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.khronos.webgl.ArrayBuffer
import org.w3c.dom.events.KeyboardEvent
import org.w3c.fetch.Response

/**
 * 웹 글꼴(같은 사이트의 fonts/ 아래, 둘 다 OFL — 라이선스 파일이 옆에 있음). 브라우저 안 그림(Skia)은 기기 글꼴을 못 쓰므로 직접 내려받는다.
 * 기본 글꼴 네 굵기는 앱에 든 파일 그대로(tools/sync-app.py가 옮김), 세리프는 웹에만 둔다.
 */
private val SANS_FONTS = listOf(
    "fonts/pretendard_regular.otf" to FontWeight.Normal, "fonts/pretendard_medium.otf" to FontWeight.Medium,
    "fonts/pretendard_semibold.otf" to FontWeight.SemiBold, "fonts/pretendard_bold.otf" to FontWeight.Bold,
)
private const val SERIF_FONT = "fonts/NanumMyeongjo-Regular.ttf"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        // 글꼴은 저장소를 여는 동안 함께 받는다. 처음 그리기 전에 글꼴 자리를 채워야 제목 · 본문이 제 글꼴로 나온다.
        val sansBytes = SANS_FONTS.map { (path, weight) -> async { fetchBytes(path)?.let { Font(path, it, weight) } } }
        val serifBytes = async { fetchBytes(SERIF_FONT) }
        // 웹은 휴대폰과 연결된 동안만 휴대폰 파일을 여는 창(연결 전용, 2026-12-10 시안 추천안).
        // 예전 브라우저 서재(저장소의 다른 열쇠들)는 지우지 않고 화면에서만 뺀다 — 되돌릴 수 있게.
        val (store, saved) = WebStore.open()
        val link = PhoneLinkModel(store, saved[PhoneLinkModel.LOCAL_SETTINGS_KEY])
        window.addEventListener("keydown", { onKey(it as KeyboardEvent) }, true)
        val sans = sansBytes.mapNotNull { it.await() }.takeIf { it.isNotEmpty() }?.let { FontFamily(it) }
        val serif = serifBytes.await()?.let { FontFamily(Font("NanumMyeongjo", it)) }
        // 「기기 글꼴」은 브라우저에서 쓸 수 없어 기본 글꼴로.
        val ui = sans ?: FontFamily.Default
        WebFonts.fonts = CvFonts(ui = ui, serif = serif ?: ui, device = ui)
        link.start()
        ComposeViewport(document.body!!) {
            WithFallbackFonts(listOfNotNull(sans, serif)) {
                LinkApp(link)
                // 첫 그림이 화면에 오른 뒤에 「불러오는 중」을 걷는다. 먼저 걷으면 빈 바탕이 번쩍인다.
                LaunchedEffect(Unit) { repeat(2) { withFrameNanos {} }; clearLoading() }
            }
        }
    }
}

/**
 * 브라우저 창에서 먼저 받는 자판(캡처 단계 — 글 칸에 커서가 있어도 여기로 먼저 온다).
 * - Esc = 뒤로. 글칸에 커서가 있으면 먼저 글칸을 놓는다(휴대폰에서 자판이 먼저 닫히는 것과 같은 차례).
 *   한글을 조합하는 중이면 조합을 끝내는 데 쓰이도록 둔다.
 * - Ctrl/⌘ + K = 검색. 브라우저의 주소창 찾기 대신.
 * - 조합 중의 Enter는 글자를 굳히는 것이다. 굳힌 뒤에 Enter가 한 번 더 오므로 앱에는 그것만 보낸다(두 번 먹지 않게).
 */
private fun onKey(k: KeyboardEvent) {
    val used = when {
        k.isComposing -> { if (k.key == "Enter") k.stopPropagation(); return }
        k.key == "Escape" -> WebBack.dispatch() || when (focusedOn()) {
            FIELD -> WebKeys.now?.let { it.leaveField(); true } ?: false
            // 초점이 창에만 있으면 화면(Compose)이 자판을 받지 못한다. 화면에 있으면 화면이 스스로 뒤로 간다.
            NOWHERE -> WebKeys.now?.let { it.back(); true } ?: false
            else -> false
        }
        (k.ctrlKey || k.metaKey) && !k.altKey && !k.shiftKey && k.code == "KeyK" -> WebKeys.now?.let { it.search(); true } ?: false
        else -> false
    }
    if (used) { k.preventDefault(); k.stopPropagation() }
}

private const val NOWHERE = 0
private const val FIELD = 1

/** 초점이 있는 곳: [FIELD] = Compose가 글칸 뒤에 두는 보이지 않는 입력 자리, 2 = 화면, [NOWHERE] = 그 밖. */
private fun focusedOn(): Int = js("""(() => {
    let a = document.activeElement;
    while (a && a.shadowRoot) a = a.shadowRoot.activeElement;
    return !a ? 0 : a.classList.contains('compose-backing-field') ? 1 : a.tagName === 'CANVAS' ? 2 : 0;
})()""")

private fun clearLoading(): Unit = js("window.civilightReady && window.civilightReady()")

/** 휴대폰과 이어진 동안 휴대폰의 앱 그대로, 그 위에 연결 전 · 끊김 화면. */
@Composable
private fun LinkApp(link: PhoneLinkModel) {
    Box(Modifier.fillMaxSize()) {
        val container = if (link.phase is LinkPhase.Connected) link.container else null
        if (container != null) key(link.generation) {
            // 휴대폰이 받았다고 하기 전에는 「저장됨」이라 하지 않는다.
            CompositionLocalProvider(LocalWebLink provides link, LocalInFlight provides (link.busy || link.stuck), LocalClipboard provides rememberWebClipboard()) {
                CivilightRoot(container = container, playIntro = false, pendingOpen = null, onOpenHandled = {})
            }
        }
        ThemeOf(container ?: link.themeContainer) {
            PageLook()
            LinkCover(link)
        }
    }
}

/** 같은 사이트의 파일을 받는다. 못 받으면 null(그 글꼴 자리는 기본 글꼴로). */
private suspend fun fetchBytes(path: String): ByteArray? = runCatching {
    val res = window.fetch(path).await<Response>()
    check(res.ok) { "${res.status}" }
    res.arrayBuffer().await<ArrayBuffer>().toByteArray()
}.onFailure { println("글꼴을 불러오지 못함($path): ${it.message}") }.getOrNull()

/** 글꼴을 지정하지 않은 글자(기본 글꼴)도 한글이 나오도록 받은 글꼴을 대체 글꼴로 올린 뒤 그린다. */
@Composable
private fun WithFallbackFonts(families: List<FontFamily>, content: @Composable () -> Unit) {
    val resolver = LocalFontFamilyResolver.current
    var ready by remember { mutableStateOf(families.isEmpty()) }
    LaunchedEffect(Unit) {
        families.forEach { runCatching { resolver.preload(it) } }
        ready = true
    }
    if (ready) content()
}
