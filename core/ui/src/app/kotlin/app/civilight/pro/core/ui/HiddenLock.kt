package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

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
    /** 방금 제 설정 화면에서 숨긴 프로젝트. 거기 머무는 동안만 잠금 없이 이어서 본다. 다른 숨긴 것은 그대로 잠겨 있다. */
    var stay by mutableStateOf<String?>(null)
        private set
    private var lastActive = 0L

    fun unlock() { unlocked = true; touch() }
    fun lock() { unlocked = false; stay = null }

    fun keep(projectId: String) { stay = projectId; touch() }
    /** 지금 [projectId]에 들어와 있다. 숨기고 머물던 프로젝트를 떠났으면 그때부터 잠긴다. */
    fun at(projectId: String?) { if (stay != projectId) stay = null }

    /** 숨긴 [projectId]를 지금 보여도 되는지. */
    fun opens(projectId: String): Boolean = unlocked || stay == projectId
    /** 언젠가 다시 잠가야 하는 것이 열려 있는지. */
    val awake: Boolean get() = unlocked || stay != null

    /** 화면을 만지거나 고칠 때마다. */
    fun touch() { lastActive = monoMillis() }

    /** 풀린 지 오래(5분 넘게 쓰지 않음)면 true. */
    fun expired(): Boolean = awake && monoMillis() - lastActive > TIMEOUT_MS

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

