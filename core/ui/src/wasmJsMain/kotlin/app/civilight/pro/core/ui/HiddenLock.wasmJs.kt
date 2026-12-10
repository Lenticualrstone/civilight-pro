package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * 웹에는 기기 인증이 없다. 휴대폰과 연결돼 있고 휴대폰에서 기밀 서고를 「웹에서도 열기」 했을 때만 열린다
 * (사용자 결정 2026-12-10 가안). 그 밖에는 웹에 가린 항목 파일이 오지 않는다.
 */
object WebVaultGate {
    var open: Boolean = false
}

@Composable
actual fun rememberDeviceAuth(): DeviceAuth = remember {
    object : DeviceAuth {
        override val secure: Boolean = true
        override val blocksCapture: Boolean = false
        override fun authenticate(title: String, onResult: (AuthResult) -> Unit) =
            onResult(
                if (WebVaultGate.open) AuthResult.Success
                else AuthResult.Unavailable("휴대폰에서 먼저 열어 주세요. 휴대폰의 「웹에 연결」 화면에서 「웹에서도 열기」를 누르면 여기에도 보여요."),
            )
    }
}
