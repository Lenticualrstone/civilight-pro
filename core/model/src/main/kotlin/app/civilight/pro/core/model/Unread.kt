package app.civilight.pro.core.model

/** 읽지 못한 것의 종류. */
enum class UnreadKind { Block, Page, Chapter, Map }

/**
 * 프로젝트 파일에서 읽지 못한 부분 하나(「읽지 못한 부분」 화면의 한 줄). 원본은 지우지 않고 프로젝트 폴더의 `.unread/`에도 따로 둔다.
 * - [title]: 어디인지(장 제목 · 페이지 제목). 예: 「2장 · 젖은 발자국」
 * - [detail]: 무엇이 얼마나. 예: 「대사 1개 · 14번째 자리」
 * - [path]: 프로젝트 폴더 안 경로(목록의 열쇠). 화면에는 보이지 않는다.
 */
data class UnreadPart(
    val kind: UnreadKind,
    val title: String,
    val detail: String,
    val path: String,
)
