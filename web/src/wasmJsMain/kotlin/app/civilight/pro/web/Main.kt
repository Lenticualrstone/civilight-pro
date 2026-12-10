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
import app.civilight.pro.core.format.MemoryVfs
import app.civilight.pro.core.ui.WebBack
import app.civilight.pro.core.ui.toByteArray
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.khronos.webgl.ArrayBuffer
import org.w3c.dom.events.KeyboardEvent
import org.w3c.fetch.Response

/** 한글 글꼴(같은 사이트의 fonts/ 아래). Skia(wasm)에는 한글 글꼴이 없어 이것을 빈 글자 대신 쓴다. */
private const val KOREAN_FONT = "fonts/NotoSansKR-Regular.ttf"

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        val (store, saved) = WebStore.open()
        val files = MemoryVfs(saved) { path, bytes -> store.put(path, bytes) }
        val storage = AppStorage(files) { dir, suffix ->
            Bundled.files.entries.filter { it.key.startsWith("$dir/") && it.key.endsWith(suffix) }.sortedBy { it.key }.map { it.value }
        }
        val container = AppContainer(storage)
        // Esc = 뒤로(안드로이드 뒤로 제스처와 같은 처리기).
        // 캡처 단계에서 받는다 — 글 칸에 커서가 있어도(그림 쪽이 키를 먼저 삼켜도) Esc가 뒤로로 간다.
        window.addEventListener("keydown", { e ->
            val k = e as KeyboardEvent
            if (k.key == "Escape" && WebBack.dispatch()) { k.preventDefault(); k.stopPropagation() }
        }, true)
        document.getElementById("loading")?.remove()
        ComposeViewport(document.body!!) {
            WithKoreanFont {
                CivilightRoot(container = container, playIntro = true, pendingOpen = null, onOpenHandled = {})
            }
        }
    }
}

/** 한글 글꼴을 내려받아 대체 글꼴로 미리 올린 뒤 그린다. 못 받으면 그대로 그린다(한글이 빈 상자로 보임). */
@Composable
private fun WithKoreanFont(content: @Composable () -> Unit) {
    val resolver = LocalFontFamilyResolver.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching {
            val res = window.fetch(KOREAN_FONT).await<Response>()
            check(res.ok) { "글꼴 없음" }
            val bytes = res.arrayBuffer().await<ArrayBuffer>().toByteArray()
            resolver.preload(FontFamily(Font("NotoSansKR", bytes)))
        }.onFailure { println("한글 글꼴을 불러오지 못함: ${it.message}") }
        ready = true
    }
    if (ready) content()
}
