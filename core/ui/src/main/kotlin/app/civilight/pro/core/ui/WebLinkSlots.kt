package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * QR 무선 연결이 다른 화면에 끼우는 조각(artifact research/qr-wireless-edit.md 7절 6번).
 * 연결 코드(core:link)와 연결 화면은 디버그 빌드에만 들어가므로 앱(디버그)이 채우고, 릴리스 빌드는 null —
 * 설정 · 앱 패널에 아무것도 보이지 않는다.
 */
@Stable
interface WebLinkSlots {
    /** 설정 맨 위: 「연결」 › 「웹에 연결」과, 이어져 있으면 「연결된 브라우저」(끊기). */
    @Composable
    fun SettingsSection()

    /** 앱 패널 「설정」 바로 위 한 줄(확정 시안 2026-12-12 결정 1)의 상태. */
    @Composable
    fun panel(): WebLinkPanel
}

/** 앱 패널 한 줄: 평소 「웹에 연결」, [connected]면 「웹과 연결됨」 + [browser]. */
data class WebLinkPanel(val connected: Boolean, val browser: String?)

val LocalWebLinkSlots = staticCompositionLocalOf<WebLinkSlots?> { null }
