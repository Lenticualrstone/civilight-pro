package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.WebFiles
import kotlinx.browser.window
import kotlinx.coroutines.launch

private object WebSettingsPlatform : SettingsPlatform {
    override val appIcons: AppIconPort? = null
    override fun openUrl(url: String): Boolean = window.open(url, "_blank") != null
    override fun nameAndVersion(): Pair<String, String> = "Civilight Pro" to "웹"
}

@Composable
internal actual fun rememberSettingsPlatform(): SettingsPlatform = WebSettingsPlatform

@Composable
internal actual fun rememberThemeImporter(onResult: (Result<ThemeTokens>?) -> Unit): () -> Unit {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val cb = rememberUpdatedState(onResult)
    return remember {
        {
            WebFiles.pick(".json,application/json") { name, bytes ->
                when {
                    name == null -> cb.value(null)
                    bytes == null -> cb.value(Result.failure(IllegalStateException("파일을 읽을 수 없어요")))
                    bytes.size > 512 * 1024 -> cb.value(Result.failure(IllegalArgumentException("파일이 너무 커요")))  // ThemeParser.MAX_BYTES와 같음
                    else -> scope.launch { cb.value(runCatching { app.themes.importText(bytes.decodeToString()) }) }
                }
            }
        }
    }
}
