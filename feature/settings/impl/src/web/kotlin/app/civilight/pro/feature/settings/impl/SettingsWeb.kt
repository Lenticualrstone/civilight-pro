package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.civilight.pro.core.brand.AppIcon
import kotlinx.browser.window
import kotlinx.coroutines.await
import org.w3c.fetch.Response

/* SettingsAndroid.kt의 웹 짝. */

/** 웹 앱의 판 이름. 같은 사이트의 스크립트 꼬리표(`?v=` — Pages 배포 때 커밋 번호)에서 읽는다. */
@Composable
internal fun rememberAppVersion(): String = remember { "웹" + scriptMark().takeIf { it.isNotEmpty() && it != "dev" }?.let { " · $it" }.orEmpty() }

/** 앱 아이콘은 휴대폰에서만 바뀐다. 설정에 그 줄을 두지 않는다. */
@Composable
internal fun rememberAppIconTurn(): ((now: AppIcon, target: AppIcon) -> Boolean)? = null

/** 라이선스 전문(같은 사이트의 licenses/, 앱의 assets/licenses와 같은 파일). */
@Composable
internal fun rememberLicenseReader(): suspend (file: String) -> String? = Licensed

private val Licensed: suspend (String) -> String? = { file ->
    runCatching {
        val res = window.fetch("licenses/$file").await<Response>()
        check(res.ok)
        res.text().await<JsString>().toString()
    }.getOrNull()
}

private fun scriptMark(): String = js("(function () { var s = document.querySelector('script[src^=\"civilight.js\"]'); var m = s && /[?&]v=([^&]+)/.exec(s.getAttribute('src')); return m ? m[1] : ''; })()")
