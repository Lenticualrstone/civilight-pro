package app.civilight.pro.core.link

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.webrtc.PeerConnection
import java.util.Base64
import java.util.concurrent.Executors

/**
 * 휴대폰 쪽 연결(QR을 찍는 쪽). 웹 link.js의 `join` + `wrapChannel`을 Kotlin으로 옮긴 것.
 *
 * 순서: 중계 둘에 붙음 → `{t:"join", peer, device}`를 2초마다(최대 30초) → 웹 `{t:"offer", to, sdp}` →
 * `{t:"answer", peer, sdp}` → 웹이 만든 데이터 채널 `civ`가 열리면 중계를 끊고 `{t:"hello", device}`.
 * 열린 뒤에는 4초마다 `{t:"ping"}`, 15초 동안 아무것도 안 오면 끊김.
 *
 * 파일([files], 앱이 채움)이 있으면(7절 3번 「파일 연결」):
 * - 웹 `ready` → 서재 `{t:"file", p, b}` 여러 개 → `{t:"snapEnd"}`. 설정 파일 · 가린 프로젝트는 뺀다([LinkPaths.sendable]).
 * - 웹 `{t:"put"|"del", s, p, b?}` → 규칙 검사([LinkPaths.refuse]) → 저장한 **뒤에** `{t:"ack", s}`, 아니면 `{t:"nak", s, why}`.
 * - `ready`보다 먼저 온 put · del은 앞 연결에서 답을 받지 못한 것이다. 모아 두었다가 `ready`에 한꺼번에 견주어 받는다([LinkFiles.resent]).
 * - 쓰기와 서재 보내기는 온 순서대로 하나씩(같은 파일 put → del이 뒤바뀌지 않게).
 * - 큰 내용은 48,000자씩 나눠 보내고, 나눠 온 것은 이어 붙인다(웹 link.js와 같게). 보낼 칸이 1MB 넘게 밀리면 쉰다.
 * 파일이 없으면 「연결만 해 보기」: `ready`에는 빈 서재로 답하고, `put` · `del`은 저장하지 않고 `nak`(`why: "test"`).
 *
 * 「이 컴퓨터 기억」([kept] · [connectKept]): 사용자가 켰거나 기억한 컴퓨터로 이은 때만, `hello` 뒤에
 * `{t:"keep", me, r, k}`(이 휴대폰의 이름 · 새 방 · 새 비밀) → 웹이 저장한 뒤 `{t:"kept", me, r}`(그 브라우저의 이름) → 그제야 [KeptBook]에 적는다.
 * 이을 때마다 새 열쇠로 바뀐다. 어느 쪽에서든 지우면 `{t:"forget"}`. 이 쪽지들을 모르는 옛 웹은 답하지 않으므로 기억되지 않는다.
 *
 * 단계가 바뀌는 규칙은 순수한 상태 기계([reduce])에 있고, 여기서는 나온 할 일([LinkEffect])만 한다.
 * 모든 상태는 전용 스레드 하나(`civ-link`)에서만 바꾸므로 공개 함수는 어디서 불러도 기다리지 않는다. 다 쓰면 [release].
 */
