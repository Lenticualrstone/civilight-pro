package app.civilight.pro.core.link

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.webrtc.PeerConnection
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 연결 단계. */
enum class LinkPhase {
    /** 아직 아무것도 안 함 · 사용자가 끊음. */
    Idle,
    /** 공개 중계에 붙는 중. */
    Relay,
    /** 방에 들어와 2초마다 join을 보내며 웹의 offer를 기다리는 중. */
    Knocking,
    /**
     * offer를 받아 웹 이름(`device`)을 알았고, 휴대폰 사용자가 「이 브라우저와 연결할까요?」에 답하기를 기다리는 중
     * (확정 시안 2026-12-12 결정 2). 그동안 answer(후보 모으기)는 미리 만들어 둔다. [accept] · [decline].
     */
    Confirming,
    /** offer를 받아 answer를 보냈고 데이터 채널이 열리기를 기다리는 중. */
    Answering,
    /** 데이터 채널 `civ` 열림 — ping/pong이 도는 중. */
    Open,
    /** 열렸다가 끊김(15초 무응답 · 웹이 닫음 · 연결 실패). */
    Lost,
    /** 열리기 전에 실패. */
    Failed,
}

/** 화면에 보일 연결 상태(한 장). 시간은 모두 밀리초. */
data class LinkStatus(
    val phase: LinkPhase = LinkPhase.Idle,
    /** 붙은 공개 중계 수(0–2). */
    val relays: Int = 0,
    val channelOpen: Boolean = false,
    /** 시작부터 채널이 열리기까지. */
    val openAfterMs: Long? = null,
    /** 고른 경로의 후보 종류 「내 쪽 ↔ 웹 쪽」(host = 같은 망 직접 · srflx = 공유기 넘어 · relay = TURN). */
    val route: String? = null,
    /** 휴대폰이 보낸 ping → 웹 pong 왕복 시간. */
    val lastRttMs: Long? = null,
    val minRttMs: Long? = null,
    val maxRttMs: Long? = null,
    val pongs: Int = 0,
    /** 파일 연결 쓰는지(아니면 연결 시험만). */
    val filesMode: Boolean = false,
    /** 보낸 서재 파일 수(아직 안 보냈으면 null). */
    val sentFiles: Int? = null,
    /** 웹이 고친 것을 저장(ack) · 거절(nak)한 수. */
    val saved: Int = 0,
    val refused: Int = 0,
    /** 실패 · 끊김 이유(사용자에게 보일 글). */
    val message: String? = null,
    /**
     * 웹이 offer에 붙여 보낸 자기 이름(예: 「Chrome · macOS」). 지금 웹(link.js)은 보내지 않아 늘 null —
     * 보내게 되면 확인 · 연결됨 화면에 그대로 쓴다(§6에 아직 없는 칸, 질문으로 남김).
     */
    val browser: String? = null,
    /** 기밀 서고를 웹에도 열어 두었는지(`vaultOpen` … `vaultEnd`를 다 보낸 뒤 true, `vaultClose` · 끊김에 false). */
    val vaultOpen: Boolean = false,
    /** 기밀 서고를 여는 중(파일을 보내는 중). */
    val vaultSending: Boolean = false,
)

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
 * - 쓰기와 서재 보내기는 온 순서대로 하나씩(같은 파일 put → del이 뒤바뀌지 않게).
 * - 큰 내용은 48,000자씩 나눠 보내고, 나눠 온 것은 이어 붙인다(웹 link.js와 같게). 보낼 칸이 1MB 넘게 밀리면 쉰다.
 * - 기밀 서고는 아직 없어 가린 프로젝트 쓰기는 늘 거절(`locked`).
 * 파일이 없으면 「연결만 해 보기」: `ready`에는 빈 서재로 답하고, `put` · `del`은 저장하지 않고 `nak`(`why: "test"`).
 *
 * 모든 상태는 전용 스레드 하나(`civ-link`)에서만 바꾼다. 다 쓰면 [release].
 */
