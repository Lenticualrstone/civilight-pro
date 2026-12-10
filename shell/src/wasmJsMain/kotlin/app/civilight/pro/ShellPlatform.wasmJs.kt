package app.civilight.pro

import androidx.compose.runtime.Composable
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement

/** 웹 알림: 화면 아래 가운데 작은 띠(2.5초 · 길게 4.5초). 앱 그림(캔버스) 위에 HTML로 띄운다. */
private fun webToast(message: String, long: Boolean) {
    val el = document.createElement("div") as HTMLElement
    el.textContent = message
    el.setAttribute("role", "status")
    el.style.cssText = "position:fixed;left:50%;bottom:32px;transform:translateX(-50%);max-width:80vw;" +
        "padding:10px 16px;border-radius:8px;background:rgba(20,20,22,.92);color:#fff;" +
        "font:14px/1.4 sans-serif;z-index:10;pointer-events:none"
    document.body?.appendChild(el)
    window.setTimeout({ el.remove(); null }, if (long) 4500 else 2500)
}

@Composable
internal actual fun rememberToaster(): (message: String, long: Boolean) -> Unit = ::webToast

@Composable
internal actual fun SecureWindow(secure: Boolean) = Unit
