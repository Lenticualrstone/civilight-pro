package app.civilight.pro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.civilight.pro.weblink.LocalWebLink

/** 브라우저는 화면 캡처를 막을 수 없다. 숨긴 프로젝트를 보고 있는지만 연결 쪽에 알린다(보던 중에 잠기면 안내). */
@Composable
internal fun SecureScreen(on: Boolean) {
    val link = LocalWebLink.current ?: return
    LaunchedEffect(link, on) { link.viewingVault(on) }
}
