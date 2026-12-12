package app.civilight.pro.weblink

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import app.civilight.pro.CivilightApp
import app.civilight.pro.core.data.WebEditor
import app.civilight.pro.core.link.FolderLinkFiles
import app.civilight.pro.core.link.PhoneLink
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 앱에 하나인 웹 연결(QR 무선 연결). 앱 화면과 연결 시험 화면(디버그 빌드)이 같은 연결을 쓴다.
 * - 데이터 채널이 열리면 휴대폰을 읽기만으로 잠그고([app.civilight.pro.core.data.WebEditLock]), 끊기면 푼다(7절 4번).
 * - 웹이 고친 것을 저장하면 잠시(0.8초) 뒤 열린 화면이 다시 읽는다.
 * - 가린 프로젝트는 앱 설정의 `hiddenProjects`로 거른다(웹에 안 보냄 · 쓰기 거절). 휴대폰에서 인증해 「웹에서도 열기」 하면
 *   그동안만 보내고 받는다(7절 5번). 휴대폰 화면이 꺼지면 다시 잠근다.
 * - 이어진 동안 포그라운드 서비스([WebLinkService])가 알림 막대에 「웹과 연결됨 · 끊기」를 두고 프로세스를 살려 둔다(7절 7번).
 */
class WebLink private constructor(app: CivilightApp) {
    private val container = app.container
    private val scope = MainScope()

    val link = PhoneLink(app, FolderLinkFiles(app.filesDir) { container.settings.settings.value.hiddenProjects.toSet() })

    /** 이 휴대폰 이름(웹에 보이는 것). */
    val device: String = "${Build.MANUFACTURER} ${Build.MODEL}"

    private val _browsing = MutableStateFlow(false)

    /** 「읽기 전용으로 둘러보기」를 눌러 안내를 닫았는지. 새로 이어질 때마다 false. */
    val browsing: StateFlow<Boolean> = _browsing.asStateFlow()

    init {
        scope.launch {
            link.status.map { it.channelOpen to it.browser }.distinctUntilChanged().collect { (open, browser) ->
                if (open) {
                    _browsing.value = false
                    container.webEdit.begin(WebEditor(browser ?: DEFAULT_BROWSER))
                    WebLinkService.start(app) // 알림 막대 「웹과 연결됨 · 끊기」, 앱을 닫아도 이어지게(7절 7번)
                } else {
                    container.webEdit.end()
                }
            }
        }
        // 휴대폰 화면이 꺼지면(화면 잠금) 웹에 열어 둔 기밀 서고를 다시 잠근다.
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) link.closeVault("휴대폰 화면 꺼짐")
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(screenOff, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") app.registerReceiver(screenOff, filter)
        scope.launch {
            @OptIn(FlowPreview::class)
            link.status.map { it.saved }.distinctUntilChanged().drop(1).debounce(800).collect { container.webEdit.reread() }
        }
    }

    /** 설정 › 웹에 연결: 웹 이름을 받은 뒤 확인([accept] · [decline])을 기다린다. */
    fun connect(code: String) = link.connect(code, device, confirm = true)

    /** 연결 시험 화면(디버그 빌드): 확인 없이 바로 잇는다. */
    fun connectNow(code: String) = link.connect(code, device)

    fun accept() = link.accept()

    fun decline() = link.decline()

    fun disconnect() = link.disconnect()

    fun browse() { _browsing.value = true }

    /** 기밀 서고를 웹에도 연다(인증한 뒤). */
    fun openVault() = link.openVault()

    /** 기밀 서고를 다시 잠근다(`vaultClose`). */
    fun closeVault(why: String) = link.closeVault(why)

    companion object {
        /** 웹이 이름을 보내지 않을 때 쓰는 말. */
        const val DEFAULT_BROWSER = "웹 브라우저"

        @Volatile private var instance: WebLink? = null

        fun of(context: Context): WebLink = instance ?: synchronized(this) {
            instance ?: WebLink(context.applicationContext as CivilightApp).also { instance = it }
        }
    }
}
