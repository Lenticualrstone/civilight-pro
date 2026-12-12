package app.civilight.pro

import androidx.compose.runtime.Composable
import app.civilight.pro.core.ui.WebLinkSlots
import app.civilight.pro.weblink.AppWebLinkSlots
import app.civilight.pro.weblink.WebEditNotice

/**
 * QR 무선 연결이 앱 화면에 끼어드는 곳. 0.5.0.0부터 정식 빌드에도 들어간다(사용자 지시 2026-12-12 「프리릴리즈」).
 */
internal object WebLinkHooks {
    /** 설정 등 다른 화면에 끼우는 조각(설정 › 「웹에 연결」). */
    val slots: WebLinkSlots? = AppWebLinkSlots

    /** 「웹에서 고치는 중」 안내(웹과 이어져 휴대폰이 읽기만일 때). */
    @Composable
    fun Notice() = WebEditNotice()
}