class PhoneLink(context: Context, private val files: LinkFiles? = null) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "civ-link").apply { isDaemon = true } }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val scope: CoroutineScope = CoroutineScope(
        SupervisorJob() + dispatcher + CoroutineExceptionHandler { _, e -> scope.launch { fail("오류: ${e.message ?: e::class.simpleName}") } },
    )
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).build()

    private val _status = MutableStateFlow(LinkStatus())
    val status: StateFlow<LinkStatus> = _status.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    /** 개발 화면용 기록(새 줄이 앞). 비밀 · SDP 원문은 남기지 않는다. */
    val log: StateFlow<List<String>> = _log.asStateFlow()

    // ── 한 번의 시도(세션) ── 모두 civ-link 스레드에서만 만진다.
    private var gen = 0
    private var startedAt = 0L
    private var device = ""
    private var relay: RelayRoom? = null
    private var peer: WebRtcPeer? = null
    private var warm: WarmUp? = null
    private val jobs = mutableListOf<Job>()
    private var lastRx = 0L
    private val reassembler = Reassembler()
    /** 쓰기 · 서재 보내기를 온 순서대로 하나씩(Mutex는 먼저 온 차례대로 넘겨준다). */
    private val fileLock = Mutex()
    private var pingSentAt = 0L
    /** 웹에 열어 둔 기밀 서고(가린 프로젝트 id). null = 잠김. civ-link 스레드에서만 바꾼다. */
    private var vaultIds: Set<String>? = null
    /** 기밀 서고를 보내는 사이에 잠그라는 말이 왔다(화면 꺼짐 등) — 다 보낸 뒤 바로 닫는다. */
    private var vaultAbort = false

    /** 「이 브라우저와 연결할까요?」에 답하기를 기다리는지(offer를 받은 뒤 answer를 보내지 않고 멈춘다). */
    private var confirmFirst = false
    /** 확인을 기다리는 동안 미리 만들어 둔 answer. */
    private var pendingAnswer: Deferred<String?>? = null
    private var pendingPeerId: String? = null

    /**
     * 연결 코드(QR 글)로 연결한다. 이미 연결 중이면 끊고 새로.
     * [confirm]이면 웹 offer가 온 뒤 [LinkPhase.Confirming]에서 멈추고 [accept] · [decline]을 기다린다.
     */
    fun connect(codeText: String, device: String, confirm: Boolean = false) {
        scope.launch {
            confirmFirst = confirm
            teardown()
            val code = LinkCode.parse(codeText)
            if (code == null) {
                _status.value = LinkStatus(LinkPhase.Failed, message = "Civilight 연결 코드가 아니에요")
                return@launch
            }
            start(code, device)
        }
    }

    /** 「연결」: 미리 만들어 둔 answer를 웹에 보낸다. */
    fun accept() {
        scope.launch {
            val a = pendingAnswer ?: return@launch
            val peerId = pendingPeerId ?: return@launch
            if (_status.value.phase != LinkPhase.Confirming) return@launch
            pendingAnswer = null
            val g = gen
            _status.update { it.copy(phase = LinkPhase.Answering) }
            log("연결 확인함")
            session {
                val answer = a.await() ?: return@session
                if (g != gen) return@session
                relay?.send(obj("t" to "answer", "peer" to peerId, "sdp" to answer))
                log("answer 보냄 · 내 후보: " + candidateSummary(answer))
            }
            // 확인한 뒤 30초 안에 채널이 안 열리면 실패.
            session {
                delay(30_000)
                if (g == gen && !_status.value.channelOpen) fail("연결하지 못했어요. 같은 와이파이에서 다시 시도해 주세요.")
            }
        }
    }

    /** 「취소」: 웹에 `decline`을 보내고 그만둔다(웹은 새 QR을 띄운다). */
    fun decline() {
        scope.launch {
            val peerId = pendingPeerId
            if (peerId != null) relay?.send(obj("t" to "decline", "peer" to peerId))
            delay(300)
            teardown()
            _status.update { it.copy(phase = LinkPhase.Idle, message = null) }
            log("연결 취소(휴대폰)")
        }
    }

    /** 사용자가 끊기. 열려 있으면 웹에 `bye`를 보낸다. */
    fun disconnect() {
        scope.launch {
            if (_status.value.channelOpen) {
                send(obj("t" to "bye"))
                delay(100)
            }
            teardown()
            _status.update { it.copy(phase = LinkPhase.Idle, channelOpen = false, vaultOpen = false, vaultSending = false, message = "끊었어요") }
            log("연결 끊음(휴대폰)")
        }
    }

    /**
     * 기밀 서고를 웹에도 연다(휴대폰에서 인증한 뒤 부른다). `{t:"vaultOpen", ids}` → 가린 프로젝트 파일 `{t:"file", p, b, v:1}` …
     * → `{t:"vaultEnd"}`. 그 뒤로 가린 프로젝트의 put · del을 받는다. 채널이 없거나 파일 연결이 아니면 아무것도 하지 않는다.
     */
    fun openVault() {
        scope.launch {
            val f = files ?: return@launch
            if (!_status.value.channelOpen || vaultIds != null || _status.value.vaultSending) return@launch
            vaultAbort = false
            _status.update { it.copy(vaultSending = true) }
            session { sendVault(f) }
        }
    }

    /**
     * 기밀 서고를 다시 잠근다: `{t:"vaultClose"}`를 보내고 가린 프로젝트 쓰기를 거절한다. 열려 있지 않으면 아무것도 하지 않는다.
     * [why]는 기록용(「휴대폰 화면 잠금」 · 「웹에서 잠금」 등).
     */
    fun closeVault(why: String) {
        scope.launch { lockVault(why) }
    }

    /** 화면을 닫을 때. 이 뒤로는 쓰지 않는다. */
    fun release() {
        scope.launch { teardown() }.invokeOnCompletion {
            scope.cancel()
            executor.shutdown()
        }
    }

    private suspend fun start(code: LinkCode, device: String) {
        val g = ++gen
        startedAt = System.currentTimeMillis()
        this.device = device
        _log.value = emptyList()
        _status.value = LinkStatus(LinkPhase.Relay, filesMode = files != null)
        val peerId = randomBytes(8).toHex()
        log("방 ${code.roomHint}… 공개 중계에 붙는 중")
        // 중계에 붙는 동안 WebRTC 망 목록을 미리 받아 둔다(폴드8 후보 0개 대응, WebRtcPeer.awaitCandidates 참고).
        warm = WarmUp(appContext) { line -> scope.launch { if (g == gen) log(line) } }

        val room = RelayRoom(code, ME, http, scope) { m -> if (g == gen) onNote(g, m, peerId) }
        relay = room
        val ok = room.open()
        if (g != gen) { room.close(); return }
        if (ok.isEmpty()) {
            fail("중계 서버에 닿지 않아요")
            return
        }
        log("중계 ${ok.size}/${RelayRoom.RELAYS.size} 붙음: " + ok.joinToString { it.substringAfter("//").substringBefore(':') })
        _status.update { it.copy(phase = LinkPhase.Knocking, relays = ok.size) }

        // 구독이 늦게 붙어도 닿도록 2초마다 두드린다(최대 30초).
        session {
            val join = obj("t" to "join", "peer" to peerId, "device" to device)
            var knocks = 0
            while (peer == null && System.currentTimeMillis() - startedAt < 30_000) {
                room.send(join)
                knocks++
                if (knocks == 1) log("join 보냄 — 웹의 offer 기다리는 중")
                delay(2_000)
            }
            if (peer == null) fail("웹이 응답하지 않아요. 코드가 바뀌었을 수 있어요.")
        }
        // 50초가 지나도 채널이 안 열리면 실패(웹은 20초 만에 포기하고 새 코드를 띄운다).
        session {
            delay(50_000)
            if (!_status.value.channelOpen && _status.value.phase != LinkPhase.Confirming && pendingAnswer == null)
                fail("연결하지 못했어요. 같은 와이파이에서 다시 시도해 주세요.")
        }
    }

    private fun onNote(g: Int, m: JsonObject, peerId: String) {
        if (m.str("t") != "offer" || m.str("to") != peerId || peer != null) return
        val sdp = m.str("sdp") ?: return
        log("offer 받음 · 웹 후보: " + candidateSummary(sdp))
        networkDiag(appContext).forEach(::log)
        val browser = m.str("device")?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
        val p = WebRtcPeer(appContext, PeerEvents(g))
        peer = p
        if (confirmFirst) {
            // 확인 창을 띄우는 동안 answer(후보 모으기)를 미리 만든다. 보내는 것은 [accept] 뒤.
            _status.update { it.copy(phase = LinkPhase.Confirming, browser = browser) }
            pendingPeerId = peerId
            pendingAnswer = scope.async {
                try {
                    p.answer(sdp)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (g == gen) fail(e.message ?: "answer를 만들지 못했어요")
                    null
                }
            }.also { jobs += it }
            log("확인 기다림 · 웹: ${browser ?: "이름 없음"}")
            // 웹은 offer를 보낸 뒤 60초 안에 answer가 없으면 새 QR을 띄운다(link.js). 그보다 조금 일찍 확인 창을 닫는다 —
            // 늦게 「연결」을 눌러 이미 떠난 웹에 answer를 보내고 30초를 더 기다리지 않게.
            session {
                delay(CONFIRM_TIMEOUT_MS)
                if (g == gen && _status.value.phase == LinkPhase.Confirming)
                    fail("확인이 늦어 웹이 새 QR을 띄웠어요. 다시 찍어 주세요.")
            }
            return
        }
        _status.update { it.copy(phase = LinkPhase.Answering, browser = browser) }
        session {
            val answer = try {
                p.answer(sdp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (g == gen) fail(e.message ?: "answer를 만들지 못했어요")
                return@session
            }
            if (g != gen) return@session
            relay?.send(obj("t" to "answer", "peer" to peerId, "sdp" to answer))
            log("answer 보냄 · 내 후보: " + candidateSummary(answer))
        }
    }

    /** WebRTC 신호 스레드 → civ-link 스레드. 지난 시도(gen이 다름)의 소식은 버린다. */
    private inner class PeerEvents(private val g: Int) : WebRtcPeer.Events {
        private fun post(block: () -> Unit) {
            scope.launch { if (g == gen) block() }
        }

        override fun onChannel(open: Boolean) = post { if (open) opened() else lost("데이터 채널이 닫혔어요") }
        override fun onMessage(text: String) = post { received(text) }
        override fun onDiag(line: String) = post { log(line) }
        override fun onRoute(local: String, remote: String) = post {
            _status.update { it.copy(route = "$local ↔ $remote") }
            log("경로: 내 쪽 $local ↔ 웹 쪽 $remote")
        }
        override fun onConnection(state: PeerConnection.PeerConnectionState) = post {
            log("WebRTC 연결 상태: ${state.name.lowercase()}")
            if (state == PeerConnection.PeerConnectionState.FAILED || state == PeerConnection.PeerConnectionState.CLOSED) {
                if (_status.value.channelOpen) lost("WebRTC 연결이 끊겼어요(${state.name.lowercase()})")
                else fail("연결하지 못했어요(${state.name.lowercase()}). 같은 와이파이에서 다시 시도해 주세요.")
            }
        }
    }

    private fun opened() {
        if (_status.value.channelOpen) return
        relay?.close() // 채널이 열리면 중계는 끊는다(규약)
        relay = null
        warm?.close()
        warm = null
        val after = System.currentTimeMillis() - startedAt
        _status.update { it.copy(phase = LinkPhase.Open, channelOpen = true, openAfterMs = after, relays = 0, message = null) }
        log("데이터 채널 열림(${"%.1f".format(after / 1000.0)}초) · 중계 끊음")
        lastRx = System.currentTimeMillis()
        reassembler.clear()
        send(obj("t" to "hello", "device" to device))
        session {
            while (isActive) {
                delay(HEARTBEAT_MS)
                if (System.currentTimeMillis() - lastRx > LOST_MS) {
                    lost("15초 동안 웹에서 아무것도 오지 않았어요")
                    break
                }
                pingSentAt = System.currentTimeMillis()
                send(obj("t" to "ping"))
            }
        }
    }

    private fun received(text: String) {
        lastRx = System.currentTimeMillis()
        val raw = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val m = reassembler.accept(raw) ?: return // 나눠 오는 중
        when (val t = m.str("t")) {
            "ping" -> send(obj("t" to "pong"))
            "pong" -> if (pingSentAt > 0) {
                val rtt = lastRx - pingSentAt
                pingSentAt = 0
                _status.update {
                    it.copy(
                        lastRttMs = rtt,
                        minRttMs = minOf(it.minRttMs ?: rtt, rtt),
                        maxRttMs = maxOf(it.maxRttMs ?: rtt, rtt),
                        pongs = it.pongs + 1,
                    )
                }
            }
            "ready" -> {
                val f = files
                if (f != null) session { sendLibrary(f) }
                else {
                    // 연결 시험: 서재는 비워서 보낸다(웹이 「불러오는 중」에 머물지 않게).
                    send(obj("t" to "snapEnd"))
                    log("웹 ready → 빈 서재로 답함(연결 시험이라 파일은 보내지 않아요)")
                }
            }
            "put", "del" -> {
                val s = m["s"] as? JsonPrimitive ?: return
                val f = files
                if (f != null) session { write(f, t, s, m) }
                else {
                    // 연결 시험: 저장하지 않고 거절.
                    send(JsonObject(mapOf("t" to JsonPrimitive("nak"), "s" to s, "why" to JsonPrimitive("test"))))
                    log("$t ${m.str("p") ?: ""} → 거절(연결 시험 중이라 저장하지 않아요)")
                }
            }
            "vaultLock" -> lockVault("웹에서 잠금")
            "bye" -> lost("웹에서 연결을 끊었어요")
            else -> log("받음: $t")
        }
    }

    /** 서재 보내기: 보낼 수 있는 파일 → `file` 여러 개 → `snapEnd`. */
    private suspend fun sendLibrary(f: LinkFiles) = fileLock.withLock {
        val (all, hidden) = withContext(Dispatchers.IO) { f.list() to f.hiddenIds() }
        var sent = 0
        var skipped = 0
        for ((p, bytes) in all) {
            if (!LinkPaths.sendable(p, hidden)) { skipped++; continue }
            if (!sendBig(obj("t" to "file", "p" to p), Base64.getEncoder().encodeToString(bytes))) return@withLock // 채널이 닫힘
            sent++
        }
        send(obj("t" to "snapEnd"))
        _status.update { it.copy(sentFiles = sent) }
        log("서재 보냄: 파일 ${sent}개(뺀 것 ${skipped}개 — 설정 · 가린 프로젝트, 가린 프로젝트 ${hidden.size}개)")
    }

    /** 기밀 서고 열기: `vaultOpen`(ids) → 가린 프로젝트 파일(v:1) → `vaultEnd`. 다 보낸 뒤에야 쓰기를 받는다. */
    private suspend fun sendVault(f: LinkFiles) = fileLock.withLock {
        val (all, hidden) = withContext(Dispatchers.IO) { f.list() to f.hiddenIds() }
        send(JsonObject(mapOf("t" to JsonPrimitive("vaultOpen"), "ids" to JsonArray(hidden.sorted().map(::JsonPrimitive)))))
        var sent = 0
        for ((p, bytes) in all) {
            if (!LinkPaths.vaultSendable(p, hidden)) continue
            val base = JsonObject(mapOf("t" to JsonPrimitive("file"), "p" to JsonPrimitive(p), "v" to JsonPrimitive(1)))
            if (!sendBig(base, Base64.getEncoder().encodeToString(bytes))) { // 채널이 닫힘
                _status.update { it.copy(vaultSending = false) }
                return@withLock
            }
            sent++
        }
        send(obj("t" to "vaultEnd"))
        vaultIds = hidden
        _status.update { it.copy(vaultOpen = true, vaultSending = false) }
        log("기밀 서고 열어 보냄: 가린 프로젝트 ${hidden.size}개 · 파일 ${sent}개")
        if (vaultAbort) { vaultAbort = false; lockVault("여는 중에 잠그라고 함") }
    }

    private fun lockVault(why: String) {
        if (_status.value.vaultSending) { vaultAbort = true; return }
        if (vaultIds == null) return
        vaultIds = null
        send(obj("t" to "vaultClose"))
        _status.update { it.copy(vaultOpen = false) }
        log("기밀 서고 잠금($why)")
    }

    /** 웹이 고친 파일 하나: 규칙 검사 → 저장한 뒤 ack, 아니면 nak(why). */
    private suspend fun write(f: LinkFiles, t: String, s: JsonPrimitive, m: JsonObject) = fileLock.withLock {
        val p = m.str("p").orEmpty()
        val why: String? = try {
            val hidden = withContext(Dispatchers.IO) { f.hiddenIds() }
            LinkPaths.refuse(p, hidden, vaultOpen = vaultIds != null) ?: run {
                val bytes = if (t == "del") null else m.str("b")?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
                if (t == "put" && bytes == null) "data"
                else {
                    withContext(Dispatchers.IO) { f.write(p, bytes) }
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
        if (why == null) {
            send(JsonObject(mapOf("t" to JsonPrimitive("ack"), "s" to s)))
            _status.update { it.copy(saved = it.saved + 1) }
            log((if (t == "put") "저장" else "지움") + ": $p")
        } else {
            send(JsonObject(mapOf("t" to JsonPrimitive("nak"), "s" to s, "why" to JsonPrimitive(why))))
            _status.update { it.copy(refused = it.refused + 1) }
            log("거절($why): $t $p")
        }
    }

    /** 큰 내용은 나눠 보낸다. 보낼 칸이 1MB 넘게 밀리면 20ms씩 쉰다. 채널이 없어지면 false. */
    private suspend fun sendBig(base: JsonObject, b: String?): Boolean {
        for (part in chunked(base, b)) {
            while (true) {
                val buffered = peer?.buffered() ?: -1
                if (buffered < 0) return false
                if (buffered <= 1 shl 20) break
                delay(20)
            }
            send(part)
        }
        return true
    }

    private fun send(o: JsonObject) {
        peer?.send(o.toString())
    }

    private fun lost(why: String) {
        teardown()
        _status.update { it.copy(phase = LinkPhase.Lost, channelOpen = false, vaultOpen = false, vaultSending = false, message = why) }
        log("끊김: $why")
    }

    private fun fail(why: String) {
        teardown()
        _status.update { it.copy(phase = LinkPhase.Failed, channelOpen = false, vaultOpen = false, vaultSending = false, message = why) }
        log("실패: $why")
    }

    /** 지금 시도를 모두 정리한다. 이 뒤로 오는 지난 시도의 소식은 gen이 달라 버려진다. */
    private fun teardown() {
        gen++
        jobs.forEach { it.cancel() }
        jobs.clear()
        relay?.close()
        relay = null
        peer?.close()
        peer = null
        warm?.close()
        warm = null
        pingSentAt = 0
        reassembler.clear()
        vaultIds = null
        vaultAbort = false
        pendingAnswer = null
        pendingPeerId = null
    }

    private fun session(block: suspend CoroutineScope.() -> Unit) {
        jobs += scope.launch(block = block)
    }

    private fun log(line: String) {
        Log.i(TAG, line) // 진단: adb logcat -s CivLink
        val t = (System.currentTimeMillis() - startedAt) / 1000.0
        _log.update { (listOf("+${"%.2f".format(t)}초  $line") + it).take(200) }
    }

    companion object {
        private const val ME = "phone"
        private const val TAG = "CivLink"
        const val HEARTBEAT_MS = 4_000L
        const val LOST_MS = 15_000L
        /** 확인 창 최대 시간 — 웹(link.js)이 offer 뒤 answer를 기다리는 60초보다 조금 짧게. */
        const val CONFIRM_TIMEOUT_MS = 55_000L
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
