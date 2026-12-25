package app.civilight.pro.weblink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.civilight.pro.CivilightApp
import app.civilight.pro.core.data.WebEditor
import app.civilight.pro.core.link.FolderLinkFiles
import app.civilight.pro.core.link.LinkStatus
import app.civilight.pro.core.link.PhoneLink
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 앱에 하나인 웹 연결(QR 무선 연결).
 * - 데이터 채널이 열리면 이 기기를 읽기 전용으로 잠그고([app.civilight.pro.core.data.WebEditLock]), 끊기면 푼다.
 * - 웹이 고친 것을 저장하면 잠시(0.8초) 뒤 열린 화면이 다시 읽는다.
 * - 숨긴 프로젝트는 앱 설정의 `hiddenProjects`로 거른다(웹에 안 보냄 · 쓰기 거절). 기기 인증을 거쳐 「웹에서 열기」 하면
 *   그동안만 보내고 받는다. 화면이 꺼지면 다시 잠근다.
 * - 이어진 동안 포그라운드 서비스([WebLinkService])가 알림에 「연결 끊기」를 두고 프로세스를 살려 둔다.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class WebLink private constructor(app: CivilightApp) {
    private val container = app.container
    private val scope = MainScope()

    val link = PhoneLink(app, FolderLinkFiles(app.filesDir) { container.settings.settings.value.hiddenProjects.toSet() })

    /** 이 기기의 이름(웹에 보이는 것). */
    private val device: String = "${Build.MANUFACTURER} ${Build.MODEL}"

    private val real = object : LinkEngine {
        override val status = link.status
        override fun connect(code: String) = link.connect(code, device, confirm = true)
        override fun accept() = link.accept()
        override fun cancel() = link.cancel()
        override fun openVault() = link.openVault()
        override fun closeVault(why: String) = link.closeVault(why)
    }

    /** 디버그 빌드의 연결 시험이 가짜를 꽂는 자리. 정식 빌드에는 바꾸는 곳이 없다. */
    val engine = MutableStateFlow<LinkEngine>(real)
    private val play = PlayScanner(app)
    var scanner: LinkScanner = play

    val status: StateFlow<LinkStatus> = engine.flatMapLatest { it.status }.stateIn(scope, SharingStarted.Eagerly, LinkStatus())

    val flow = LinkFlow({ engine.value }, { scanner })

    init {
        scope.launch { status.collect(flow::see) }
        scope.launch {
            status.map { it.channelOpen to it.browser }.distinctUntilChanged().collect { (open, browser) ->
                if (open) {
                    container.webEdit.begin(WebEditor(browserName(browser)))
                    WebLinkService.start(app) // 앱을 닫아도 이어지게
                } else {
                    container.webEdit.end()
                }
            }
        }
        // 화면이 꺼지면(화면 잠금) 웹에 열어 둔 숨긴 프로젝트를 다시 잠근다.
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) engine.value.closeVault("화면 꺼짐")
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(screenOff, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") app.registerReceiver(screenOff, filter)
        scope.launch {
            status.map { it.saved }.distinctUntilChanged().drop(1).debounce(800).collect { container.webEdit.reread() }
        }
    }

    /** 연결 시험 화면(디버그 빌드): 확인 없이 바로 잇는다. */
    fun connectNow(code: String) = link.connect(code, device)

    /** 가짜를 빼고 진짜로 되돌린다(디버그 빌드의 연결 시험). */
    fun unplug() { scanner = play; engine.value = real }

    companion object {
        @Volatile private var instance: WebLink? = null

        fun of(context: Context): WebLink = instance ?: synchronized(this) {
            instance ?: WebLink(context.applicationContext as CivilightApp).also { instance = it }
        }
    }
}

@Composable
internal fun rememberLinkFlow(): LinkFlow = WebLink.of(LocalContext.current).flow
