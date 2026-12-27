package app.civilight.pro.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/**
 * 켜진 뒤로 처리기들(나중에 그려진 것이 위). 웹 앱 뿌리가 Esc 키에서 [dispatch]를 부른다.
 * [CvBack]과 core/ui의 `BackHandler`가 이 하나를 함께 쓴다 — 어느 쪽으로 달았든 맨 위 하나만 불린다.
 */
object WebBack {
    private class Entry(var enabled: Boolean, var onBack: () -> Unit)
    private val stack = ArrayList<Entry>()

    /** 위에서부터 켜진 처리기 하나를 부른다. 불렀으면 true. */
    fun dispatch(): Boolean {
        val e = stack.lastOrNull { it.enabled } ?: return false
        e.onBack()
        return true
    }

    /**
     * 지역 함수의 참조(`::back`)는 붙든 값이 달라도 서로 같다고 판정된다. 건너뛰거나 상태에 담아 견주면 옛것이 남으므로
     * 건너뛰지 않고 그려질 때마다 그대로 바꿔 쥔다.
     */
    @NonSkippableComposable
    @Composable
    fun Register(enabled: Boolean, onBack: () -> Unit) {
        val entry = remember { Entry(enabled, onBack) }
        SideEffect { entry.enabled = enabled; entry.onBack = onBack }
        DisposableEffect(entry) {
            stack += entry
            onDispose { stack -= entry }
        }
    }
}
