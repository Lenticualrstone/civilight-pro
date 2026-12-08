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

    private fun Intent?.viewUri(): Uri? = this?.takeIf { it.action == Intent.ACTION_VIEW }?.data
}
