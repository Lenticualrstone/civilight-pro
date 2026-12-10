package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

actual fun koreanCollator(): Comparator<String> {
    val c = Collator.getInstance(Locale.KOREAN)
    return Comparator { a, b -> c.compare(a, b) }
}

actual fun localParts(epochMs: Long): LocalParts {
    val t = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return LocalParts(t.year, t.monthValue, t.dayOfMonth, t.hour, t.minute, t.dayOfWeek.value)
}

actual fun fullScreenDialogProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

@Composable
internal actual fun ClearDialogDim() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect { window.setDimAmount(0f) }
}

@Composable
internal actual fun SheetEscape(onDismiss: () -> Unit) = Unit
