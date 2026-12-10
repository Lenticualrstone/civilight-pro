package app.civilight.pro.feature.settings.impl

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.data.SettingsRepository
import app.civilight.pro.core.data.import
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.ui.LocalAppContainer
import kotlinx.coroutines.launch

@Composable
internal actual fun rememberSettingsPlatform(): SettingsPlatform {
    val ctx = LocalContext.current
    return remember(ctx) { AndroidSettingsPlatform(ctx) }
}

private class AndroidSettingsPlatform(private val ctx: Context) : SettingsPlatform {
    override val appIcons = object : AppIconPort {
        override fun reconcile(settings: SettingsRepository) = AppIconSwitcher.reconcile(ctx, settings)
        override fun switch(settings: SettingsRepository, previous: AppIcon, target: AppIcon) = AppIconSwitcher.switch(ctx, settings, previous, target)
    }

    /** 웹 링크를 연다(ACTION_VIEW). 열 앱이 없으면 false. */
    override fun openUrl(url: String): Boolean = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    override fun nameAndVersion(): Pair<String, String> {
        val name = runCatching { ctx.applicationInfo.loadLabel(ctx.packageManager).toString() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Civilight Pro"
        @Suppress("DEPRECATION")
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "알 수 없음"
        return name to version
    }
}

@Composable
internal actual fun rememberThemeImporter(onResult: (Result<ThemeTokens>?) -> Unit): () -> Unit {
    val app = LocalAppContainer.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cb = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) { cb.value(null); return@rememberLauncherForActivityResult } // 고르지 않고 닫음.
        scope.launch { cb.value(runCatching { app.themes.import(ctx, uri) }) }
    }
    return remember(launcher) { { launcher.launch(arrayOf("*/*")) } }
}
