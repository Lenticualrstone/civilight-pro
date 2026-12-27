package app.civilight.pro.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineBreak
import kotlinx.browser.window
import org.w3c.dom.events.Event

/* PlatformAndroid.kt의 웹 짝. */

/** 브라우저의 「동작 줄이기」(prefers-reduced-motion). 켜 둔 채로 바꿔도 바로 따라간다. */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val query = remember { window.matchMedia("(prefers-reduced-motion: reduce)") }
    var reduced by remember { mutableStateOf(query.matches) }
    DisposableEffect(query) {
        val seen: (Event) -> Unit = { reduced = query.matches }
        query.addEventListener("change", seen)
        reduced = query.matches
        onDispose { query.removeEventListener("change", seen) }
    }
    return reduced
}

/** 받아 온 글꼴. 웹 앱 뿌리가 처음 그리기 전에 채운다(브라우저 안 그림은 기기 글꼴을 쓰지 못한다). */
object WebFonts {
    var fonts: CvFonts = CvFonts(ui = FontFamily.Default, serif = FontFamily.Default, device = FontFamily.Default)
}

fun platformFonts(): CvFonts = WebFonts.fonts

/** 뒤로 = Esc. */
@NonSkippableComposable
@Composable
fun CvBack(enabled: Boolean = true, onBack: () -> Unit) = WebBack.Register(enabled, onBack)

// ── 줄 바꿈 ──────────────────────────────────────────────
// 안드로이드의 LineBreak는 세 가지(전략 · 엄격함 · 낱말)를 따로 고르지만 웹의 LineBreak에는 정해진 셋(Simple · Heading · Paragraph)만 있다.
// Theme.kt의 `LineBreak(strategy = …, strictness = …, wordBreak = …)`가 그대로 지어지도록 같은 모양을 두고, 가장 가까운 것으로 잇는다.
internal class BreakStrategy private constructor() { val Simple = "simple"; val HighQuality = "high"; val Balanced = "balanced"; companion object { val All = BreakStrategy() } }
internal class BreakStrictness private constructor() { val Default = 0; val Loose = 1; val Normal = 2; val Strict = 3; companion object { val All = BreakStrictness() } }
internal class BreakWord private constructor() { val Default = 0; val Phrase = 1; companion object { val All = BreakWord() } }

internal val LineBreak.Companion.Strategy: BreakStrategy get() = BreakStrategy.All
internal val LineBreak.Companion.Strictness: BreakStrictness get() = BreakStrictness.All
internal val LineBreak.Companion.WordBreak: BreakWord get() = BreakWord.All

@Suppress("FunctionName", "UNUSED_PARAMETER")
internal fun LineBreak(strategy: String, strictness: Int, wordBreak: Int): LineBreak = when (strategy) {
    "high" -> LineBreak.Paragraph
    "balanced" -> LineBreak.Heading
    else -> LineBreak.Simple
}
