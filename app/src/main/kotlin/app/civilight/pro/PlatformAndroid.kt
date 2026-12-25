package app.civilight.pro

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/** 캡처와 최근 앱 미리보기에서 가린다. 웹 버전에는 이런 것이 없어 아무 일도 하지 않는다. */
@Composable
internal fun SecureScreen(on: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(on, window) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
}
