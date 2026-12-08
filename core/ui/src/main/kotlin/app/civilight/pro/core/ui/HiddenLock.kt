package app.civilight.pro.core.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/*
 * 가린 항목 잠금(시안 13 · 1 · 3부).
 * - 「가린 항목」을 열면 기기 인증 창(지문 · 얼굴 · 기기 PIN · 패턴)이 저절로 뜬다. 앱 비밀번호는 따로 두지 않는다.
 * - 풀린 뒤 5분 동안 보거나 고치지 않으면 다시 잠긴다([HiddenSession.TIMEOUT_MS]).
 * - 앱 안의 잠금일 뿐 파일을 암호화하지는 않는다.
 * 참고: Android 개발자 문서 「생체 인식 인증 대화상자 표시」(BiometricPrompt, DEVICE_CREDENTIAL 대체) — research/side-panels.md.
 */

/** 가린 항목이 지금 풀려 있는지와 마지막으로 쓴 때. 앱에 하나. */
@Stable
class HiddenSession {
    var unlocked by mutableStateOf(false)
        private set
    private var lastActive = 0L

    fun unlock() { unlocked = true; touch() }
    fun lock() { unlocked = false }

    /** 화면을 만지거나 고칠 때마다. */
    fun touch() { lastActive = SystemClock.elapsedRealtime() }

    /** 풀린 지 오래(5분 넘게 쓰지 않음)면 true. */
    fun expired(): Boolean = unlocked && SystemClock.elapsedRealtime() - lastActive > TIMEOUT_MS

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

/** 이 기기에 화면 잠금(PIN · 패턴 · 비밀번호)이 있는지. 없으면 가린 항목을 열 방법이 없다. */
fun deviceSecure(context: Context): Boolean =
    (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

/** 기기 인증 창을 띄운다(지문 · 얼굴 또는 기기 PIN · 패턴). */
fun authenticateDevice(activity: Activity, title: String, onResult: (AuthResult) -> Unit) {
    if (!deviceSecure(activity)) {
        onResult(AuthResult.Unavailable("이 기기에 화면 잠금(PIN · 패턴 · 지문)이 없어요. 기기 설정에서 화면 잠금을 켜야 가린 항목을 열 수 있어요."))
        return
    }
    val builder = BiometricPrompt.Builder(activity).setTitle(title)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION")
        builder.setDeviceCredentialAllowed(true)
    }
    val prompt = runCatching { builder.build() }.getOrElse {
        onResult(AuthResult.Unavailable("기기 인증 창을 열 수 없어요."))
        return
    }
    prompt.authenticate(
        CancellationSignal(),
        activity.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(AuthResult.Success)
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_TIMEOUT
                onResult(if (cancelled) AuthResult.Cancelled else AuthResult.Unavailable(errString.toString()))
            }
        },
    )
}
