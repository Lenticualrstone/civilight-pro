package app.civilight.pro

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.content.ComponentName
import android.content.pm.PackageManager
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.data.AppContainer

class CivilightApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class MainActivity : ComponentActivity() {
    /** 밖에서 연 `.cvlt` 파일(ACTION_VIEW). 앱이 가져온 뒤 null로. */
    private var pendingOpen by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingOpen = intent.viewUri()
        val container = (application as CivilightApp).container
        reconcileAppIcon(container)
        val firstLaunch = savedInstanceState == null
        setContent {
            CivilightRoot(
                container = container,
                playIntro = firstLaunch,
                pendingOpen = pendingOpen,
                onOpenHandled = { pendingOpen = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.viewUri()?.let { pendingOpen = it }
    }

    /** 실제로 켜진 아이콘 별칭과 설정이 다르면 별칭(런처가 보는 것)을 믿는다. 시작 장면이 맞는 아이콘을 그리게. */
    private fun reconcileAppIcon(container: AppContainer) {
        runCatching {
            val pm = packageManager
            val enabled = AppIcons.All.firstOrNull { icon ->
                val cn = ComponentName(packageName, AppIcons.aliasName(icon))
                when (pm.getComponentEnabledSetting(cn)) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.id == AppIcons.DEFAULT_ID
                    else -> false
                }
            } ?: return
            if (container.settings.settings.value.appIcon != enabled.id) container.settings.setAppIcon(enabled.id)
        }
    }

    private fun Intent?.viewUri(): Uri? = this?.takeIf { it.action == Intent.ACTION_VIEW }?.data
}
