package app.civilight.pro.core.link

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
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
) {
    interface Events {
        fun onChannel(open: Boolean)
        fun onMessage(text: String)
        fun onConnection(state: PeerConnection.PeerConnectionState)
        fun onRoute(local: String, remote: String)
        /** 진단 한 줄(ICE 모으기 상태 · 후보 · 후보 오류 등). */
        fun onDiag(line: String)
    }

    private val createdAt = System.currentTimeMillis()
    private fun since() = "+${System.currentTimeMillis() - createdAt}ms"

    private val gathered = CompletableDeferred<Unit>()
    private var channel: DataChannel? = null

    private val pc: PeerConnection = WebRtcEngine.factory(context).createPeerConnection(
        PeerConnection.RTCConfiguration(listOf(PeerConnection.IceServer.builder(STUN).createIceServer())).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        },
        object : PeerConnection.Observer {
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
                events.onDiag("ICE 모으기 ${state.name.lowercase()} (${since()})")
                if (state == PeerConnection.IceGatheringState.COMPLETE) gathered.complete(Unit)
            }
            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) = events.onConnection(newState)
            override fun onSelectedCandidatePairChanged(event: CandidatePairChangeEvent) =
                events.onRoute(event.local.candidateType(), event.remote.candidateType())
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
            override fun onIceCandidate(candidate: IceCandidate) =
                events.onDiag("내 후보 ${candidate.describe()} (${since()})")
            override fun onIceCandidateError(event: IceCandidateErrorEvent) =
                events.onDiag("후보 오류 ${event.address}:${event.port} ${event.errorCode} ${event.errorText} url=${event.url} (${since()})")
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) =
                events.onDiag("후보 빠짐 ${candidates.size}개 (${since()})")
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onRenegotiationNeeded() {}
        },
    ) ?: error("WebRTC 연결을 만들지 못했어요")

    /** 웹 offer → answer SDP. 웹과 같이 ICE 후보를 다 모은 뒤(최대 2.5초) 한 번에 돌려준다. */
    suspend fun answer(offerSdp: String): String {
        pc.awaitSet(SessionDescription(SessionDescription.Type.OFFER, offerSdp), remote = true)
        val answer = suspendCancellableCoroutine { cont ->
            pc.createAnswer(object : SdpObserverAdapter() {
                override fun onCreateSuccess(desc: SessionDescription) = cont.resume(desc)
                override fun onCreateFailure(error: String?) = cont.resumeWithException(IllegalStateException("answer 만들기 실패: $error"))
            }, MediaConstraints())
        }
        pc.awaitSet(answer, remote = false)
        withTimeoutOrNull(2_500) { gathered.await() }
        return pc.localDescription?.description ?: answer.description
    }

    fun send(text: String): Boolean {
        val dc = channel ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        return dc.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8)), false))
    }

    /** 데이터 채널에 쌓여 아직 못 보낸 바이트(bufferedAmount). 채널이 없으면 -1. */
    fun buffered(): Long = channel?.takeIf { it.state() == DataChannel.State.OPEN }?.bufferedAmount() ?: -1

    /** 자기 스레드에서 부른다(콜백 안에서 부르지 않는다). */
    fun close() {
        channel?.let {
            it.unregisterObserver()
            it.close()
            it.dispose()
        }
        channel = null
        pc.close()
        pc.dispose()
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
