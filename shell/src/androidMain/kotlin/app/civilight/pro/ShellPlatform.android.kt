package app.civilight.pro

import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberToaster(): (message: String, long: Boolean) -> Unit {
    val ctx = LocalContext.current
    return remember(ctx) { { m, long -> Toast.makeText(ctx, m, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() } }
}

@Composable
internal actual fun SecureWindow(secure: Boolean) {
    val activity = LocalActivity.current
    DisposableEffect(secure, activity) {
        val w = activity?.window
        if (secure) w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
}
