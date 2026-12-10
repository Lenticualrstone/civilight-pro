package app.civilight.pro.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.model.VoiceTone
import app.civilight.pro.core.navigation.Destination

/**
 * 화면 글자 한 곳(설정 › 용어 · 말투, 시안 18 · notes/terminology-proposal.md).
 * - 이름(명사)은 [terminology]에 따라: 표준 · 탐정 · 탐정 몰입. 조작어(검색 · 삭제 · 편집 · 키보드 · 취소)는 셋 다 같다.
 * - 안내 문장은 [tone]에 따라 [say]로 두 벌 중 하나: 조수체(~해요) · 탐정 독백체(~할까? · ~해 보자, 담백하게).
 * - 저장 값(분류 이름 「사건」, 조사 노트 폴더 이름, 「제목 없는 메모」 등)은 바꾸지 않는다 — 여기 이름은 화면에만.
 * 조사는 [iGa] · [eulReul] · [eunNeun] · [gwaWa] · [ro]로 붙인다(이름이 바뀌면 받침도 바뀐다).
 */
@Immutable
class AppCopy(val terminology: Terminology = Terminology.Detective, val tone: VoiceTone = VoiceTone.Assistant) {
    private val std = terminology == Terminology.Standard
    private val full = terminology == Terminology.DetectiveFull

    /** 말투에 따라 한 문장을 고른다. 버튼 · 메뉴 이름에는 쓰지 않는다(둘 다 같은 이름). */
    fun say(assistant: String, monologue: String): String = if (tone == VoiceTone.Monologue) monologue else assistant

    // ── 공간 · 기록 ──
    val project = if (full) "사건부" else "프로젝트"
    val manuscript = if (full) "사건 기록" else "원고"
    val wiki = if (full) "자료실" else "위키"
    val library = "서재"
    val nodes = if (std) "노드" else "추리 보드"
    val notes = if (std) "조사 노트" else "조사 수첩"
    /** 조사 노트 안의 노드 캔버스. */
    val noteMap = if (std) "노드 노트" else "단서 보드"
    /** 조사 노트의 메모 한 장(저장 분류 이름은 그대로 「메모」). */
    val memo = if (std) "메모" else "단서"

    /** 앱 첫 화면(모래시계 무대) 이름. 표준 「홈」 · 탐정 · 탐정 몰입 「사무소」(사용자 결정 2026-12-09). */
    val home = if (std) "홈" else "사무소"

    // ── 가리기(숨기기) ──
    /** 서재 패널의 자리 이름. */
    val hidden = if (std) "숨긴 항목" else "기밀 서고"
    val hide = if (std) "숨기기" else "기밀로 숨기기"
    val unhide = if (std) "숨김 해제" else "기밀 해제"
    val hiddenProject = when { std -> "숨긴 프로젝트"; full -> "기밀 사건부"; else -> "기밀 프로젝트" }

    // ── 즐겨찾기 · 보관 ──
    val favorites = if (full) "핵심 표시" else "즐겨찾기"
    val favoriteAdd = if (full) "핵심으로 지정" else "즐겨찾기에 추가"
    val favoriteRemove = if (full) "핵심 표시 해제" else "즐겨찾기 해제"
    /** 보관(되돌릴 수 있게 치워 두기). 「${archive}했어요」 · 「${archive}한 문서」처럼 쓴다. */
    val archive = if (full) "종결" else "보관"

    // ── 사건 · 연표 ──
    val time = if (std) "시기" else "시점"
    val timeUnknown = if (std) "시기 미상" else "시점 불명"
    val timeText = "표시 텍스트"
    val parentEvent = "상위 사건"
    val noParentEvent = if (std) "없음 (독립 사건)" else "없음 (단독 사건)"
    val subEvents = "하위 사건"
    val relatedEvents = if (std) "관련 사건" else "연루된 사건"
    val timeline = if (std) "연표" else "사건 연표"

    // ── 콜아웃(저장 키 note · warn · open은 그대로) ──
    val calloutNote = if (std) "메모" else "비망록"
    val calloutWarn = "주의"
    val calloutOpen = if (std) "미정" else "미확인"

    /** 프로젝트 패널 목적지 이름(core:navigation [Destination.label]은 표준 이름 그대로 둔다). */
    fun label(d: Destination): String = when (d) {
        Destination.Overview -> "개요"
        Destination.Manuscript -> manuscript
        Destination.Nodes -> nodes
        Destination.Wiki -> wiki
        Destination.Favorites -> favorites
    }

    // ── 설정 화면 ──
    val terminologyName = when (terminology) {
        Terminology.Standard -> "표준"
        Terminology.Detective -> "탐정"
        Terminology.DetectiveFull -> "탐정 몰입"
    }
    val toneName = if (tone == VoiceTone.Monologue) "탐정 독백체" else "조수체"
}

/** 루트에서 설정 값으로 공급한다. 미리보기 · 시험에서는 처음 값(탐정 · 조수체). */
val LocalAppCopy = staticCompositionLocalOf { AppCopy() }

// ─────────────────────────── 조사 ───────────────────────────
/** 마지막 글자의 받침 번호(0 = 없음, 8 = ㄹ). 한글이 아니면 0으로 본다(숫자 · 영어 뒤는 받침 없음 쪽). */
private fun jong(word: String): Int {
    val c = word.trimEnd('」', ')', '"', '\'', ' ').lastOrNull() ?: return 0
    return if (c in '가'..'힣') (c.code - 0xAC00) % 28 else 0
}

fun String.iGa(): String = this + if (jong(this) != 0) "이" else "가"
fun String.eulReul(): String = this + if (jong(this) != 0) "을" else "를"
fun String.eunNeun(): String = this + if (jong(this) != 0) "은" else "는"
fun String.gwaWa(): String = this + if (jong(this) != 0) "과" else "와"
/** 「(으)로」: 받침 없음 · ㄹ받침이면 「로」. */
fun String.ro(): String = this + jong(this).let { if (it == 0 || it == 8) "로" else "으로" }

/** 「이에요/예요」: 「빈 ${'$'}{copy.nodes.ieyo()}」 → 빈 추리 보드예요 · 빈 노드예요. */
fun String.ieyo(): String = this + if (jong(this) != 0) "이에요" else "예요"
/** 독백체 서술 「이다/다」: 「${'$'}{copy.notes.ida()}」 → 조사 수첩이다. */
fun String.ida(): String = this + if (jong(this) != 0) "이다" else "다"
/** 「이나/나」 · 「이라/라」 같은 다른 조사가 필요하면 여기 더한다(기능 모듈에서 글자로 붙이지 않는다). */
fun String.ina(): String = this + if (jong(this) != 0) "이나" else "나"
