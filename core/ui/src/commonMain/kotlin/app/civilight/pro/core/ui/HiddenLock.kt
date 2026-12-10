package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.time.TimeSource


private val clockStart = TimeSource.Monotonic.markNow()
private fun monoMillis(): Long = clockStart.elapsedNow().inWholeMilliseconds

/** 가린 항목이 지금 풀려 있는지와 마지막으로 쓴 때. 앱에 하나. */
@Stable
class HiddenSession {
    var unlocked by mutableStateOf(false)
        private set
    private var lastActive = 0L

    fun unlock() { unlocked = true; touch() }
    fun lock() { unlocked = false }

    /** 화면을 만지거나 고칠 때마다. */
    fun touch() { lastActive = monoMillis() }

    /** 풀린 지 오래(5분 넘게 쓰지 않음)면 true. */
    fun expired(): Boolean = unlocked && monoMillis() - lastActive > TIMEOUT_MS

    companion object {
        const val TIMEOUT_MS = 5 * 60 * 1000L
    }
}

val LocalHiddenSession = staticCompositionLocalOf { HiddenSession() }

sealed interface AuthResult {
    data object Success : AuthResult
    data object Cancelled : AuthResult
    data class Unavailable(val message: String) : AuthResult
}


/** 기기 인증(지문 · 얼굴 · 기기 PIN). 안드로이드는 BiometricPrompt, 웹은 없음(가린 항목을 열 수 없다). */
interface DeviceAuth {
    /** 이 기기에 화면 잠금(PIN · 패턴 · 비밀번호)이 있는지. 없으면 가린 항목을 열 방법이 없다. */
    val secure: Boolean
    /** 가린 항목 화면이 캡처 · 최근 앱 미리보기에서 가려지는지(안드로이드 FLAG_SECURE). 웹은 막지 못한다. */
    val blocksCapture: Boolean get() = true
    /** 기기 인증 창을 띄운다. */
    fun authenticate(title: String, onResult: (AuthResult) -> Unit)
}

@Composable
expect fun rememberDeviceAuth(): DeviceAuth
