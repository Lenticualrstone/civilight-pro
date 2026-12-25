package app.civilight.pro.core.link

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.CandidatePairChangeEvent
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.IceCandidateErrorEvent
import org.webrtc.Logging
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 프로세스에 하나 — 네이티브 WebRTC 초기화는 한 번만. 오디오 · 영상은 쓰지 않는다(데이터 채널만). */
internal object WebRtcEngine {
    @Volatile private var factory: PeerConnectionFactory? = null

    fun factory(context: Context): PeerConnectionFactory = factory ?: synchronized(this) {
        factory ?: run {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions(),
            )
            // 진단(폴드8에서 후보 0개, 2026-12-12): 네이티브 로그를 Logcat으로(태그는 네이티브 쪽 이름 그대로).
            // 「Machine has no networks」 · 망 목록 · 포트 만들기 실패가 여기 찍힌다.
            Logging.enableLogToDebugOutput(Logging.Severity.LS_INFO)
            PeerConnectionFactory.builder().createPeerConnectionFactory().also { factory = it }
        }
    }
}

/**
 * 휴대폰 쪽 WebRTC 피어: 웹의 offer를 받아 answer를 만들고, 웹이 만든 데이터 채널 `civ`를 받는다.
 * 콜백은 WebRTC 신호 스레드에서 오므로 받는 쪽(PhoneLink)이 자기 스레드로 넘긴다.
 * 콜백 안에서 close · dispose를 부르지 않는다(네이티브 교착).
 */
