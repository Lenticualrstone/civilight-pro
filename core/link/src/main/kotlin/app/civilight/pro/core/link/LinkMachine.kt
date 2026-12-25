package app.civilight.pro.core.link

/*
 * 연결 단계가 바뀌는 규칙만 모은 순수한 상태 기계. WebRTC · 소켓 · 시계 · 안드로이드를 모른다.
 * 일어난 일([LinkEvent])을 넣으면 다음 상태와 할 일([LinkEffect])이 나온다. 할 일은 [PhoneLink]가 한다.
 *
 * 시도마다 번호([LinkState.gen])가 하나다. 취소 · 끊김 · 실패 · 새 연결에서 번호가 바뀌므로, 지난 시도에서 늦게 온
 * offer · 채널 열림 · 시간 초과는 상태를 되살리지 못한다.
 */

/** 시작부터 웹의 offer를 기다리는 시간. */
internal const val FIND_MS = 30_000L
/** 확인을 기다리는 시간 — 웹(link.js)이 offer 뒤 answer를 기다리는 60초보다 조금 짧게. */
internal const val CONFIRM_MS = 55_000L
/** 확인한 뒤 채널이 열리기를 기다리는 시간. */
internal const val JOIN_MS = 30_000L
/** 확인 없이 잇는 길(연결 시험)에서 중계에 붙은 때부터 채널이 열리기까지. */
internal const val DIRECT_MS = 50_000L

internal data class LinkState(
    val gen: Int = 0,
    val status: LinkStatus = LinkStatus(),
    /** 지금 잇는 QR의 방(비밀은 두지 않는다). 같은 QR을 두 번 눌렀는지 가른다. */
    val topic: String? = null,
    val confirmFirst: Boolean = false,
    val startedAt: Long = 0,
    /** 중계에 붙은 시각. [DIRECT_MS]는 여기서부터 센다. */
    val relaysAt: Long = 0,
)

internal sealed interface LinkEvent {
    /** 시도에 딸린 소식. 번호가 지금과 다르면 버린다. */
    sealed interface OfAttempt : LinkEvent { val gen: Int }

    /**
     * 사용자: QR을 찍음. [code]가 null이면 Civilight 연결 QR이 아님.
     * [kept]가 있으면 스캔 없이 기억한 컴퓨터로. 그때 [code]가 null이면 그사이 지워진 것.
     */
    data class Connect(
        val code: LinkCode?, val device: String, val confirmFirst: Boolean, val files: Boolean, val kept: KeptBrowser? = null,
    ) : LinkEvent
    /** 사용자: 확인에서 「연결」. */
    data object Accept : LinkEvent
    /** 사용자: 취소 · 연결 끊기 · 닫기. */
    data object Stop : LinkEvent

    data class RelaysUp(override val gen: Int, val count: Int) : OfAttempt
    data class RelaysDown(override val gen: Int, val online: Boolean) : OfAttempt
    data class Offer(override val gen: Int, val sdp: String, val browser: String?) : OfAttempt
    data class ChannelOpen(override val gen: Int) : OfAttempt
    /** 채널 · 피어가 닫히거나 실패, 웹의 `bye`, 15초 무응답, 뜻밖의 오류. */
    data class Dropped(override val gen: Int) : OfAttempt
    /** [phase]에서 기다린 시간이 다 됨([LinkEffect.Wait]). [online]은 그때 인터넷이 있었는지. */
    data class TimeUp(override val gen: Int, val phase: LinkPhase, val online: Boolean) : OfAttempt
}

/** 시도를 접을 때 웹에 하는 인사. */
internal enum class Farewell { None, Decline, Bye }

internal sealed interface LinkEffect {
    /** 지금 시도의 것(중계 · 피어 · 타이머)을 모두 닫는다. */
    data class End(val farewell: Farewell) : LinkEffect
    /** 새 시도: 중계에 붙는다. */
    data class Begin(val gen: Int, val code: LinkCode, val device: String) : LinkEffect
    /** 2초마다 join. */
    data object Knock : LinkEffect
    /** 피어를 만들고 answer를 준비한다(보내지는 않는다). */
    data class Prepare(val sdp: String) : LinkEffect
    data object SendAnswer : LinkEffect
    /** 중계를 끊고 hello · ping을 시작한다. */
    data object GoLive : LinkEffect
    /** [ms] 뒤에 [LinkEvent.TimeUp]. 그때 단계가 이미 넘어갔으면 버려진다. */
    data class Wait(val phase: LinkPhase, val ms: Long) : LinkEffect
}

internal data class LinkStep(val state: LinkState, val effects: List<LinkEffect> = emptyList())

