package app.civilight.pro.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import app.civilight.pro.core.format.ChapterName
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.navigation.Destination

/**
 * 화면의 이름 한 곳(설정 › 용어). 이름은 [terminology]에 따라 셋: 기본 · 탐정 · 탐정 전체.
 * 하는 일의 말(검색 · 삭제 · 복원 · 이어 쓰기)은 셋 다 같다. 저장된 글과 파일은 바뀌지 않는다 — 여기 이름은 화면에만.
 * 화면 글은 짧은 명사형으로 쓰고, 조사는 [iGa] · [eulReul] · [gwaWa] · [ro]로 붙인다.
 */
@Immutable
class AppCopy(val terminology: Terminology = Terminology.Standard) {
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
    /** 보관함에 넣기와 되돌리기. 되돌리기는 어디서나 확인 창을 거친다. */
    val toArchive = "${archived}으로 이동"
    val restore = "복원"
    val pin = "상단에 고정"
    val unpin = "상단 고정 해제"

    val library = "모든 $project"
    val home = "홈"
    val favoriteAdd = "즐겨찾기 추가"
    val favoriteRemove = "즐겨찾기 해제"
    val time = "때"
    val timeUnknown = "때 모름"
    val parentEvent = "상위 사건"
    val subEvents = "하위 사건"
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
fun String.gwaWa(): String = this + if (jong(this) != 0) "과" else "와"
/** 「(으)로」: 받침 없음 · ㄹ받침이면 「로」. */
fun String.ro(): String = this + jong(this).let { if (it == 0 || it == 8) "로" else "으로" }