class PhoneLink internal constructor(private val ports: LinkPorts, private val files: LinkFiles?) {
    constructor(context: Context, files: LinkFiles? = null) : this(AndroidLinkPorts(context.applicationContext), files)

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "civ-link").apply { isDaemon = true } }
    private val dispatcher = executor.asCoroutineDispatcher()
    /** 시도에 딸리지 않은 일(사용자 누름 · 닫기 마무리). 여기서 난 오류는 기록만 하고 상태를 바꾸지 않는다. */
    private val scope: CoroutineScope = CoroutineScope(
        SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, e -> ports.log("연결 층 오류", e) },
    )
    /** 접은 시도가 웹에 마지막 인사를 보낼 틈([afterwards]). [release]는 이것이 끝난 뒤에 스레드를 놓는다. */
    private val farewells = SupervisorJob(scope.coroutineContext[Job])

    private val _status = MutableStateFlow(LinkStatus())
    val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** 개발 화면용 기록(새 줄이 앞). 비밀 · SDP 원문은 남기지 않는다. */
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _kept = MutableStateFlow<List<KeptBrowser>>(emptyList())
    /** 기억한 컴퓨터(최근에 이은 것부터). 30일 안 쓴 것은 빠진다. 만든 직후에는 비어 있다가 읽는 대로 찬다. */
    val kept: StateFlow<List<KeptBrowser>> = _kept.asStateFlow()

    // ── 아래는 모두 civ-link 스레드에서만 만진다 ──
    private var state = LinkState()
    private var attempt: Attempt? = null
    private var logFrom = System.currentTimeMillis()
    /** 쓰기 · 서재 보내기를 온 순서대로 하나씩(Mutex는 먼저 온 차례대로 넘겨준다). */
    private val fileLock = Mutex()
    /** 파일 하나를 쓰는 동안. 그사이 끊으면 다 쓴 뒤에 끊는다 — 휴대폰의 잠금이 풀린 뒤에 파일이 바뀌지 않게. */
    private val writing = Mutex()
    /** [release]한 뒤. 늦게 온 누름이 새 시도를 만들지 않게. */
    private var released = false
    private var book = KeptBook()

    init {
        // 맨 먼저 한다: 뒤이어 온 누름은 다 읽은 뒤에 차례가 온다.
        scope.launch {
            val text = runCatching { ports.readKept() }.getOrNull() ?: return@launch
            val read = KeptBook.read(text)
            if (read == null) { log("기억한 컴퓨터를 읽지 못함 — 비움"); return@launch }
            book = read
            _kept.value = book.browsers
            expire()
        }
    }

    /** 한 번의 시도에 딸린 것 모두. [end]에서 한꺼번에 닫는다. */
    private inner class Attempt(val gen: Int, val code: LinkCode, val device: String) {
        val peerId = randomBytes(8).toHex()
        val scope = CoroutineScope(
            this@PhoneLink.scope.coroutineContext + SupervisorJob(this@PhoneLink.scope.coroutineContext[Job]) +
                CoroutineExceptionHandler { _, e -> drop(this, "오류 ${e::class.simpleName}: ${e.message}") },
        )
        var relay: LinkRoom? = null
        var peer: LinkPeer? = null
        var warm: AutoCloseable? = null
        /** 확인을 기다리는 동안 미리 만들어 둔 answer(못 만들면 null). */
        var answer: Deferred<String?>? = null
        var lastRx = 0L
        var pingSentAt = 0L
        val reassembler = Reassembler()
        /** 웹에 열어 둔 기밀 서고(가린 프로젝트 id). null = 잠김. */
        var vaultIds: Set<String>? = null
        /** 기밀 서고를 보내는 사이에 잠그라는 말이 왔다(화면 꺼짐 등) — 다 보낸 뒤 바로 닫는다. */
        var vaultAbort = false
        /** 채널이 열리면 이 컴퓨터를 기억할지. 기억한 컴퓨터로 이은 때는 늘 true(새 열쇠로 바꾼다). */
        var keep = false
        /** 웹에 건넨 새 열쇠. 웹이 적었다고 하기 전에는 장부에 넣지 않는다. */
        var offered: LinkCode? = null
        /** `ready`를 받았다. 그 앞에 온 것([resent])은 앞 연결의 것. */
        var ready = false
        val resent = ArrayList<Again>()

        fun send(o: JsonObject) { peer?.send(o.toString()) }
    }

    /** `ready` 앞에 온 put · del 하나. [why]가 있으면 거절할 것. */
    private class Again(val s: JsonPrimitive, val t: String, val item: Resent, val why: String?)

    // ── 공개 함수 ──

    /**
     * 연결 코드(QR 글)로 연결한다. 이미 다른 QR로 잇는 중이면 접고 새로, 같은 QR이면 그대로 둔다(두 번 누름).
     * [confirm]이면 웹 offer가 온 뒤 [LinkPhase.Confirming]에서 멈추고 [accept] · [cancel]을 기다린다.
     * 연결 QR이 아니면 [LinkFail.OtherQr](편집 중이면 무시).
     * [keep]이면 이어진 뒤 이 컴퓨터를 기억한다. 확인에서 스위치로 정하는 화면은 [accept]에 준다.
     */
    fun connect(codeText: String, device: String, confirm: Boolean = false, keep: Boolean = false) {
        scope.launch { begin(LinkEvent.Connect(LinkCode.parse(codeText), device, confirm, files != null), keep) }
    }

    /**
     * 「연결」: 미리 만들어 둔 answer를 웹에 보낸다. 확인을 기다리는 중이 아니면 아무것도 하지 않는다.
     * [keep]: 확인에 있는 「이 컴퓨터 기억」의 값. null이면 [connect]에서 준 그대로.
     */
    fun accept(keep: Boolean? = null) = user {
        if (keep != null && state.status.phase == LinkPhase.Confirming) attempt?.keep = keep
        LinkEvent.Accept
    }

    /**
     * 기억한 컴퓨터([KeptBrowser.id])로 스캔 · 확인 없이 잇는다. 그 컴퓨터에 웹이 열려 있어야 한다.
     * 답이 없거나 그사이 지워졌으면 [LinkFail.NotFound]([LinkStatus.kept]에 id가 남는다) → 스캔으로 잇는다.
     */
    fun connectKept(id: String, device: String) {
        scope.launch {
            val known = book.browsers.firstOrNull { it.id == id } ?: KeptBrowser(id, "", 0L)
            expire()
            begin(LinkEvent.Connect(book.code(id), device, confirmFirst = false, files = files != null, kept = known), keep = true)
        }
    }

    /** 기억한 컴퓨터를 지운다. 지금 그 컴퓨터와 이어져 있으면 웹에도 지우라고 한다(연결은 그대로). */
    fun forget(id: String) {
        scope.launch {
            val a = attempt
            if (a != null && state.status.kept == id) {
                a.keep = false
                a.offered = null
                if (state.status.channelOpen) a.send(obj("t" to "forget"))
                patch(a) { copy(kept = null) }
            }
            erase(id, "휴대폰에서 지움")
        }
    }

    /**
     * 「취소」 · 「닫기」: 어느 단계에서든 [LinkPhase.Idle]로. 바로 다시 [connect]할 수 있다.
     * 웹의 offer를 받기 전이면 중계만 끊고, 받은 뒤면 `decline`을 보낸다(웹은 새 QR을 띄운다). 그사이 이미 열렸으면 `bye`를 보내고 끊는다.
     */
    fun cancel() = user { LinkEvent.Stop }

    /** [cancel]과 같다. */
    fun decline() = cancel()

    /** 사용자가 끊기. 열려 있으면 웹에 `bye`를 보낸다. [cancel]과 같다. */
    fun disconnect() = cancel()

    /**
     * 기밀 서고를 웹에도 연다(휴대폰에서 인증한 뒤 부른다). `{t:"vaultOpen", ids}` → 가린 프로젝트 파일 `{t:"file", p, b, v:1}` …
     * → `{t:"vaultEnd"}`. 그 뒤로 가린 프로젝트의 put · del을 받는다. 채널이 없거나 파일 연결이 아니면 아무것도 하지 않는다.
     */
    fun openVault() {
        scope.launch {
            val f = files ?: return@launch
            val a = attempt ?: return@launch
            if (!state.status.channelOpen || a.vaultIds != null || state.status.vaultSending) return@launch
            a.vaultAbort = false
            patch(a) { copy(vaultSending = true) }
            a.scope.launch { sendVault(a, f) }
        }
    }

    /**
     * 기밀 서고를 다시 잠근다: `{t:"vaultClose"}`를 보내고 가린 프로젝트 쓰기를 거절한다. 열려 있지 않으면 아무것도 하지 않는다.
     * [why]는 기록용(「휴대폰 화면 잠금」 · 「웹에서 잠금」 등).
     */
    fun closeVault(why: String) {
        scope.launch { attempt?.let { lockVault(it, why) } }
    }

    /** 다 썼을 때. [cancel]처럼 접고, 웹에 보낸 `bye` · `decline`이 나갈 틈(최대 0.3초)을 준 뒤 스레드를 놓는다. 이 뒤로는 쓰지 않는다. */
    fun release() {
        scope.launch {
            writing.withLock {
                released = true
                dispatch(LinkEvent.Stop)
            }
            farewells.children.toList().joinAll()
        }.invokeOnCompletion {
            scope.cancel()
            executor.shutdown()
            ports.release()
        }
    }

    // ── 상태 기계 ↔ 할 일 ──

    /** 새 시도를 만들고 [keep]을 달아 둔다. 두 번 누른 것이면(새 시도가 없으면) 앞의 것을 바꾸지 않는다. */
    private suspend fun begin(e: LinkEvent.Connect, keep: Boolean) = writing.withLock {
        if (!released) {
            dispatch(e)
            attempt?.takeIf { it.code === e.code }?.keep = keep
        }
    }

    private fun user(event: () -> LinkEvent) {
        scope.launch { writing.withLock { if (!released) dispatch(event()) } }
    }

    /** 채널 · 피어 · 웹이 끊었거나 오류. 이미 접은 시도의 것이면 상태 기계가 버린다. */
    private fun drop(a: Attempt, why: String) {
        scope.launch { writing.withLock { dispatch(LinkEvent.Dropped(a.gen), why) } }
    }

    private fun dispatch(e: LinkEvent, why: String? = null) {
        val prev = state
        val (next, effects) = reduce(prev, e, System.currentTimeMillis())
        if (next === prev) {
            if (e is LinkEvent.Connect) log("이미 이어져 있거나 잇는 중 — 새로 찍은 QR 무시")
            return
        }
        state = next
        _status.value = next.status // 화면이 먼저 바뀌고, 닫는 일은 그 뒤에
        effects.forEach(::perform)
        val now = next.status
        when {
            now.fail != null -> log("${now.phase} · ${now.fail}" + (why?.let { ": $it" } ?: ""))
            now.phase == LinkPhase.Idle -> log("휴대폰에서 그만둠(${prev.status.phase})")
        }
    }

    private fun perform(effect: LinkEffect) {
        val a = if (effect is LinkEffect.Begin) Attempt(effect.gen, effect.code, effect.device).also { attempt = it } else attempt ?: return
        when (effect) {
            is LinkEffect.Begin -> a.scope.launch { find(a) }
            is LinkEffect.End -> end(a, effect.farewell)
            LinkEffect.Knock -> a.scope.launch { knock(a) }
            is LinkEffect.Prepare -> prepare(a, effect.sdp)
            LinkEffect.SendAnswer -> a.scope.launch {
                val answer = a.answer?.await() ?: return@launch
                a.relay?.send(obj("t" to "answer", "peer" to a.peerId, "sdp" to answer))
                log("answer 보냄 · 내 후보: " + candidateSummary(answer))
            }
            LinkEffect.GoLive -> goLive(a)
            is LinkEffect.Wait -> a.scope.launch {
                delay(effect.ms)
                dispatch(LinkEvent.TimeUp(a.gen, effect.phase, ports.online()), "${effect.ms / 1000}초 지남")
            }
        }
    }

    /**
     * 지금 시도를 모두 닫는다. 웹에 할 인사가 있으면 떼어 낸 채로 보낼 틈만 두고 닫으므로, 그사이 새로 이어도 서로 건드리지 않는다.
     * 코루틴을 먼저 멈추므로 닫은 피어를 다시 부르는 일은 없다.
     */
    private fun end(a: Attempt, farewell: Farewell) {
        attempt = null
        a.scope.cancel()
        val relay = a.relay
        val peer = a.peer
        a.relay = null
        a.peer = null
        when (farewell) {
            Farewell.None -> { relay?.close(); peer?.close() }
            Farewell.Decline -> {
                relay?.send(obj("t" to "decline", "peer" to a.peerId))
                afterwards(300) { relay?.close() }
                peer?.close()
            }
            Farewell.Bye -> {
                relay?.close()
                peer?.send(obj("t" to "bye").toString())
                afterwards(100) { peer?.close() }
            }
        }
        a.warm?.close()
        a.warm = null
    }

    /** [ms] 뒤에 [block]. 그 전에 [release]되어도 시간을 다 채운다. */
    private fun afterwards(ms: Long, block: () -> Unit) {
        scope.launch(farewells, start = CoroutineStart.UNDISPATCHED) {
            try { delay(ms) } finally { block() }
        }
    }

    // ── 찾는 중 · 확인 · 연결하는 중 ──

    private suspend fun find(a: Attempt) {
        logFrom = System.currentTimeMillis()
        _log.value = emptyList()
        log("방 ${a.code.roomHint}… 공개 중계에 붙는 중")
        // 중계에 붙는 동안 WebRTC 망 목록을 미리 받아 둔다(폴드8 후보 0개 대응, WebRtcPeer.awaitCandidates 참고).
        a.scope.launch {
            loadEngine()
            if (a.peer == null) a.warm = ports.warmUp { line -> a.scope.launch { log(line) } }
        }
        val room = ports.room(a.code, a.scope, onDiag = { line -> a.scope.launch { log(line) } }) { m -> onNote(a, m) }
        a.relay = room
        val ok = room.open()
        if (ok.isEmpty()) {
            dispatch(LinkEvent.RelaysDown(a.gen, ports.online()), "중계 서버에 닿지 않음")
            return
        }
        log("중계 ${ok.size}/${RelayRoom.RELAYS.size} 붙음: " + ok.joinToString { it.substringAfter("//").substringBefore(':') })
        dispatch(LinkEvent.RelaysUp(a.gen, ok.size))
    }

    /** 네이티브 WebRTC를 처음 올리는 일은 오래 걸려 다른 스레드에서 한다 — 그사이 누른 「취소」가 기다리지 않게. */
    private suspend fun loadEngine() {
        withContext(Dispatchers.IO) { ports.loadEngine() }
    }

    /** 구독이 늦게 붙어도 닿도록 2초마다 두드린다. 그만두는 때(30초)는 상태 기계가 정한다. */
    private suspend fun knock(a: Attempt) {
        val join = obj("t" to "join", "peer" to a.peerId, "device" to a.device)
        log("join 보냄 — 웹의 offer 기다리는 중")
        while (state.status.phase == LinkPhase.Knocking) {
            a.relay?.send(join)
            delay(2_000)
        }
    }

    private fun onNote(a: Attempt, m: JsonObject) {
        if (m.str("t") != "offer" || m.str("to") != a.peerId) return
        val sdp = m.str("sdp") ?: return
        dispatch(LinkEvent.Offer(a.gen, sdp, m.str("device")?.trim()?.take(40)?.takeIf { it.isNotEmpty() }))
    }

    private fun prepare(a: Attempt, sdp: String) {
        log("offer 받음 · 웹: ${state.status.browser ?: "이름 없음"} · 웹 후보: " + candidateSummary(sdp))
        a.scope.launch { withContext(Dispatchers.IO) { ports.networks() }.forEach(::log) }
        a.answer = a.scope.async {
            try {
                loadEngine()
                val p = ports.peer(PeerEvents(a))
                a.peer = p
                p.answer(sdp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                drop(a, e.message ?: "answer 만들기 실패")
                null
            }
        }
    }

    /** WebRTC 신호 스레드 → civ-link 스레드. 접은 시도의 소식은 코루틴이 이미 멈춰 버려진다. */
    private inner class PeerEvents(private val a: Attempt) : WebRtcPeer.Events {
        private fun post(block: () -> Unit) {
            a.scope.launch { block() }
        }

        override fun onChannel(open: Boolean) = post { if (open) dispatch(LinkEvent.ChannelOpen(a.gen)) else drop(a, "데이터 채널 닫힘") }
        override fun onMessage(text: String) = post { received(a, text) }
        override fun onDiag(line: String) = post { log(line) }
        override fun onRoute(local: String, remote: String, adapter: String) = post {
            patch(a) { copy(route = "$local ↔ $remote", via = linkVia(local, adapter)) }
            log("경로: 내 쪽 $local(${adapter.lowercase()}) ↔ 웹 쪽 $remote")
        }
        override fun onConnection(state: PeerConnection.PeerConnectionState) = post {
            log("WebRTC 연결 상태: ${state.name.lowercase()}")
            if (state == PeerConnection.PeerConnectionState.FAILED || state == PeerConnection.PeerConnectionState.CLOSED)
                drop(a, "WebRTC ${state.name.lowercase()}")
        }
    }

    // ── 편집 중 ──

    private fun goLive(a: Attempt) {
        a.relay?.close() // 채널이 열리면 중계는 끊는다(규약)
        a.relay = null
        a.warm?.close()
        a.warm = null
        log("데이터 채널 열림(${"%.1f".format((state.status.openAfterMs ?: 0) / 1000.0)}초) · 중계 끊음")
        a.lastRx = System.currentTimeMillis()
        a.send(obj("t" to "hello", "device" to a.device))
        state.status.kept?.let { id -> store(book.used(id, System.currentTimeMillis())) }
        if (a.keep) offerKeep(a)
        a.scope.launch {
            while (true) {
                delay(HEARTBEAT_MS)
                if (System.currentTimeMillis() - a.lastRx > LOST_MS) {
                    drop(a, "15초 동안 웹에서 아무것도 오지 않음")
                    break
                }
                a.pingSentAt = System.currentTimeMillis()
                a.send(obj("t" to "ping"))
            }
        }
    }

    private fun received(a: Attempt, text: String) {
        a.lastRx = System.currentTimeMillis()
        val raw = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val m = a.reassembler.accept(raw) ?: return // 나눠 오는 중
        when (val t = m.str("t")) {
            "ping" -> a.send(obj("t" to "pong"))
            "pong" -> if (a.pingSentAt > 0) {
                val rtt = a.lastRx - a.pingSentAt
                a.pingSentAt = 0
                patch(a) {
                    copy(lastRttMs = rtt, minRttMs = minOf(minRttMs ?: rtt, rtt), maxRttMs = maxOf(maxRttMs ?: rtt, rtt), pongs = pongs + 1)
                }
            }
            "ready" -> {
                val f = files
                if (f != null) {
                    val late = if (a.ready) emptyList() else a.resent.toList()
                    a.ready = true
                    a.resent.clear()
                    a.scope.launch {
                        if (late.isNotEmpty()) takeResent(a, f, late)
                        sendLibrary(a, f)
                    }
                }
                else {
                    // 연결 시험: 서재는 비워서 보낸다(웹이 「불러오는 중」에 머물지 않게).
                    a.send(obj("t" to "snapEnd"))
                    log("웹 ready → 빈 서재로 답함(연결 시험)")
                }
            }
            "put", "del" -> {
                val s = m["s"] as? JsonPrimitive ?: return
                val f = files
                if (f != null && !a.ready) a.resent += again(t, s, m)
                else if (f != null) a.scope.launch { write(a, f, t, s, m) }
                else {
                    // 연결 시험: 저장하지 않고 거절.
                    a.send(JsonObject(mapOf("t" to JsonPrimitive("nak"), "s" to s, "why" to JsonPrimitive("test"))))
                    log("$t ${m.str("p") ?: ""} → 거절(연결 시험)")
                }
            }
            "vaultLock" -> lockVault(a, "웹에서 잠금")
            "kept" -> keptBy(a, m)
            "forget" -> state.status.kept?.let { id ->
                a.keep = false
                a.offered = null
                patch(a) { copy(kept = null) }
                erase(id, "웹에서 지움")
            }
            "bye" -> drop(a, "웹에서 끊음")
            else -> log("받음: $t")
        }
    }

    // ── 이 컴퓨터 기억 ──

    /** 새 방 · 새 비밀을 건넨다. 이 휴대폰의 이름은 먼저 적어 둔다 — 답을 못 받고 끊겨도 다음에 같은 이름으로 말하게. */
    private fun offerKeep(a: Attempt) {
        if (!store(book.named())) return
        val code = LinkCode.fresh()
        a.offered = code
        a.send(obj("t" to "keep", "me" to book.me!!, "r" to code.roomText, "k" to code.secretText))
        log("이 컴퓨터 기억: 새 열쇠를 건넴")
    }

    /** 웹이 새 열쇠를 적었다. 이제 이쪽도 바꾼다. 여기서 못 적으면 앞의 열쇠가 남고, 웹은 그것도 아직 받아 준다. */
    private fun keptBy(a: Attempt, m: JsonObject) {
        val code = a.offered ?: return
        val id = m.str("me")
        if (m.str("r") != code.roomText || !KeptBook.isId(id)) return
        a.offered = null
        val before = state.status.kept
        val name = state.status.browser ?: "웹 브라우저"
        val next = (if (before != null && before != id) book.forget(before) else book).keep(id!!, name, code, System.currentTimeMillis())
        if (!store(next)) return
        patch(a) { copy(kept = id) }
        log("이 컴퓨터 기억: 적음($name)")
    }

    private fun erase(id: String, why: String) {
        if (book.code(id) == null) return
        // 줄여 적지도 못하면 파일을 통째로 지운다. 지웠다고 해 놓고 다시 켰을 때 살아나는 것보다 낫다.
        val next = book.forget(id)
        if (!store(next)) {
            runCatching { ports.writeKept(null) }
            book = next
            _kept.value = next.browsers
        }
        log("기억한 컴퓨터 지움($why)")
    }

    private fun expire() {
        val next = book.fresh(System.currentTimeMillis())
        if (next != book) { store(next); log("기억한 컴퓨터 ${book.entries.size}개") }
    }

    /** 디스크에 적은 다음에 바꾼다. 못 적으면 앞의 것을 그대로 두고 false. */
    private fun store(next: KeptBook): Boolean {
        if (next == book) return true
        if (runCatching { ports.writeKept(next.write()) }.isFailure) { log("기억한 컴퓨터를 적지 못함"); return false }
        book = next
        _kept.value = next.browsers
        return true
    }

    private fun again(t: String, s: JsonPrimitive, m: JsonObject): Again {
        val p = m.str("p").orEmpty()
        val bytes = if (t == "del") null else bytesOf(m)
        // 숨긴 프로젝트의 것은 여기서 거절하지 않는다 — 앞 연결에서 열어 둔 것일 수 있다.
        val why = LinkPaths.refuse(p, emptySet()) ?: if (t == "put" && bytes == null) "data" else null
        return Again(s, t, Resent(s.content.toLongOrNull() ?: 0, p, bytes), why)
    }

    private fun bytesOf(m: JsonObject): ByteArray? = m.str("b")?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }

    /** 앞 연결에서 웹이 답을 받지 못한 것들. 적지 못한 것에는 답하지 않는다 — 웹이 쥐고 있다가 다음에 또 보낸다. */
    private suspend fun takeResent(a: Attempt, f: LinkFiles, late: List<Again>) = fileLock.withLock {
        withContext(Dispatchers.IO) { f.settle() }
        val good = late.filter { it.why == null }
        val answers = try {
            writing.withLock { withContext(Dispatchers.IO) { f.resent(good.map { it.item }) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            good.map { ResentAnswer.Failed }
        }
        val said = good.zip(answers).toMap()
        for (x in late) when (val r = said[x]) {
            ResentAnswer.Done -> answer(a, f, x.t, x.s, x.item.path, null)
            ResentAnswer.Failed -> log("다시 온 것을 적지 못함 — 답하지 않음: ${x.item.path}")
            else -> answer(a, f, x.t, x.s, x.item.path, x.why ?: if (r == ResentAnswer.Locked) "locked" else "path")
        }
        patch(a) { copy(held = f.held()) }
    }

    /** 따로 받아 둔 숨긴 프로젝트의 글을 제자리에. 넣지 못한 것은 그대로 남는다. */
    private suspend fun openHeld(a: Attempt, f: LinkFiles, all: Boolean) {
        if (f.held() == 0) return
        withContext(Dispatchers.IO) { f.settle() }
        val n = try {
            writing.withLock { withContext(Dispatchers.IO) { f.openHeld(all) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("받아 둔 글을 넣지 못함: ${e.message}")
            0
        }
        patch(a) { copy(held = f.held(), saved = saved + n) }
        if (n > 0) log("받아 둔 글 ${n}개를 넣음")
    }

    /** 서재 보내기: 보낼 수 있는 파일 → `file` 여러 개 → `snapEnd`. */
    private suspend fun sendLibrary(a: Attempt, f: LinkFiles) = fileLock.withLock {
        openHeld(a, f, all = false)
        val (all, hidden) = withContext(Dispatchers.IO) { f.list() to f.hiddenIds() }
        var sent = 0
        var skipped = 0
        for ((p, bytes) in all) {
            if (!LinkPaths.sendable(p, hidden)) { skipped++; continue }
            if (!sendBig(a, obj("t" to "file", "p" to p), Base64.getEncoder().encodeToString(bytes))) return@withLock // 채널이 닫힘
            sent++
        }
        withContext(Dispatchers.IO) { f.sent(all.filterKeys { LinkPaths.sendable(it, hidden) }, vault = false) }
        a.send(obj("t" to "snapEnd"))
        patch(a) { copy(sentFiles = sent) }
        log("서재 보냄: 파일 ${sent}개(뺀 것 ${skipped}개 — 설정 · 가린 프로젝트, 가린 프로젝트 ${hidden.size}개)")
    }

    /** 기밀 서고 열기: `vaultOpen`(ids) → 가린 프로젝트 파일(v:1) → `vaultEnd`. 다 보낸 뒤에야 쓰기를 받는다. */
    private suspend fun sendVault(a: Attempt, f: LinkFiles) = fileLock.withLock {
        openHeld(a, f, all = true)
        val (all, hidden) = withContext(Dispatchers.IO) { f.list() to f.hiddenIds() }
        a.send(JsonObject(mapOf("t" to JsonPrimitive("vaultOpen"), "ids" to JsonArray(hidden.sorted().map(::JsonPrimitive)))))
        var sent = 0
        for ((p, bytes) in all) {
            if (!LinkPaths.vaultSendable(p, hidden)) continue
            val base = JsonObject(mapOf("t" to JsonPrimitive("file"), "p" to JsonPrimitive(p), "v" to JsonPrimitive(1)))
            if (!sendBig(a, base, Base64.getEncoder().encodeToString(bytes))) { // 채널이 닫힘
                patch(a) { copy(vaultSending = false) }
                return@withLock
            }
            sent++
        }
        withContext(Dispatchers.IO) { f.sent(all.filterKeys { LinkPaths.vaultSendable(it, hidden) }, vault = true) }
        a.send(obj("t" to "vaultEnd"))
        a.vaultIds = hidden
        patch(a) { copy(vaultOpen = true, vaultSending = false) }
        log("기밀 서고 열어 보냄: 가린 프로젝트 ${hidden.size}개 · 파일 ${sent}개")
        if (a.vaultAbort) { a.vaultAbort = false; lockVault(a, "여는 중에 잠그라고 함") }
    }

    private fun lockVault(a: Attempt, why: String) {
        if (state.status.vaultSending) { a.vaultAbort = true; return }
        if (a.vaultIds == null) return
        a.vaultIds = null
        a.send(obj("t" to "vaultClose"))
        patch(a) { copy(vaultOpen = false) }
        log("기밀 서고 잠금($why)")
    }

    /** 웹이 고친 파일 하나: 규칙 검사 → 저장한 뒤 ack, 아니면 nak(why). */
    private suspend fun write(a: Attempt, f: LinkFiles, t: String, s: JsonPrimitive, m: JsonObject) = fileLock.withLock {
        val p = m.str("p").orEmpty()
        val why: String? = try {
            val hidden = withContext(Dispatchers.IO) { f.hiddenIds() }
            LinkPaths.refuse(p, hidden, vaultOpen = a.vaultIds != null) ?: run {
                val bytes = if (t == "del") null else bytesOf(m)
                if (t == "put" && bytes == null) "data"
                else {
                    writing.withLock { withContext(Dispatchers.IO) { f.write(p, bytes, s.content.toLongOrNull() ?: 0) } }
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            "path"
        } catch (e: Exception) {
            "write"
        }
        answer(a, f, t, s, p, why)
    }

    /** 받았다(ack) · 받지 않았다(nak, [why]). */
    private suspend fun answer(a: Attempt, f: LinkFiles, t: String, s: JsonPrimitive, p: String, why: String?) {
        if (why == null) {
            a.send(JsonObject(mapOf("t" to JsonPrimitive("ack"), "s" to s)))
            patch(a) { copy(saved = saved + 1) }
            log((if (t == "put") "저장" else "지움") + ": $p")
        } else {
            withContext(Dispatchers.IO) { runCatching { f.refused(s.content.toLongOrNull() ?: 0) } }
            a.send(JsonObject(mapOf("t" to JsonPrimitive("nak"), "s" to s, "why" to JsonPrimitive(why))))
            patch(a) { copy(refused = refused + 1) }
            log("거절($why): $t $p")
        }
    }

    /** 큰 내용은 나눠 보낸다. 보낼 칸이 1MB 넘게 밀리면 20ms씩 쉰다. 채널이 없어지면 false. */
    private suspend fun sendBig(a: Attempt, base: JsonObject, b: String?): Boolean {
        for (part in chunked(base, b)) {
            while (true) {
                val buffered = a.peer?.buffered() ?: -1
                if (buffered < 0) return false
                if (buffered <= 1 shl 20) break
                delay(20)
            }
            a.send(part)
        }
        return true
    }

    /** 단계와 상관없는 칸(왕복 시간 · 저장한 수 · 기밀 서고 …)만 고친다. 접은 시도의 것이면 버린다. */
    private fun patch(a: Attempt, change: LinkStatus.() -> LinkStatus) {
        if (a !== attempt) return
        state = state.copy(status = state.status.change())
        _status.value = state.status
    }

    private fun log(line: String) {
        ports.log(line)
        val t = (System.currentTimeMillis() - logFrom) / 1000.0
        _log.update { (listOf("+${"%.2f".format(t)}초  $line") + it).take(200) }
    }

    companion object {
        const val HEARTBEAT_MS = 4_000L
        const val LOST_MS = 15_000L
        /** 확인 창 최대 시간 — 웹(link.js)이 offer 뒤 answer를 기다리는 60초보다 조금 짧게. */
        const val CONFIRM_TIMEOUT_MS = CONFIRM_MS
    }
}

private fun obj(vararg kv: Pair<String, String>): JsonObject = JsonObject(kv.associate { (k, v) -> k to JsonPrimitive(v) })

/**
 * SDP 안 ICE 후보를 종류별로 센다(예: `host 2(mDNS 2) · srflx 1`). 주소는 남기지 않는다.
 * 브라우저는 로컬 주소를 `….local`(mDNS)로 숨기므로, 같은 와이파이 연결은 휴대폰이 이 이름을 풀 수 있는지에 달렸다.
 */
internal fun candidateSummary(sdp: String): String {
    val counts = linkedMapOf<String, Int>()
    var mdns = 0
    sdp.lineSequence().map { it.trim() }.filter { it.startsWith("a=candidate:") }.forEach { line ->
        val parts = line.split(' ')
        val i = parts.indexOf("typ")
        val typ = if (i < 0) "?" else parts.getOrNull(i + 1) ?: "?"
        counts[typ] = (counts[typ] ?: 0) + 1
        if (typ == "host" && parts.getOrNull(4)?.endsWith(".local") == true) mdns++
    }
    if (counts.isEmpty()) return "없음"
    return counts.entries.joinToString(" · ") { (k, v) -> if (k == "host" && mdns > 0) "$k $v(mDNS $mdns)" else "$k $v" }
}
