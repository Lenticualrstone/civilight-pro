package app.civilight.pro.weblink

import app.civilight.pro.core.link.LinkFail
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import app.civilight.pro.core.link.LinkVia

/*
 * 웹 연결 판의 글(시안 19쪽 「문구」). 연결 상태 → 단계 → 글 · 버튼. 화면을 모르는 순수한 셈이라 따로 시험한다.
 */

/** 컴퓨터에서 여는 웹 버전의 주소. */
internal const val WEB_ADDRESS = "lenticualrstone.github.io/civilight-pro"

/** 웹이 이름을 보내지 않을 때 쓰는 말. */
internal const val DEFAULT_BROWSER = "웹 브라우저"

/** 판의 단계. [Live]는 막대, [More]는 막대를 눌러 펼친 자세히. */
internal enum class LinkStage {
    Off, Address, Fetching, NoScanner, Find, Ask, Join, Failed, Live, More;

    /** 뒤 화면을 덮고 답을 기다리는 판인지(막대는 덮지 않는다). */
    val modal: Boolean get() = this != Off && this != Live
    /** 이어져 있는지. */
    val held: Boolean get() = this == Live || this == More
}

/** 연결 층이 일하기 전(스캐너까지)의 단계. */
internal sealed interface BeforeLink {
    data object Address : BeforeLink
    /** 스캐너를 처음 받는 중. */
    data object Fetching : BeforeLink
    data class NoScanner(val why: NoScannerWhy) : BeforeLink
}

/** 스캐너를 열지 못한 까닭. */
internal enum class NoScannerWhy {
    /** Google Play 서비스가 없거나 오래됨. */
    NoPlay,
    /** 스캐너를 받지 못함(인터넷 · 저장 공간). */
    NotFetched,
    /** 그 밖(카메라 등). */
    Other,
}

/** 연결 상태와 화면 쪽 표시를 한 단계로. [asking] = 「연결」을 누르고 권한 창에 답하는 중. */
internal fun stageOf(status: LinkStatus, before: BeforeLink?, more: Boolean, asking: Boolean): LinkStage = when {
    status.channelOpen -> if (more) LinkStage.More else LinkStage.Live
    before == BeforeLink.Address -> LinkStage.Address
    before == BeforeLink.Fetching -> LinkStage.Fetching
    before is BeforeLink.NoScanner -> LinkStage.NoScanner
    else -> when (status.phase) {
        LinkPhase.Relay, LinkPhase.Knocking -> LinkStage.Find
        LinkPhase.Confirming -> if (asking) LinkStage.Join else LinkStage.Ask
        LinkPhase.Answering, LinkPhase.Open -> LinkStage.Join
        LinkPhase.Failed -> LinkStage.Failed
        // 끊김은 판이 아니라 알림으로 말한다.
        LinkPhase.Lost, LinkPhase.Idle -> LinkStage.Off
    }
}

/** 판 하나의 글. [ready] = 오른쪽 버튼을 누를 수 있음. */
internal data class LinkWords(val title: String, val who: String, val note: String, val left: String, val right: String, val ready: Boolean)

/**
 * 단계의 글. [browser]는 웹이 보낸 이름 그대로, [first]는 「연결」을 누르면 「주변 기기」 권한 창이 뜨는지, [kept]는 기억한 컴퓨터로 잇는 중인지.
 */
