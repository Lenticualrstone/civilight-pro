package app.civilight.pro.core.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberDeviceAuth(): DeviceAuth {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    return remember(ctx, activity) {
        object : DeviceAuth {
            override val secure: Boolean get() = deviceSecure(ctx)
            override fun authenticate(title: String, onResult: (AuthResult) -> Unit) {
                val a = activity ?: return onResult(AuthResult.Unavailable("기기 인증 창을 열 수 없어요."))
                authenticateDevice(a, title, onResult)
            }
        }
    }
}

/** 이 기기에 화면 잠금(PIN · 패턴 · 비밀번호)이 있는지. 없으면 가린 항목을 열 방법이 없다. */
internal fun deviceSecure(context: Context): Boolean =
    (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

/** 기기 인증 창을 띄운다(지문 · 얼굴 또는 기기 PIN · 패턴). */
internal fun authenticateDevice(activity: Activity, title: String, onResult: (AuthResult) -> Unit) {
    if (!deviceSecure(activity)) {
        onResult(AuthResult.Unavailable("이 기기에 화면 잠금(PIN · 패턴 · 지문)이 없어요. 기기 설정에서 화면 잠금을 켜야 열 수 있어요."))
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
