package app.civilight.pro.feature.settings.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.brand.AppIconSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 설정 가운데 안드로이드에만 있는 것. 웹에서는 같은 이름의 함수를 따로 둔다.

/** 앱의 버전 이름. 읽지 못하면 빈 글. */
@Composable
internal fun rememberAppVersion(): String {
    val context = LocalContext.current
    return remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
}

/** 앱 아이콘 바꾸기. 못 바꾸면 false. 아이콘을 바꿀 수 없는 곳(웹)에서는 null이고, 설정에 그 줄을 두지 않는다. */
@Composable
internal fun rememberAppIconTurn(): ((now: AppIcon, target: AppIcon) -> Boolean)? {
    val context = LocalContext.current.applicationContext
    return remember(context) { { now, target -> AppIconSwitch.turn(context, now, target) } }
}

/** 라이선스 전문 읽기(assets/licenses). */
@Composable
internal fun rememberLicenseReader(): suspend (file: String) -> String? {
    val context = LocalContext.current.applicationContext
    return remember(context) { { file -> withContext(Dispatchers.IO) { runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }.getOrNull() } } }
}
