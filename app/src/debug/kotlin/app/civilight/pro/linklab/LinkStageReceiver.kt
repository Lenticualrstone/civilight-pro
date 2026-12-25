package app.civilight.pro.linklab

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.civilight.pro.core.link.LinkFail
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import app.civilight.pro.core.link.LinkVia
import app.civilight.pro.weblink.LinkEngine
import app.civilight.pro.weblink.LinkScanner
import app.civilight.pro.weblink.NoScannerWhy
import app.civilight.pro.weblink.ScanResult
import app.civilight.pro.weblink.WebLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 디버그 빌드 전용 — 웹 연결의 모든 단계를 실제 화면 위에 가짜로 띄운다. 컴퓨터도 QR도 필요 없다.
 * 가짜를 꽂으면 앱을 다시 켤 때까지 「웹 연결」을 눌러도 진짜 스캐너 대신 `scan`으로 정한 답이 온다.
 *
 * adb shell am broadcast -n app.civilight.pro.debug/app.civilight.pro.linklab.LinkStageReceiver --es stage <단계>
 *  - `find` `ask` `join` `open` `mobile` `internet` `lost` `idle` : 그 단계로 바로
 *  - `fail` + `--es why NotFound`(LinkFail 이름)
 *  - `scan` + `--es to code|closed|fetching|noplay|notfetched|other` : 다음 스캔의 답(처음은 code → 찾는 중부터 저절로 이어짐)
 *  - `saved` : 웹이 글을 하나 저장함 / `real` : 진짜 연결로 되돌림
 */
class LinkStageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val web = WebLink.of(context)
        val stage = intent.getStringExtra("stage") ?: return
        web.scanner = LabScanner
        web.engine.value = LabEngine
        val s = LabEngine.status
        val browser = intent.getStringExtra("browser") ?: "Chrome · macOS"
        fun open(via: LinkVia?) { s.value = LinkStatus(LinkPhase.Open, channelOpen = true, filesMode = true, browser = browser, via = via) }
        LabEngine.browser = browser
        LabEngine.stop()
        when (stage) {
            "find" -> s.value = LinkStatus(LinkPhase.Knocking, relays = 2)
            "ask" -> s.value = LinkStatus(LinkPhase.Confirming, browser = browser)
            "join" -> s.value = LinkStatus(LinkPhase.Answering, browser = browser)
            "open" -> open(LinkVia.SameWifi)
            "mobile" -> open(LinkVia.MobileData)
            "internet" -> open(LinkVia.Internet)
            "saved" -> s.update { it.copy(saved = it.saved + 1) }
            "lost" -> s.value = LinkStatus(LinkPhase.Lost, fail = LinkFail.Lost)
            "fail" -> s.value = LinkStatus(LinkPhase.Failed, fail = LinkFail.valueOf(intent.getStringExtra("why") ?: "NotFound"))
            "scan" -> LabScanner.to = intent.getStringExtra("to") ?: "code"
            "real" -> { web.unplug(); return }
            else -> s.value = LinkStatus()
        }
        Log.i("LinkStage", "$stage → ${s.value.phase}")
    }
}

/** 진짜와 같은 차례로 단계를 넘기는 가짜 연결. */
private object LabEngine : LinkEngine {
    override val status = MutableStateFlow(LinkStatus())
    var browser = "Chrome · macOS"
    private val scope = MainScope()
    private var job: Job? = null
    fun stop() { job?.cancel() }
    private fun run(block: suspend () -> Unit) { stop(); job = scope.launch { block() } }

    override fun connect(code: String) = run {
        status.value = LinkStatus(LinkPhase.Relay)
        delay(600)
        status.value = LinkStatus(LinkPhase.Knocking, relays = 2)
        delay(1300)
        status.value = LinkStatus(LinkPhase.Confirming, browser = browser)
    }
    override fun accept() = run {
        status.value = LinkStatus(LinkPhase.Answering, browser = browser)
        delay(1500)
        status.value = LinkStatus(LinkPhase.Open, channelOpen = true, filesMode = true, browser = browser)
        delay(700)
        status.update { it.copy(via = LinkVia.SameWifi) }
    }
    override fun cancel() { stop(); status.value = LinkStatus() }
    override fun openVault() = run {
        status.update { it.copy(vaultSending = true) }
        delay(1200)
        status.update { it.copy(vaultSending = false, vaultOpen = true) }
    }
    override fun closeVault(why: String) { status.update { it.copy(vaultSending = false, vaultOpen = false) } }
}

private object LabScanner : LinkScanner {
    /** 다음 스캔의 답. */
    var to = "code"
    override fun scan(onResult: (ScanResult) -> Unit) = onResult(
        when (to) {
            "closed" -> ScanResult.Closed
            "fetching" -> ScanResult.Fetching
            "noplay" -> ScanResult.None(NoScannerWhy.NoPlay)
            "notfetched" -> ScanResult.None(NoScannerWhy.NotFetched)
            "other" -> ScanResult.None(NoScannerWhy.Other)
            else -> ScanResult.Code("CVL1.lab.lab")
        },
    )
    override fun stop() = Unit
}
