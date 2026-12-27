package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalDensity
import app.civilight.pro.core.designsystem.WebBack

/** 뒤로 = Esc 키 · 브라우저 뒤로(웹 뿌리가 [WebBack.dispatch]를 부른다). */
@NonSkippableComposable
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = WebBack.Register(enabled, onBack)

@Composable
fun rememberPhotoPicker(onChosen: () -> Unit = {}, onPicked: (ByteArray?) -> Unit): () -> Unit {
    val chosen = rememberUpdatedState(onChosen)
    val cb = rememberUpdatedState(onPicked)
    return remember { { WebFiles.pick("image/*") { _, bytes -> if (bytes != null) chosen.value(); cb.value(bytes) } } }
}

@Composable
fun imeTargetBottom(): Int = WindowInsets.ime.getBottom(LocalDensity.current)

@OptIn(ExperimentalComposeUiApi::class)
fun plainTextClip(@Suppress("UNUSED_PARAMETER") label: String, text: String): ClipEntry = ClipEntry.withPlainText(text)

fun koreanCollator(): Comparator<String> = Comparator { a, b -> cmpKo(a, b) }

fun localParts(epochMs: Long): LocalParts {
    val ms = epochMs.toDouble()
    return LocalParts(jsYear(ms), jsMonth(ms), jsDay(ms), jsHour(ms), jsMinute(ms), jsWeekday(ms))
}

/** 글을 다른 앱으로: 브라우저에 공유 창이 있으면 그것, 없으면 복사. */
@Composable
fun rememberTextSender(): (text: String) -> Unit = { text -> sendText(text) }

private fun cmpKo(a: String, b: String): Int = js("a.localeCompare(b, 'ko')")
private fun jsYear(ms: Double): Int = js("new Date(ms).getFullYear()")
private fun jsMonth(ms: Double): Int = js("new Date(ms).getMonth() + 1")
private fun jsDay(ms: Double): Int = js("new Date(ms).getDate()")
private fun jsHour(ms: Double): Int = js("new Date(ms).getHours()")
private fun jsMinute(ms: Double): Int = js("new Date(ms).getMinutes()")
private fun jsWeekday(ms: Double): Int = js("((new Date(ms).getDay() + 6) % 7) + 1")
private fun sendText(text: String) {
    js("(navigator.share ? navigator.share({ text: text }) : navigator.clipboard.writeText(text)).catch(function () {})")
}
