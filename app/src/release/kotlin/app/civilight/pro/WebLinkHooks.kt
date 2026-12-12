package app.civilight.pro

import androidx.compose.runtime.Composable
import app.civilight.pro.core.ui.WebLinkSlots

/** 릴리스 빌드: QR 무선 연결이 없다(연결 코드 · 화면은 디버그 빌드만, `src/debug`의 같은 이름 참고). */
internal object WebLinkHooks {
    val slots: WebLinkSlots? = null

    @Composable
    fun Notice() {}
}
