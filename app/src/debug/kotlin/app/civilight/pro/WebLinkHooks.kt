package app.civilight.pro

import androidx.compose.runtime.Composable
import app.civilight.pro.core.ui.WebLinkSlots
import app.civilight.pro.weblink.DebugWebLinkSlots
import app.civilight.pro.weblink.WebEditNotice

/**
 * QR 무선 연결이 앱 화면에 끼어드는 곳(디버그 빌드). 릴리스 빌드는 같은 이름의 빈 것(`src/release`)을 쓴다 —
 * 연결 코드(core:link)와 연결 화면은 디버그 빌드에만 들어간다.
 */
internal object WebLinkHooks {
    /** 설정 등 다른 화면에 끼우는 조각(설정 › 「웹에 연결」). */
    val slots: WebLinkSlots? = DebugWebLinkSlots

    /** 「웹에서 고치는 중」 안내(웹과 이어져 휴대폰이 읽기만일 때). */
    @Composable
    fun Notice() = WebEditNotice()
}