internal class WebRtcPeer(
    context: Context,
    private val events: Events,
) : LinkPeer {
    interface Events {
        fun onChannel(open: Boolean)
        fun onMessage(text: String)
        fun onConnection(state: PeerConnection.PeerConnectionState)
        /** 고른 경로의 후보 종류와 내 쪽 망([PeerConnection.AdapterType] 이름). */
        fun onRoute(local: String, remote: String, adapter: String)
        /** 진단 한 줄(ICE 모으기 상태 · 후보 · 후보 오류 등). */
        fun onDiag(line: String)
    }

    private val createdAt = System.currentTimeMillis()
    private fun since() = "+${System.currentTimeMillis() - createdAt}ms"

    private val gathered = CompletableDeferred<Unit>()
    /** 지금까지 모은 내 후보 종류(host · srflx …). */
    private val candidateTypes = MutableStateFlow<List<String>>(emptyList())
    /** 신호 스레드가 넣고 자기 스레드가 읽는다. */
    @Volatile private var channel: DataChannel? = null
    private var closed = false

    private val pc: PeerConnection = WebRtcEngine.factory(context).createPeerConnection(
        rtcConfig(),
        object : PeerConnection.Observer {
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                events.onDiag("ICE 모으기 ${state.name.lowercase()} (${since()})")
                if (state == PeerConnection.IceGatheringState.COMPLETE) gathered.complete(Unit)
            }
            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) = events.onConnection(newState)
            override fun onSelectedCandidatePairChanged(event: CandidatePairChangeEvent) =
                events.onRoute(event.local.candidateType(), event.remote.candidateType(), event.local.adapterType?.name ?: "UNKNOWN")
            override fun onDataChannel(dc: DataChannel) {
                if (dc.label() != CHANNEL || channel != null) return
                channel = dc
                dc.registerObserver(object : DataChannel.Observer {
                    override fun onBufferedAmountChange(previousAmount: Long) {}
                    override fun onStateChange() {
                        when (dc.state()) {
                            DataChannel.State.OPEN -> events.onChannel(true)
                            DataChannel.State.CLOSED -> events.onChannel(false)
                            else -> {}
                        }
                    }
                    override fun onMessage(buffer: DataChannel.Buffer) {
                        if (buffer.binary) return // 규약은 JSON 글뿐
                        val b = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                        events.onMessage(b.toString(Charsets.UTF_8))
                    }
                })
            }
            override fun onSignalingChange(state: PeerConnection.SignalingState) =
                events.onDiag("신호 상태 ${state.name.lowercase()} (${since()})")
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) =
                events.onDiag("ICE 연결 ${state.name.lowercase()} (${since()})")
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceCandidate(candidate: IceCandidate) {
                candidateTypes.update { it + candidate.candidateType() }
                events.onDiag("내 후보 ${candidate.describe()} (${since()})")
            }
            override fun onIceCandidateError(event: IceCandidateErrorEvent) =
                events.onDiag("후보 오류 ${event.address}:${event.port} ${event.errorCode} ${event.errorText} url=${event.url} (${since()})")
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) =
                events.onDiag("후보 빠짐 ${candidates.size}개 (${since()})")
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onRenegotiationNeeded() {}
        },
    ) ?: error("PeerConnection 만들기 실패")

    /** 웹 offer → answer SDP. 웹과 같이 ICE 후보를 다 모은 뒤(최대 2.5초) 한 번에 돌려준다. */
    override suspend fun answer(offerSdp: String): String {
        pc.awaitSet(SessionDescription(SessionDescription.Type.OFFER, offerSdp), remote = true)
        val answer = suspendCancellableCoroutine { cont ->
            pc.createAnswer(object : SdpObserverAdapter() {
                override fun onCreateSuccess(desc: SessionDescription) = cont.resume(desc)
                override fun onCreateFailure(error: String?) = cont.resumeWithException(IllegalStateException("answer 만들기 실패: $error"))
            }, MediaConstraints())
        }
        pc.awaitSet(answer, remote = false)
        awaitCandidates()
        return pc.localDescription?.description ?: answer.description
    }

    /**
     * 후보를 기다린다(우리 규약은 후보를 따로 보내지 않고 answer에 한 번에 담는다).
     * 폴드8(2026-12-12)에서 30ms 만에 「다 모음」 · 후보 0개가 나왔다 — 안드로이드가 망 목록을 늦게 넘기면
     * 처음 한 번은 망이 없는 채로 끝난다고 알려져 있다. 그래서 곧바로 온 「다 모음」을 믿지 않고:
     * 첫 STUN 후보(srflx) 뒤 0.5초(다른 망 — 와이파이 · 휴대폰 데이터 — 의 srflx도 담으려고) · 「다 모음」인데 후보가 있거나 ·
     * 첫 후보 뒤 2.5초가 지나면 멈춘다. 다 해서 최대 6초.
     * 0.5초를 두는 까닭(폴드8 2026-12-12): 와이파이 srflx만 담고 바로 보냈더니 공유기가 헤어핀을 못 해 같은 와이파이에서
     * 실패했다. 휴대폰 데이터 srflx는 그 30ms 뒤에 왔다 — 함께 담으면 근거리 권한이 없을 때도 데이터로라도 붙는다.
     */
    private suspend fun awaitCandidates() {
        val start = System.currentTimeMillis()
        var firstAt = 0L
        var srflxAt = 0L
        while (System.currentTimeMillis() - start < 6_000) {
            val types = candidateTypes.value
            val now = System.currentTimeMillis()
            if (types.isNotEmpty() && firstAt == 0L) firstAt = now
            if ("srflx" in types && srflxAt == 0L) srflxAt = now
            if ((srflxAt > 0 && now - srflxAt >= 500) || (gathered.isCompleted && types.isNotEmpty())) break
            if (firstAt > 0 && now - firstAt > 2_500) break
            delay(50)
        }
        val types = candidateTypes.value
        events.onDiag("answer에 담는 후보 ${types.size}개 ${types.groupingBy { it }.eachCount()} (${since()})")
    }

    override fun send(text: String): Boolean {
        val dc = channel ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8)), false))
    }

    /** 데이터 채널에 쌓여 아직 못 보낸 바이트(bufferedAmount). 채널이 없으면 -1. */
    override fun buffered(): Long = channel?.takeIf { it.state() == DataChannel.State.OPEN }?.bufferedAmount() ?: -1

    /** 자기 스레드에서 부른다(콜백 안에서 부르지 않는다). 신호 스레드를 기다리므로 메인 스레드에서 부르지 않는다. */
    override fun close() {
        if (closed) return
        closed = true
        dropChannel()
        pc.close()
        dropChannel() // 닫는 사이에 막 도착한 채널
        pc.dispose()
    }

    private fun dropChannel() {
        val dc = channel ?: return
        channel = null
        dc.unregisterObserver()
        dc.close()
        dc.dispose()
    }

    private suspend fun PeerConnection.awaitSet(desc: SessionDescription, remote: Boolean) =
        suspendCancellableCoroutine { cont ->
            val obs = object : SdpObserverAdapter() {
                override fun onSetSuccess() = cont.resume(Unit)
                override fun onSetFailure(error: String?) =
                    cont.resumeWithException(IllegalStateException((if (remote) "offer" else "answer") + " 적용 실패: $error"))
            }
            if (remote) setRemoteDescription(obs, desc) else setLocalDescription(obs, desc)
        }

    private open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    companion object {
        /** 웹과 같은 STUN(Google). 공유기 바깥 주소를 알아내는 데만 쓴다. */
        const val STUN = "stun:stun.l.google.com:19302"
        const val CHANNEL = "civ"

        /** 늦게 온 망에서도 후보를 모으도록 계속 모으기(GATHER_CONTINUALLY). 모바일 WebRTC SDK들이 흔히 쓰는 값. */
        fun rtcConfig() = PeerConnection.RTCConfiguration(listOf(PeerConnection.IceServer.builder(STUN).createIceServer())).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
    }
}

