package app.civilight.pro

import app.civilight.pro.core.data.importCvlt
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
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.ShareToNote
import app.civilight.pro.core.ui.ro
import android.widget.Toast
import kotlinx.coroutines.launch
import app.civilight.pro.core.effects.beginEffectsWarmup
import app.civilight.pro.core.effects.startupMark

class CivilightApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // 첫 화면 셰이더 컴파일 · 은 스플래시 아틀라스를 백그라운드에서 먼저 시작(아래 설정 읽기와 겹치게). 시작 장면이 그 끝을 기다린다.
        beginEffectsWarmup()
        // 설정 · 테마는 첫 화면이 깜빡이지 않게 여기서 바로 읽는다(메인 스레드). 얼마나 걸리는지 표시해 둔다 — 서재 목록은 IO에서.
        val t0 = android.os.SystemClock.uptimeMillis()
        android.os.Trace.beginSection("CivStartup:AppContainer")
        try { container = AppContainer(this) } finally { android.os.Trace.endSection() }
        startupMark("AppContainer(설정 · 테마 읽기) ${android.os.SystemClock.uptimeMillis() - t0}ms")
    }
}

class MainActivity : ComponentActivity() {
    /** 밖에서 연 `.cvlt` 파일(ACTION_VIEW). 앱이 가져온 뒤 null로. */
    private var pendingOpen by mutableStateOf<Uri?>(null)
    /** 공유하기로 받아 만든 조사 노트 메모 id. 앱이 그 메모를 연 뒤 null로. */
    private var pendingNote by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        startupMark("MainActivity.onCreate")
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingOpen = intent.viewUri()
        debugEffectsKnobs(intent)
        val container = (application as CivilightApp).container
        reconcileAppIcon(container)
        // 처음 만들 때만(회전 등으로 다시 만들 때 같은 공유를 두 번 받지 않게).
        if (savedInstanceState == null) receiveShare(intent, container)
        val firstLaunch = savedInstanceState == null
        setContent {
            // 같은 주소면 같은 개체(다시 그려도 가져오기를 다시 시작하지 않게).
            val uri = pendingOpen
            val open = androidx.compose.runtime.remember(uri) { uri?.let { u -> ProjectImport { it.importCvlt(this, u) } } }
            CivilightRoot(
                container = container,
                playIntro = firstLaunch,
                pendingOpen = open,
                onOpenHandled = { pendingOpen = null },
                pendingNote = pendingNote,
                onNoteHandled = { pendingNote = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        debugEffectsKnobs(intent)
        intent.viewUri()?.let { pendingOpen = it }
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
                // Composition 밖이라 지금 설정 값으로 문구를 만든다.
                val s = container.settings.settings.value
                val copy = AppCopy(s.terminology, s.voiceTone)
                val msg = copy.say("공유받은 내용을 ${copy.memo.ro()} 담지 못했어요", "넘겨받은 내용을 ${copy.memo.ro()} 담지 못했군.")
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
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

    /** 디버그 빌드만: `am start --ef civScale 1.0 --es civQ4 "56,-1,-1,-1"`로 연출 비용을 실기기에서 바꿔 잰다. */
    private fun debugEffectsKnobs(intent: Intent) {
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        if (intent.hasExtra("civScale")) app.civilight.pro.core.effects.EffectsDebug.scaleOverride.value = intent.getFloatExtra("civScale", 0f).takeIf { it > 0f }
        if (intent.hasExtra("civAuto")) app.civilight.pro.core.effects.EffectsDebug.autoDowngrade.value = intent.getBooleanExtra("civAuto", true)
        intent.getStringExtra("civQ4")?.let { v ->
            app.civilight.pro.core.effects.EffectsDebug.q4Override.value = if (v == "off") null else v.split(',').map { it.trim().toFloat() }.toFloatArray()
        }
    }
}