internal fun wordsOf(stage: LinkStage, browser: String? = null, first: Boolean = false, fail: LinkFail? = null, noScanner: NoScannerWhy? = null, kept: Boolean = false): LinkWords = when (stage) {
    LinkStage.Off, LinkStage.Address ->
        LinkWords("컴퓨터에서 웹 버전 열기", WEB_ADDRESS, "열린 화면의 QR을 스캔하면 연결 · 글은 이 기기에만 저장", "주소 보내기", "QR 스캔", true)
    LinkStage.Fetching ->
        LinkWords("QR 스캐너를 받는 중", "처음 한 번", "다 받으면 바로 열림 · 그동안 컴퓨터에서 웹 버전 열기", "취소", "QR 스캔", false)
    LinkStage.NoScanner -> LinkWords("QR 스캐너를 열지 못함", WEB_ADDRESS, noScannerNote(noScanner ?: NoScannerWhy.Other), "주소 보내기", "다시 시도", true)
    LinkStage.Find ->
        // 스캔 없이 찾는 중이라, 웹이 닫혀 있거나 다른 컴퓨터면 기다리지 않고 바로 스캔할 수 있게 한다.
        if (kept) LinkWords("브라우저를 찾는 중", browserName(browser), "컴퓨터에 웹 버전이 열려 있으면 바로 연결 · 다른 컴퓨터는 QR 스캔", "취소", "QR 스캔", true)
        else LinkWords("브라우저를 찾는 중", "방금 스캔한 QR", "최대 30초 · 컴퓨터의 웹 버전은 열어 둔 채로", "취소", "연결", false)
    LinkStage.Ask -> LinkWords(
        "이 브라우저와 연결", browserName(browser),
        if (first) "다음 창에서 「주변 기기」를 허용하면 같은 와이파이로 연결 · 직접 띄운 QR이 아니면 취소"
        else "연결하는 동안 여기서는 읽기 전용 · 직접 띄운 QR이 아니면 취소",
        "취소", "연결", true,
    )
    LinkStage.Join -> LinkWords("연결하는 중", browserName(browser), "같은 와이파이부터 · 안 되면 모바일 데이터", "취소", "연결", false)
    LinkStage.Failed ->
        if (kept && fail == LinkFail.NotFound) LinkWords("브라우저를 찾지 못함", browserName(browser), "컴퓨터에 웹 버전이 열려 있는지 확인 · 화면의 QR을 스캔해도 연결", "닫기", "QR 스캔", true)
        else failWords(fail ?: LinkFail.ConnectFailed)
    LinkStage.Live, LinkStage.More -> LinkWords("웹에서 편집 중", "${browserName(browser)} · 여기서는 읽기 전용", "", "닫기", "연결 끊기", true)
}

/**
 * 배포된 웹 버전이 휴대폰을 기억할 줄 아는지. 옛 웹은 이 말을 모르고 지나쳐, 스위치를 켜도 아무 일이 없다.
 * 그 웹을 새 판으로 배포하면 true로 바꾼다(다른 곳은 고칠 것이 없다).
 */
internal const val WEB_KEEPS = false
/** 확인 판의 스위치. 공용 컴퓨터에서 켜지 않게 까닭을 함께 적는다. */
internal const val KEEP = "이 컴퓨터 기억"
internal const val KEEP_NOTE = "다음부터 스캔 없음 · 30일 안 쓰면 지워짐"

/** 실패마다 까닭 한 줄과 할 일 하나. */
private fun failWords(why: LinkFail): LinkWords = when (why) {
    LinkFail.OtherQr -> LinkWords("Civilight의 QR이 아님", "방금 스캔한 QR", "컴퓨터에서 연 웹 버전의 QR을 스캔하면 연결", "닫기", "다시 스캔", true)
    LinkFail.NoInternet -> LinkWords("인터넷 연결 없음", "이 기기의 와이파이나 모바일 데이터 필요", "인터넷에 연결한 뒤 다시 시도", "닫기", "다시 시도", true)
    LinkFail.NotFound -> LinkWords("브라우저를 찾지 못함", "컴퓨터의 QR이 바뀌었을 수 있음", "QR은 5분마다 새로 바뀜 · 컴퓨터 화면의 새 QR로 다시", "닫기", "다시 스캔", true)
    LinkFail.ConfirmTimeout -> LinkWords("확인 시간이 지남", "컴퓨터에 새 QR 표시", "컴퓨터 화면의 새 QR을 스캔하면 다시 연결", "닫기", "다시 스캔", true)
    LinkFail.ConnectFailed, LinkFail.Lost -> LinkWords("연결하지 못함", "같은 와이파이인지 확인", "두 기기를 같은 와이파이에 연결한 뒤 컴퓨터 화면의 새 QR로 다시", "닫기", "다시 스캔", true)
    LinkFail.Declined -> LinkWords("컴퓨터에서 연결을 취소함", "컴퓨터에 새 QR 표시", "컴퓨터 화면의 새 QR을 스캔하면 다시 연결", "닫기", "다시 스캔", true)
}

