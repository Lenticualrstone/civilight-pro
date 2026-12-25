package app.civilight.pro.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import app.civilight.pro.core.format.ChapterName
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.model.VoiceTone
import app.civilight.pro.core.navigation.Destination

/**
 * 화면의 이름 한 곳(설정 › 용어). 이름은 [terminology]에 따라 셋: 기본 · 탐정 · 탐정 전체.
 * 하는 일의 말(검색 · 삭제 · 복원 · 이어 쓰기)은 셋 다 같다. 저장된 글과 파일은 바뀌지 않는다 — 여기 이름은 화면에만.
 * 화면 글은 짧은 명사형으로 쓰고, 조사는 [iGa] · [eulReul] · [eunNeun] · [gwaWa] · [ro]로 붙인다.
 */
@Immutable
class AppCopy(val terminology: Terminology = Terminology.Standard) {
    /** 옛 화면이 부르는 모양(말투는 0.6에서 없어짐). */
    constructor(terminology: Terminology, @Suppress("UNUSED_PARAMETER") tone: VoiceTone) : this(terminology)

    private val std = terminology == Terminology.Standard
    private val full = terminology == Terminology.DetectiveFull

    // ── 자리 ──
    val project = if (full) "사건부" else "프로젝트"
    val manuscript = if (full) "사건 기록" else "원고"
    val wiki = if (full) "자료실" else "위키"
    val nodes = if (std) "관계도" else "추리 보드"
    val notes = if (std) "메모" else "조사 수첩"
    /** 메모 한 장. */
    val memo = if (std) "메모" else "단서"
    /** 메모 안의 관계도. */
    val noteMap = if (std) "메모 관계도" else "단서 보드"
    val timeline = if (std) "타임라인" else "사건 연표"
    val hiddenProject = "숨긴 $project"

    // ── 하는 일 ──
    val hide = "숨기기"
    val unhide = "숨김 해제"
    val favorites = "즐겨찾기"
    val archive = "보관"
    val archived = "보관함"

    // ── 옛 화면이 쓰는 말(새 화면으로 다 옮기면 지운다) ──
    fun say(assistant: String, @Suppress("UNUSED_PARAMETER") monologue: String): String = assistant
    val library = "모든 $project"
    val home = "홈"
    val hidden = hiddenProject
    val favoriteAdd = "즐겨찾기 추가"
    val favoriteRemove = "즐겨찾기 해제"
    val time = "때"
    val timeUnknown = "때 모름"
    val timeText = "보이는 글"
    val parentEvent = "상위 사건"
    val noParentEvent = "없음"
    val subEvents = "하위 사건"
    val relatedEvents = "관련 사건"
    val calloutNote = "메모"
    val calloutWarn = "주의"
    val calloutOpen = "미정"

    fun label(d: Destination): String = when (d) {
        Destination.Overview -> "홈"
        Destination.Manuscript -> manuscript
        Destination.Nodes -> nodes
        Destination.Wiki -> wiki
        Destination.Favorites -> favorites
    }

    val terminologyName = nameOf(terminology)
    val toneName = ""

    companion object {
        fun nameOf(t: Terminology): String = when (t) {
            Terminology.Standard -> "기본"
            Terminology.Detective -> "탐정"
            Terminology.DetectiveFull -> "탐정 전체"
        }
    }
}

/** 장의 제목에서 번호를 뺀 이름([ChapterName.bare]). 번호는 보이는 차례에서 나온다. */
fun chapterName(title: String): String = ChapterName.bare(title)

/** 장의 이름: 「1장 · 첫 번째 등」([ChapterName.label]). [index]는 0부터. */
fun chapterLabel(index: Int, title: String): String = ChapterName.label(index, title)

val LocalAppCopy = staticCompositionLocalOf { AppCopy() }

// ─────────────────────────── 조사 ───────────────────────────
/** 마지막 글자의 받침 번호(0 = 없음, 8 = ㄹ). 숫자는 읽는 소리대로, 영어 등 나머지는 받침 없음 쪽. */
private fun jong(word: String): Int {
    val c = word.trimEnd('」', ')', '"', '\'', ' ').lastOrNull() ?: return 0
    return when (c) {
        in '가'..'힣' -> (c.code - 0xAC00) % 28
        '0', '3', '6' -> 1
        '1', '7', '8' -> 8
        else -> 0
    }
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
