package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

private fun cmpKo(a: String, b: String): Int = js("a.localeCompare(b, 'ko')")
private fun jsYear(ms: Double): Int = js("new Date(ms).getFullYear()")
private fun jsMonth(ms: Double): Int = js("new Date(ms).getMonth() + 1")
private fun jsDay(ms: Double): Int = js("new Date(ms).getDate()")
private fun jsHour(ms: Double): Int = js("new Date(ms).getHours()")
private fun jsMinute(ms: Double): Int = js("new Date(ms).getMinutes()")
private fun jsWeekday(ms: Double): Int = js("((new Date(ms).getDay() + 6) % 7) + 1")

actual fun koreanCollator(): Comparator<String> = Comparator { a, b -> cmpKo(a, b) }

actual fun localParts(epochMs: Long): LocalParts {
    val ms = epochMs.toDouble()
    return LocalParts(jsYear(ms), jsMonth(ms), jsDay(ms), jsHour(ms), jsMinute(ms), jsWeekday(ms))
}

actual fun fullScreenDialogProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false)

@Composable
internal actual fun ClearDialogDim() = Unit

@Composable
internal actual fun SheetEscape(onDismiss: () -> Unit) = WebBack.Register(true, onDismiss)
