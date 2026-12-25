package app.civilight.pro.core.link

/**
 * 연결 단계. 화면의 판과 이렇게 맞는다: [Relay] · [Knocking] = 찾는 중, [Confirming] = 확인, [Answering] = 연결하는 중,
 * [Open] = 편집 중, [Lost] · [Failed] = 까닭([LinkStatus.fail])과 할 일 하나.
 */
enum class LinkPhase {
    /** 아직 아무것도 안 함 · 사용자가 취소하거나 끊음. */
    Idle,
    /** 공개 중계에 붙는 중. */
    Relay,
    /** 방에 들어와 2초마다 join을 보내며 웹의 offer를 기다리는 중. */
    Knocking,
    /**
     * offer를 받아 웹 이름(`browser`)을 알았고, 휴대폰 사용자가 「이 브라우저와 연결」에 답하기를 기다리는 중
     * (확정 시안 2026-12-12 결정 2). 그동안 answer(후보 모으기)는 미리 만들어 둔다. [LinkStatus.confirmUntil]까지.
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

/** 실패하거나 끊긴 까닭. 화면 글은 앱이 만든다(개발자용 설명은 [PhoneLink.log]에만). */
enum class LinkFail {
    /** Civilight 연결 QR이 아님. */
    OtherQr,
    /** 휴대폰에 쓸 수 있는 인터넷이 없음. */
    NoInternet,
    /** 인터넷은 있는데 30초 동안 웹의 답이 없음(QR이 바뀌었거나 웹을 닫음). 기억한 컴퓨터([LinkStatus.kept])면 웹이 열려 있지 않거나 그쪽에서 지움 → 스캔. */
    NotFound,
    /** 확인을 기다리는 시간이 지남. 웹은 새 QR을 띄운다. */
    ConfirmTimeout,
    /** 웹은 찾았지만 채널이 열리지 않음 · 인터넷은 있는데 공개 중계에 닿지 않음. */
    ConnectFailed,
    /** 웹이 거절함. 지금 규약에는 웹이 거절을 알리는 쪽지가 없어 아직 나오지 않는다(휴대폰에서 취소하면 까닭 없이 Idle). */
    Declined,
    /** 편집 중에 끊김. */
    Lost,
}

/** 이어진 방법. */
enum class LinkVia {
    /** 같은 와이파이 안에서 바로. */
    SameWifi,
    /** 휴대폰의 모바일 데이터로. */
    MobileData,
    /** 와이파이지만 공유기 바깥(인터넷)을 돌아서. */
    Internet,
}

/** 화면에 보일 연결 상태(한 장). 시간은 모두 밀리초. */
data class LinkStatus(
    val phase: LinkPhase = LinkPhase.Idle,
    /** 붙은 공개 중계 수(0–2). */
    val relays: Int = 0,
    val channelOpen: Boolean = false,
    /** 시작부터 채널이 열리기까지. */
    val openAfterMs: Long? = null,
    /** 개발 화면용: 고른 경로의 후보 종류 「내 쪽 ↔ 웹 쪽」(host = 같은 망 직접 · srflx = 공유기 넘어 · relay = TURN). 화면에는 [via]. */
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
    /** 다시 이을 때 웹이 보낸 숨긴 프로젝트의 글 가운데 아직 제자리에 넣지 않은 수. 「웹에서 열기」 하면 넣는다. */
    val held: Int = 0,
    /** 웹이 offer에 붙여 보낸 자기 이름(예: 「Chrome · macOS」). 보내지 않으면 null. 기억한 컴퓨터로 이을 때는 찾는 중에도 그 이름. */
    val browser: String? = null,
    /** 기억한 컴퓨터([KeptBrowser.id])로 잇는 중이거나, 이번 연결에서 기억한 것. 실패 · 끊김 뒤에도 남는다. */
    val kept: String? = null,
    /** 기밀 서고를 웹에도 열어 두었는지(`vaultOpen` … `vaultEnd`를 다 보낸 뒤 true, `vaultClose` · 끊김에 false). */
    val vaultOpen: Boolean = false,
    /** 기밀 서고를 여는 중(파일을 보내는 중). */
    val vaultSending: Boolean = false,
    /** [LinkPhase.Failed] · [LinkPhase.Lost]의 까닭. 다른 단계에서는 늘 null. */
    val fail: LinkFail? = null,
    /** 이어진 방법. 경로가 정해지기 전이면 null, 편집 중에 바뀔 수 있다. */
    val via: LinkVia? = null,
    /** 확인을 기다리는 끝 시각(1970년부터 밀리초). [LinkPhase.Confirming]일 때만. */
    val confirmUntil: Long? = null,
)

/**
 * 이어진 방법: 고른 내 후보의 종류([localType])와 그 망([adapter], WebRTC `AdapterType` 이름).
 * 내 쪽 host면 공유기를 넘지 않은 것(확정 시안 2026-12-12 결정 2)이지만, 모바일 데이터(IPv6) · VPN도 host일 수 있어 망을 먼저 본다.
 */
internal fun linkVia(localType: String, adapter: String): LinkVia = when {
    adapter.startsWith("CELLULAR") -> LinkVia.MobileData
    localType == "host" && adapter != "VPN" -> LinkVia.SameWifi
    else -> LinkVia.Internet
}
