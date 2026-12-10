package app.civilight.pro.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.browser.window

/** 브라우저 「동작 줄이기」(prefers-reduced-motion). */
@Composable
actual fun rememberSystemReducedMotion(): Boolean = remember {
    runCatching { window.matchMedia("(prefers-reduced-motion: reduce)").matches }.getOrDefault(false)
}
