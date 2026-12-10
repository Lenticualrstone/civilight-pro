package app.civilight.pro.core.effects

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 시스템 「동작 줄이기」(애니메이션 삭제) — 애니메이터 길이 배율이 0이면 참.
 * 연출마다 `reducedMotion` 처음 값으로 쓴다. 참이면 늘 도는 연출은 멈춘 그림, 순간 · 전환은 150ms 교차 페이드.
 */
@Composable
actual fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