private fun noScannerNote(why: NoScannerWhy): String = when (why) {
    NoScannerWhy.NoPlay -> "이 기기의 Google Play 서비스가 없거나 오래됨 · 업데이트한 뒤 다시 시도"
    NoScannerWhy.NotFetched -> "스캐너를 받지 못함 · 인터넷과 저장 공간을 확인한 뒤 다시 시도"
    NoScannerWhy.Other -> "카메라를 다른 앱이 쓰는 중일 수 있음 · 다른 앱을 닫은 뒤 다시 시도"
}

private val BrowserWords = mapOf(
    "chrome" to "크롬", "safari" to "사파리", "firefox" to "파이어폭스", "edge" to "엣지", "whale" to "웨일", "samsung internet" to "삼성 인터넷", "opera" to "오페라",
    "macos" to "맥", "windows" to "윈도우", "linux" to "리눅스", "android" to "안드로이드", "ios" to "아이폰", "ipados" to "아이패드", "chromeos" to "크롬북",
)

/** 웹이 보낸 이름을 읽기 쉽게: 「Chrome · macOS」 → 「크롬 · 맥」. 모르는 말은 그대로, 보이지 않는 글자와 긴 글은 자른다. */
internal fun browserName(raw: String?): String {
    // 상대가 보낸 글이다. 줄바꿈이나 글 방향을 바꾸는 글자로 판의 다른 글을 흉내 내지 못하게 한다.
    val clean = raw.orEmpty().filter { it == ' ' || (!it.isISOControl() && it.category !in Hidden) }.trim()
    val parts = clean.split('·').map { it.trim() }.filter { it.isNotEmpty() }.map { BrowserWords[it.lowercase()] ?: it }
    return parts.joinToString(" · ").take(40).ifBlank { DEFAULT_BROWSER }
}

private val Hidden = setOf(CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR, CharCategory.PRIVATE_USE, CharCategory.SPACE_SEPARATOR)

/** 자세히의 「연결 방법」. [nearby] = 「주변 기기」 권한이 있거나 필요 없는 기기. [savedAt] = 웹의 글을 마지막으로 받은 때(「오늘 14:20」). */
internal fun wayText(via: LinkVia?, nearby: Boolean, savedAt: String = ""): String {
    val way = when (via) {
        LinkVia.SameWifi -> "같은 와이파이"
        LinkVia.MobileData -> "모바일 데이터"
        // 와이파이에 있어도 공유기 바깥을 돌아 이어진 것.
        LinkVia.Internet -> "인터넷으로 연결"
        null -> "확인하는 중"
    }
    return when {
        needsNearby(via, nearby) -> "$way · 「주변 기기」 권한 없음"
        savedAt.isNotEmpty() -> "$way · $savedAt 받음"
        else -> way
    }
}

/** 권한을 켜면 같은 와이파이로 바뀔 수 있는지 — 그때만 「켜기」를 보인다. */
internal fun needsNearby(via: LinkVia?, nearby: Boolean): Boolean = !nearby && (via == LinkVia.MobileData || via == LinkVia.Internet)

/** 다시 이을 때 웹이 보낸 숨긴 프로젝트의 글을 따로 받아 두었다. [hidden] = 「숨긴 프로젝트」를 부르는 말. */
internal fun heldNote(hidden: String): String = "$hidden · 웹에서 온 글 보관 중 · 웹에서 열면 추가됨"

/** 자세히의 「숨긴 프로젝트」: 설명과, 누를 수 있으면 버튼의 글. */
internal data class VaultWords(val desc: String, val action: String?, val busy: Boolean = false)

internal fun vaultWords(any: Boolean, open: Boolean, sending: Boolean): VaultWords = when {
    open -> VaultWords("웹에서 보임", "잠그기")
    sending -> VaultWords("웹으로 보내는 중", "잠그기", busy = true)
    !any -> VaultWords("없음", null)
    else -> VaultWords("웹에서 안 보임", "웹에서 열기")
}
