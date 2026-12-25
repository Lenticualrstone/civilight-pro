package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 웹 연결을 여는 문. 어느 화면에서나 같은 것을 누른다(메인 홈의 위 막대 · 사이드바 · 더 보기 · 설정).
 * 연결 코드와 판은 앱 모듈에 있다. 웹 버전에서는 휴대폰과 이어진 상태를 보이는 문이 된다.
 */
@Stable
interface LinkDoor {
    /** 줄의 이름: 앱에서는 「웹 연결」, 웹에서는 「휴대폰 연결」. */
    val title: String
    /** 사이드바와 설정에 보일 상태 한 낱말. 연결하지 않았으면 null. 읽으면 바뀔 때 다시 그려진다. */
    val label: String?
    /** 지금 웹에서 편집 중인지. */
    val live: Boolean
    /** 「웹 연결」을 누름: 스캐너(주소를 아직 본 적이 없으면 주소 안내)부터, 이어져 있으면 자세히. */
    fun start()
    fun disconnect()
    /** 설정 › 웹 연결의 속. */
    @Composable
    fun Settings()
}

val LocalLinkDoor = staticCompositionLocalOf<LinkDoor?> { null }
