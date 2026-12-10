package app.civilight.pro.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeViewport
import app.civilight.pro.CivilightRoot
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.AppStorage
import app.civilight.pro.core.designsystem.AppFonts
import app.civilight.pro.core.format.MemoryVfs
import app.civilight.pro.core.ui.WebBack
import app.civilight.pro.core.ui.LocalWebDesktop
import app.civilight.pro.core.ui.ShellCommands
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.ui.toByteArray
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
 * 웹 글꼴(같은 사이트의 fonts/ 아래, 둘 다 OFL — 라이선스 파일이 옆에 있음).
 * 테마 「조용한 잉크」 역할대로: 고딕 자리 = 프리텐다드, 명조 자리 = 나눔명조.
 * 브라우저 안 그림(Skia)은 기기 글꼴을 못 쓰므로 직접 내려받는다.
 */
private const val SANS_FONT = "fonts/Pretendard-Regular.otf"
private const val SERIF_FONT = "fonts/NanumMyeongjo-Regular.ttf"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        // 글꼴은 저장소를 여는 동안 함께 받는다. 처음 그리기 전에 글꼴 자리를 채워야 제목 · 본문이 제 글꼴로 나온다.
        val sansBytes = async { fetchBytes(SANS_FONT) }
        val serifBytes = async { fetchBytes(SERIF_FONT) }
        val (store, saved) = WebStore.open()
        val files = MemoryVfs(saved) { path, bytes -> store.put(path, bytes) }
        val storage = AppStorage(files) { dir, suffix ->
            Bundled.files.entries.filter { it.key.startsWith("$dir/") && it.key.endsWith(suffix) }.sortedBy { it.key }.map { it.value }
        }
        val container = AppContainer(storage)
        // Esc = 뒤로(안드로이드 뒤로 제스처와 같은 처리기).
        // 캡처 단계에서 받는다 — 글 칸에 커서가 있어도(그림 쪽이 키를 먼저 삼켜도) Esc가 뒤로로 간다.
        // ⌘K(윈도 Ctrl+K) = 찾기, ⌘\\ = 사이드바 접기 · 펼치기(Notion · ChatGPT 관례). 브라우저 기본 동작보다 먼저 받는다.
        window.addEventListener("keydown", { e ->
            val k = e as KeyboardEvent
            val mod = k.metaKey || k.ctrlKey
            when {
                k.key == "Escape" && WebBack.dispatch() -> { k.preventDefault(); k.stopPropagation() }
                mod && (k.key == "k" || k.key == "K") -> ShellCommands.search?.let { it(); k.preventDefault(); k.stopPropagation() }
                mod && k.key == "\\" -> ShellCommands.toggleSidebar?.let { it(); k.preventDefault(); k.stopPropagation() }
            }
        }, true)
        val sans = sansBytes.await()?.let { FontFamily(Font("Pretendard", it)) }
        val serif = serifBytes.await()?.let { FontFamily(Font("NanumMyeongjo", it)) }
        sans?.let { AppFonts.sans = it }
        serif?.let { AppFonts.serif = it }
        document.getElementById("loading")?.remove()
        ComposeViewport(document.body!!) {
            WithFallbackFonts(listOfNotNull(sans, serif)) {
                // 창이 넓으면(840dp 이상, 머티리얼 Expanded) 웹 서비스식 화면, 좁으면 휴대폰 화면 그대로.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalWebDesktop provides (maxWidth >= 840.dp)) {
                        CivilightRoot(container = container, playIntro = true, pendingOpen = null, onOpenHandled = {}, startAtLibrary = true)
                    }
                }
            }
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
