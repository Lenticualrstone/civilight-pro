package app.civilight.pro.core.link

import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * [PhoneLink]가 바깥(안드로이드 · WebRTC · 소켓)에 기대는 것 모두. 진짜는 [AndroidLinkPorts], 시험에서는 가짜.
 * [PhoneLink]의 닫는 순서 · 쓰는 중 끊기를 기기 없이 시험하려고 나눴다 — 여기에 규칙을 두지 않는다.
 */
internal interface LinkPorts {
    /** 진단 한 줄([error]가 있으면 경고). */
    fun log(line: String, error: Throwable? = null)

    /** 휴대폰에 쓸 수 있는 인터넷이 있는지. */
    fun online(): Boolean

    /** 이 기기에서 보이는 망(진단용). 오래 걸릴 수 있어 다른 스레드에서 부른다. */
    fun networks(): List<String>

    /** [peer] · [warmUp]에 드는 무거운 준비. 다른 스레드에서 부른다. */
    fun loadEngine()

    fun peer(events: WebRtcPeer.Events): LinkPeer

    /** 미리 데우기를 시작한다. 닫을 때까지 돈다. */
    fun warmUp(onDiag: (String) -> Unit): AutoCloseable

    /** 방 하나를 준비한다(아직 붙지 않는다). 받은 쪽지는 [scope]에서 [onNote]로. */
    suspend fun room(code: LinkCode, scope: CoroutineScope, onDiag: (String) -> Unit, onNote: suspend (JsonObject) -> Unit): LinkRoom

    /** 기억한 컴퓨터의 장부([KeptBook]). 없으면 null. */
    fun readKept(): String?

    /** 장부를 원자적으로 쓴다(null = 지움). 디스크에 내려간 뒤에 돌아오고, 못 쓰면 던진다. */
    fun writeKept(text: String?)

    /** 다 썼을 때. 시도들이 모두 닫힌 뒤에 한 번. */
    fun release()
}

/** 공개 중계로 만난 방 하나([RelayRoom]). */
internal interface LinkRoom {
    /** 중계 모두에 붙어 본다. 붙은 중계 주소(비면 실패). */
    suspend fun open(): List<String>

    fun send(fields: Map<String, JsonElement>)

    /** 기다리지 않는다. 붙는 도중에도 부를 수 있다. */
    fun close()
}

/** 웹과 이어진 WebRTC 피어([WebRtcPeer]). */
internal interface LinkPeer {
    suspend fun answer(offerSdp: String): String

    fun send(text: String): Boolean

    /** 아직 못 보낸 바이트. 채널이 없으면 -1. */
    fun buffered(): Long

    fun close()
}