/**
 * 미리 데우기: 연결을 시작하자마자(중계에 붙는 1–2초 동안) 버릴 PeerConnection 하나로 후보 모으기를 한 번 돌린다.
 * 같은 팩토리의 PeerConnection들은 망 관리자를 함께 쓰므로, 웹 offer가 올 때쯤엔 안드로이드 망 목록이 들어와 있게 된다.
 * 진짜 피어가 열리거나 시도를 접으면 닫는다. 콜백 안에서 닫지 않는다.
 */
internal class WarmUp(context: Context, private val onDiag: (String) -> Unit) : AutoCloseable {
    private val createdAt = System.currentTimeMillis()
    private var count = 0
    @Volatile private var closed = false
    private val pc: PeerConnection? = WebRtcEngine.factory(context).createPeerConnection(
        WebRtcPeer.rtcConfig(),
        object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                count++
                if (count == 1 || candidate.candidateType() != "host") {
                    onDiag("미리 데우기 후보 ${candidate.candidateType()} ${count}번째 (+${System.currentTimeMillis() - createdAt}ms)")
                }
            }
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) =
                onDiag("미리 데우기 모으기 ${state.name.lowercase()} (+${System.currentTimeMillis() - createdAt}ms)")
            override fun onSignalingChange(state: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(dc: DataChannel) {}
            override fun onRenegotiationNeeded() {}
        },
    )
    private val dc: DataChannel? = pc?.createDataChannel("warm", DataChannel.Init())

    init {
        // offer를 만들어 자기 설명으로 두면 후보 모으기가 시작된다(보내지는 않는다).
        pc?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription) {
                if (closed) return // 시작하자마자 취소함
                pc.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(d: SessionDescription) {}
                    override fun onSetSuccess() {}
                    override fun onCreateFailure(e: String?) {}
                    override fun onSetFailure(e: String?) { onDiag("미리 데우기 실패: $e") }
                }, desc)
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) { onDiag("미리 데우기 실패: $error") }
            override fun onSetFailure(error: String?) {}
        }, MediaConstraints())
    }

    override fun close() {
        if (closed) return
        closed = true
        dc?.let { it.close(); it.dispose() }
        pc?.close()
        pc?.dispose()
    }
}

/** 진단용: `typ 종류 규약 주소:포트 망=…`. 디버그 기록 · Logcat에만 남는다. */
private fun IceCandidate.describe(): String {
    val p = sdp.removePrefix("a=").split(' ')
    return "typ ${candidateType()} ${p.getOrNull(2) ?: "?"} ${p.getOrNull(4) ?: "?"}:${p.getOrNull(5) ?: "?"} 망=${adapterType?.name?.lowercase() ?: "?"}" +
        (serverUrl?.takeIf { it.isNotEmpty() }?.let { " 서버=$it" } ?: "")
}

/** SDP 후보 줄 `candidate:… typ host …`에서 종류(host · srflx · relay …)만. */
private fun IceCandidate.candidateType(): String =
    Regex(" typ (\\S+)").find(sdp)?.groupValues?.get(1) ?: "?"
