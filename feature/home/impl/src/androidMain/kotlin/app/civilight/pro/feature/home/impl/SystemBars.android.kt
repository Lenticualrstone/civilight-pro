package app.civilight.pro.feature.home.impl

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.civilight.pro.core.designsystem.Cv

@Composable
internal actual fun LightSystemBars(enabled: Boolean) {
    val view = LocalView.current
    val dark = Cv.colors.dark
    DisposableEffect(enabled, dark, view) {
        val window = view.context.findActivity()?.window
        if (window == null || !enabled) return@DisposableEffect onDispose { }
        val c = WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = false
        c.isAppearanceLightNavigationBars = false
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        onDispose {
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
            if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = true
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
