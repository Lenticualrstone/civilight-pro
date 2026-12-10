package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** 웹에는 기기 인증이 없다 — 가린 항목은 열 수 없다(동기화에서도 뺀다). */
@Composable
actual fun rememberDeviceAuth(): DeviceAuth = remember {
    object : DeviceAuth {
        override val secure: Boolean = false
        override fun authenticate(title: String, onResult: (AuthResult) -> Unit) =
            onResult(AuthResult.Unavailable("웹에서는 가린 항목을 열 수 없어요. 앱에서 열어 주세요."))
    }
}
