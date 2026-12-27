package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.civilight.pro.core.designsystem.LocalConfirm

/**
 * 웹에는 기기 인증이 없다. 휴대폰에서 숨긴 프로젝트를 웹에도 열어 준 동안만 열린다.
 * 그 밖에는 웹에 숨긴 프로젝트의 파일이 오지 않는다.
 */
object WebVaultGate {
    var open: Boolean = false
}

@Composable
fun rememberDeviceAuth(): DeviceAuth = remember {
    object : DeviceAuth {
        override val secure: Boolean = true
        override val blocksCapture: Boolean = false
        override fun authenticate(title: String, onResult: (AuthResult) -> Unit) = onResult(
            if (WebVaultGate.open) AuthResult.Success else AuthResult.Unavailable("휴대폰에서 먼저 열기 · 연결 막대를 눌러 「숨긴 프로젝트」 열기"),
        )
    }
}

/** 숨길지는 휴대폰만 안다(설정은 오가지 않음). 웹에서 숨기면 다시 연결할 때 풀려 보이므로, 휴대폰에서 하라고 알리고 막는다. */
@Composable
fun rememberSecureAsk(): () -> Boolean {
    val confirm = LocalConfirm.current
    return remember(confirm) { { confirm.tell("휴대폰에서 숨기기", "숨김은 휴대폰에만 저장\n휴대폰의 프로젝트 설정에서 선택"); false } }
}
