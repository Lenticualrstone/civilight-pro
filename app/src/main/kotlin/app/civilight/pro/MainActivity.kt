package app.civilight.pro

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.civilight.pro.core.brand.AppIconSwitch
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.ShareToNote
import android.widget.Toast
import kotlinx.coroutines.launch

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
    private var pendingOpen by mutableStateOf<DocRef?>(null)
    /** 공유하기로 받아 만든 조사 노트 메모 id. 앱이 그 메모를 연 뒤 null로. */
    private var pendingNote by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 앱의 첫 그림이 시스템 스플래시와 같으므로 사라지는 움직임 없이 바로 넘겨받는다.
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as CivilightApp).container
        matchAppIcon(container)
        // 처음 만들 때만(다시 만들 때 같은 파일 · 같은 공유를 두 번 받지 않게).
        if (savedInstanceState == null) { receiveFile(intent); receiveShare(intent, container) }
        val firstLaunch = savedInstanceState == null
        setContent {
            val settings by container.settings.settings.collectAsState()
            val dark = isDark(settings.darkMode)
            LaunchedEffect(dark) { barsFor(dark) }
            CivilightRoot(
                container = container,
                playIntro = firstLaunch,
                pendingOpen = pendingOpen,
                onOpenHandled = { pendingOpen = null },
                pendingNote = pendingNote,
                onNoteHandled = { pendingNote = null },
            )
        }
    }

    /** 시계와 배터리의 색은 기기가 아니라 앱의 밝기를 따른다(기기는 밝게, 앱은 어둡게 둔 때에도 보이도록). */
    private fun barsFor(dark: Boolean) = enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
        navigationBarStyle = SystemBarStyle.auto(Color.argb(0xe6, 0xff, 0xff, 0xff), Color.argb(0x80, 0x1b, 0x1b, 0x1b)) { dark },
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveFile(intent)
        receiveShare(intent, (application as CivilightApp).container)
    }

    /**
     * 다른 앱의 「공유하기」(글 · 링크 · 사진) → 조사 노트의 새 메모(시안 17). 받은 즉시 읽는다(사진 읽기 권한이 잠깐만 유효).
     * 한 번 받은 인텐트는 비워 둔다(다시 그려도 또 받지 않게).
     */
    private fun receiveShare(intent: Intent?, container: AppContainer) {
        val shared = ShareToNote.parse(intent) ?: return
        intent?.action = null
        val ctx = applicationContext
        container.scope.launch {
            val id = runCatching { ShareToNote.receive(ctx, container, shared) }.getOrNull()
            if (id != null) pendingNote = id
            else {
                val msg = "공유한 내용을 저장하지 못함"
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** 켜진 아이콘 별칭과 설정을 맞춘다. */
    private fun matchAppIcon(container: AppContainer) {
        val saved = container.settings.settings.value.appIcon
        val id = AppIconSwitch.match(this, saved)
        if (id != saved) container.settings.setAppIcon(id)
    }

    /** 다른 앱에서 연 `.cvlt`. 한 번 받은 인텐트는 비워 둔다. */
    private fun receiveFile(intent: Intent?) {
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        intent.action = null
        pendingOpen = DocRef(uri)
    }
}
