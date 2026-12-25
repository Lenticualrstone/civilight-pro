package app.civilight.pro.weblink

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.link.KeptBrowser
import app.civilight.pro.core.link.LinkFail
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import kotlinx.coroutines.flow.StateFlow

/** 연결 층에서 판이 쓰는 만큼. 앱에서는 `PhoneLink`, 디버그 빌드의 연결 시험에서는 가짜. */
internal interface LinkEngine {
    val status: StateFlow<LinkStatus>
    /** 기억한 컴퓨터(최근에 이은 것부터). */
    val kept: StateFlow<List<KeptBrowser>>
    fun connect(code: String)
    /** 기억한 컴퓨터([KeptBrowser.id])로 스캔 · 확인 없이. */
    fun connectKept(id: String)
    /** 「연결」. [keep] = 이 컴퓨터를 기억할지. */
    fun accept(keep: Boolean)
    /** 기억한 컴퓨터를 지운다. 이어져 있으면 연결은 그대로. */
    fun forget(id: String)
    /** 어느 단계에서든 멈춘다: 취소 · 닫기 · 연결 끊기. */
    fun cancel()
    fun openVault()
    fun closeVault(why: String)
}

/** 안드로이드의 QR 스캐너. 답은 늘 화면 스레드로 온다. */
internal interface LinkScanner {
    fun scan(onResult: (ScanResult) -> Unit)
    /** 받는 중이던 것을 기다리지 않는다. */
    fun stop()
}

internal sealed interface ScanResult {
    data class Code(val text: String) : ScanResult
    /** 스캔하지 않고 닫음. */
    data object Closed : ScanResult
    /** 스캐너를 처음 받는 중. 다 받으면 저절로 열리고 다시 답이 온다. */
    data object Fetching : ScanResult
    data class None(val why: NoScannerWhy) : ScanResult
}

/** QR이 바뀌는 때(5분)보다 조금 짧게. */
private const val CODE_LIVES = 4 * 60_000L

/**
 * 웹 연결의 흐름: 주소 안내 → 스캐너 → 찾는 중 → 확인 → 연결하는 중 → 편집 중.
 * 기억한 컴퓨터가 있으면 스캔과 확인 없이 찾는 중부터. 답이 없거나 다른 컴퓨터면 거기서 스캔으로 간다.
 * 앱에 하나라 화면을 옮기거나 접고 펴도, 앱을 잠깐 나갔다 와도 그 단계 그대로다. 화면 스레드에서만 부른다.
 */
@Stable
internal class LinkFlow(private val engine: () -> LinkEngine, private val scanner: () -> LinkScanner, private val now: () -> Long = System::currentTimeMillis) {
    var status by mutableStateOf(LinkStatus())
        private set
    var before by mutableStateOf<BeforeLink?>(null)
        private set
    private var more by mutableStateOf(false)
    private var asking by mutableStateOf(false)
    /** 이어져 있다가 끊겼는데 아직 알리지 않음. 앱이 뒤에 있었으면 돌아왔을 때 알린다. */
    var cut by mutableStateOf(false)
        private set
    /** 웹의 글을 마지막으로 받은 때. 아직이면 0. */
    var savedAt by mutableLongStateOf(0L)
        private set
    /** 기억한 컴퓨터(최근에 이은 것부터). */
    var kept by mutableStateOf<List<KeptBrowser>>(emptyList())
        private set
    /** 확인 판의 「이 컴퓨터 기억」. 판이 뜰 때마다 꺼진 채로 시작한다. */
    var keep by mutableStateOf(false)
        private set
    val stage by derivedStateOf { stageOf(status, before, more, asking) }

    private var code = ""
    private var codeAt = 0L
    /** 방금 스캔한 QR로 아직 방에 들어가지 못했다 — 웹은 이 QR을 그대로 띄우고 있다. */
    private var unused = false
    private var scanAt = 0L