/** 상태 [s]에서 [e]가 일어났을 때([now] = 지금 시각, 밀리초). */
internal fun reduce(s: LinkState, e: LinkEvent, now: Long): LinkStep {
    if (e is LinkEvent.OfAttempt && e.gen != s.gen) return LinkStep(s)
    val phase = s.status.phase
    return when (e) {
        is LinkEvent.Connect -> connect(s, e, now)

        LinkEvent.Accept ->
            if (phase != LinkPhase.Confirming) LinkStep(s)
            else LinkStep(
                s.with { copy(phase = LinkPhase.Answering, confirmUntil = null) },
                listOf(LinkEffect.SendAnswer, LinkEffect.Wait(LinkPhase.Answering, JOIN_MS)),
            )

        LinkEvent.Stop -> when {
            phase == LinkPhase.Idle -> LinkStep(s)
            s.live -> s.ended(LinkPhase.Idle, null, s.farewell)
            else -> LinkStep(s.with { copy(phase = LinkPhase.Idle, fail = null) }) // 실패 · 끊김을 보고 닫음
        }

        is LinkEvent.RelaysUp ->
            if (phase != LinkPhase.Relay) LinkStep(s)
            else LinkStep(s.copy(relaysAt = now).with { copy(phase = LinkPhase.Knocking, relays = e.count) }, listOf(LinkEffect.Knock))

        is LinkEvent.RelaysDown ->
            if (phase != LinkPhase.Relay) LinkStep(s)
            else s.ended(LinkPhase.Failed, if (e.online) LinkFail.ConnectFailed else LinkFail.NoInternet)

        is LinkEvent.Offer -> when {
            phase != LinkPhase.Knocking -> LinkStep(s) // 두 중계로 겹쳐 오거나 이미 받은 뒤
            s.confirmFirst -> LinkStep(
                s.with { copy(phase = LinkPhase.Confirming, browser = e.browser ?: browser, confirmUntil = now + CONFIRM_MS) },
                listOf(LinkEffect.Prepare(e.sdp), LinkEffect.Wait(LinkPhase.Confirming, CONFIRM_MS)),
            )
            else -> LinkStep(
                s.with { copy(phase = LinkPhase.Answering, browser = e.browser ?: browser) },
                listOf(
                    LinkEffect.Prepare(e.sdp), LinkEffect.SendAnswer,
                    LinkEffect.Wait(LinkPhase.Answering, (s.relaysAt + DIRECT_MS - now).coerceAtLeast(0)),
                ),
            )
        }

        is LinkEvent.ChannelOpen ->
            if (phase != LinkPhase.Answering) LinkStep(s)
            else LinkStep(
                s.with { copy(phase = LinkPhase.Open, channelOpen = true, openAfterMs = now - s.startedAt, relays = 0) },
                listOf(LinkEffect.GoLive),
            )

        is LinkEvent.Dropped -> when {
            phase == LinkPhase.Open -> s.ended(LinkPhase.Lost, LinkFail.Lost)
            s.live -> s.ended(LinkPhase.Failed, LinkFail.ConnectFailed)
            else -> LinkStep(s)
        }

        is LinkEvent.TimeUp -> when {
            e.phase == LinkPhase.Knocking && (phase == LinkPhase.Relay || phase == LinkPhase.Knocking) ->
                s.ended(LinkPhase.Failed, if (e.online) LinkFail.NotFound else LinkFail.NoInternet)
            e.phase != phase -> LinkStep(s)
            phase == LinkPhase.Confirming -> s.ended(LinkPhase.Failed, LinkFail.ConfirmTimeout)
            phase == LinkPhase.Answering -> s.ended(LinkPhase.Failed, LinkFail.ConnectFailed)
            else -> LinkStep(s)
        }
    }
}

private fun connect(s: LinkState, e: LinkEvent.Connect, now: Long): LinkStep {
    val code = e.code
    val close = if (s.live) listOf(LinkEffect.End(s.farewell)) else emptyList()
    if (code == null) {
        // 편집 중에 엉뚱한 QR을 찍었다고 웹에서 쓰던 연결을 끊지 않는다.
        if (s.status.phase == LinkPhase.Open) return LinkStep(s)
        val fail = if (e.kept != null) LinkFail.NotFound else LinkFail.OtherQr
        return LinkStep(LinkState(gen = s.gen + 1, status = LinkStatus(LinkPhase.Failed, browser = e.name, kept = e.kept?.id, fail = fail)), close)
    }
    // 두 번 누름: 웹은 먼저 온 join에만 답하므로 새로 시작하면 이어지던 것까지 잃는다.
    if (s.live && s.topic == code.topic) return LinkStep(s)
    val gen = s.gen + 1
    return LinkStep(
        LinkState(gen, LinkStatus(LinkPhase.Relay, filesMode = e.files, browser = e.name, kept = e.kept?.id), code.topic, e.confirmFirst, now),
        close + LinkEffect.Begin(gen, code, e.device) + LinkEffect.Wait(LinkPhase.Knocking, FIND_MS),
    )
}

private val LinkEvent.Connect.name: String? get() = kept?.name?.takeIf { it.isNotEmpty() }

/** 닫을 것이 있는 단계인지(잇는 중 · 편집 중). */
private val LinkState.live: Boolean
    get() = when (status.phase) {
        LinkPhase.Idle, LinkPhase.Lost, LinkPhase.Failed -> false
        LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering, LinkPhase.Open -> true
    }

/**
 * 휴대폰에서 그만둘 때: 두드리기(join) 전이면 말없이, 두드린 뒤면 `decline`, 열린 뒤면 `bye`.
 * 웹은 처음 온 join 하나에 묶이므로, 찾는 중에 그만둔 것도 알려야 곧바로 새 QR을 띄운다(안 알리면 최대 60초 「연결하는 중」).
 */
private val LinkState.farewell: Farewell
    get() = when (status.phase) {
        LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering -> Farewell.Decline
        LinkPhase.Open -> Farewell.Bye
        else -> Farewell.None
    }

private inline fun LinkState.with(change: LinkStatus.() -> LinkStatus): LinkState = copy(status = status.change())

/** 시도를 접는다: 번호를 바꿔 늦은 소식을 막고, 닫을 것을 닫게 한다. */
private fun LinkState.ended(phase: LinkPhase, fail: LinkFail?, farewell: Farewell = Farewell.None): LinkStep = LinkStep(
    copy(
        gen = gen + 1,
        topic = null,
        status = status.copy(
            phase = phase, relays = 0, channelOpen = false, vaultOpen = false, vaultSending = false, confirmUntil = null, fail = fail,
        ),
    ),
    listOf(LinkEffect.End(farewell)),
)