    fun see(s: LinkStatus) {
        val was = status
        status = s
        if (was.channelOpen && !s.channelOpen) { cut = true; more = false }
        // 다시 잇기 시작했으면 앞의 끊김은 지난 말이다.
        if (s.phase != LinkPhase.Idle && s.phase != LinkPhase.Lost) cut = false
        // 연결이 움직이고 있으면 연결 앞의 판(주소 안내 …)은 물러난다.
        if (s.phase != was.phase && s.phase != LinkPhase.Idle && s.phase != LinkPhase.Lost && s.phase != LinkPhase.Failed) before = null
        if (!was.channelOpen && s.channelOpen) { more = false; savedAt = 0L }
        if (s.channelOpen && s.saved > was.saved) savedAt = now()
        if (s.phase != LinkPhase.Confirming) asking = false else if (was.phase != LinkPhase.Confirming) keep = false
        if (s.phase != LinkPhase.Idle && s.phase != LinkPhase.Relay && s.phase != LinkPhase.Failed) unused = false
    }

    fun know(list: List<KeptBrowser>) { kept = list }

    /** 「웹 연결」을 누름. [seen] = 웹 주소를 본 적이 있는지. 주소 안내를 띄웠으면 true. */
    fun start(seen: Boolean): Boolean {
        when (stage) {
            LinkStage.Live -> more = true
            LinkStage.Off -> {
                val known = kept.firstOrNull()
                if (known != null) engine().connectKept(known.id) else if (seen) scan() else { before = BeforeLink.Address; return true }
            }
            else -> Unit // 이미 판이 떠 있다
        }
        return false
    }

    fun scan() {
        // 스캐너가 뜨기까지의 틈에 두 번 누름
        if (now() - scanAt < 700) return
        scanAt = now()
        // 기억한 컴퓨터를 찾던 중이면 그만둔다. 스캐너가 앞에 있는 동안 뒤에서 이어지지 않게.
        if (stage == LinkStage.Find) engine().cancel()
        scanner().scan { r ->
            when (r) {
                is ScanResult.Code -> { before = null; code = r.text; codeAt = now(); unused = true; engine().connect(r.text) }
                ScanResult.Closed -> if (!status.channelOpen) { before = BeforeLink.Address; if (status.phase == LinkPhase.Failed) engine().cancel() }
                ScanResult.Fetching -> before = BeforeLink.Fetching
                is ScanResult.None -> before = BeforeLink.NoScanner(r.why)
            }
        }
    }

    /** 실패한 판의 오른쪽 버튼. 인터넷이 없던 것이면 하던 그대로 다시(기억한 컴퓨터, 또는 웹이 아직 띄우고 있는 같은 QR), 아니면 스캔부터. */
    fun retry() {
        val again = stage == LinkStage.Failed && status.fail == LinkFail.NoInternet
        val known = status.kept
        when {
            again && known != null -> engine().connectKept(known)
            again && unused && code.isNotEmpty() && now() - codeAt < CODE_LIVES -> engine().connect(code)
            else -> scan()
        }
    }

    /** 「연결」을 누름. 권한 창에 답한 뒤 [accept]. */
    fun ask(): Boolean {
        if (stage != LinkStage.Ask) return false
        asking = true
        return true
    }
    fun accept() { if (asking) engine().accept(keep) }
    /** 「이 컴퓨터 기억」 스위치. */
    fun turnKeep(on: Boolean) { if (stage == LinkStage.Ask) keep = on }
    fun forget(id: String) = engine().forget(id)

    /** 취소 · 닫기 · 바깥 누름 · 뒤로. 자세히에서는 막대로, 편집 중에는 아무것도 하지 않는다. */
    fun dismiss() {
        when (stage) {
            LinkStage.Off, LinkStage.Live -> return
            LinkStage.More -> more = false
            LinkStage.Fetching -> { scanner().stop(); before = null }
            LinkStage.Address, LinkStage.NoScanner -> before = null
            else -> Unit
        }
        if (!status.channelOpen && status.phase != LinkPhase.Idle) engine().cancel()
    }

    fun disconnect() { if (status.channelOpen) engine().cancel() }
    fun openVault() = engine().openVault()
    fun closeVault() = engine().closeVault("사용자가 잠금")

    /** 끊김을 알렸다. */
    fun told() {
        cut = false
        if (status.phase == LinkPhase.Lost) engine().cancel()
    }
}
