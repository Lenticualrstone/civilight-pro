package app.civilight.pro.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 앱 아이콘 한 벌. 24칸 틀에 굵기 1.7 선, 끝은 둥글게 — 시안 `design/simple-system/gen/lib.py`의 그림 그대로.
 * 기본 크기는 20(글 옆) · 22(위 막대). 색은 `Icon(tint = …)`으로.
 */
object Ic {
    private class Stroke(val d: String, val width: Float = 1.7f, val fill: Boolean = false)

    private fun icon(name: String, vararg parts: Stroke, mirror: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            for (p in parts) addPath(
                pathData = addPathNodes(p.d),
                fill = if (p.fill) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = p.width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    /** 사이드바 */
    val Menu: ImageVector by lazy { icon("Menu", Stroke("M4 7h16M4 12h16M4 17h16")) }
    /** 홈 */
    val Home: ImageVector by lazy { icon("Home", Stroke("M4.5 11.2a2 2 0 0 1 .8-1.6l5.5-4.2a2 2 0 0 1 2.4 0l5.5 4.2a2 2 0 0 1 .8 1.6V18a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2z")) }
    /** 검색 */
    val Search: ImageVector by lazy { icon("Search", Stroke("M5 11a6 6 0 1 0 12 0a6 6 0 1 0 -12 0z"), Stroke("M16 16l4 4")) }
    /** 메모 */
    val Note: ImageVector by lazy { icon("Note", Stroke("M8.5 3.5h7a3.5 3.5 0 0 1 3.5 3.5v10a3.5 3.5 0 0 1 -3.5 3.5h-7a3.5 3.5 0 0 1 -3.5 -3.5v-10a3.5 3.5 0 0 1 3.5 -3.5z"), Stroke("M9 9h6M9 13h4")) }
    /** 원고 */
    val Pen: ImageVector by lazy { icon("Pen", Stroke("M4 20l4-1L19 8l-3-3L5 16z")) }
    /** 관계도 */
    val Board: ImageVector by lazy { icon("Board", Stroke("M3.5 6a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"), Stroke("M15.5 9a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"), Stroke("M6.5 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"), Stroke("M8.3 7l7.2 1.5M16.3 11l-5.6 5.4")) }
    /** 인물 */
    val User: ImageVector by lazy { icon("User", Stroke("M8.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z"), Stroke("M5 20c1-5 13-5 14 0")) }
    /** 세력(깃발) */
    val Flag: ImageVector by lazy { icon("Flag", Stroke("M6 21V4h11l-2 4 2 4H6")) }
    /** 장소 */
    val Pin: ImageVector by lazy { icon("Pin", Stroke("M12 21c5-6 6-8 6-11a6 6 0 0 0-12 0c0 3 1 5 6 11z"), Stroke("M10 10a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z")) }
    /** 프로젝트 · 위키 */
    val Book: ImageVector by lazy { icon("Book", Stroke("M12 7c-2-1.7-5-2-7.5-1.5v12c2.5-.5 5.5-.2 7.5 1.5 2-1.7 5-2 7.5-1.5v-12C17 5 14 5.3 12 7zM12 7v12")) }
    /** 세력 */
    val Shield: ImageVector by lazy { icon("Shield", Stroke("M12 3l7 3v6c0 5-4 7-7 9-3-2-7-4-7-9V6z")) }
    /** 용어 · 목록 */
    val Lines: ImageVector by lazy { icon("Lines", Stroke("M5 6h14M5 12h14M5 18h8")) }
    /** 사건 */
    val Clock: ImageVector by lazy { icon("Clock", Stroke("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z"), Stroke("M12 8v4l3 2")) }
    /** 설정 */
    val Gear: ImageVector by lazy { icon("Gear", Stroke("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z"), Stroke("M12 4v3M12 17v3M4 12h3M17 12h3M6.5 6.5l2 2M15.5 15.5l2 2M17.5 6.5l-2 2M8.5 15.5l-2 2")) }
    /** 삭제 */
    val Trash: ImageVector by lazy { icon("Trash", Stroke("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13")) }
    /** 추가 */
    val Plus: ImageVector by lazy { icon("Plus", Stroke("M12 5v14M5 12h14")) }
    /** 펼침 */
    val Down: ImageVector by lazy { icon("Down", Stroke("M7 10l5 5 5-5")) }
    /** 다음 */
    val Right: ImageVector by lazy { icon("Right", Stroke("M10 7l5 5-5 5"), mirror = true) }
    /** 뒤로 */
    val Back: ImageVector by lazy { icon("Back", Stroke("M20 12H4.5M11 5.5L4.5 12l6.5 6.5"), mirror = true) }
    /** 닫기 */
    val Close: ImageVector by lazy { icon("Close", Stroke("M6 6l12 12M18 6L6 18")) }
    /** 전체 보기 */
    val Full: ImageVector by lazy { icon("Full", Stroke("M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7")) }
    /** 더 보기 */
    val More: ImageVector by lazy { icon("More", Stroke("M6 12h.01M12 12h.01M18 12h.01", 2.8f)) }
    /** 보내기 */
    val Send: ImageVector by lazy { icon("Send", Stroke("M12 19V5M6 11l6-6 6 6")) }
    /** 되돌리기 */
    val Undo: ImageVector by lazy { icon("Undo", Stroke("M8 5L4 9l4 4"), Stroke("M4 9h10a5 5 0 0 1 0 10h-3")) }
    /** 즐겨찾기 */
    val Star: ImageVector by lazy { icon("Star", Stroke("M12 4l2.5 5 5.5.8-4 3.9.9 5.5-4.9-2.6-4.9 2.6.9-5.5-4-3.9 5.5-.8z")) }
    /** 잠김 */
    val Lock: ImageVector by lazy { icon("Lock", Stroke("M8.5 10.5h7a3 3 0 0 1 3 3v3.5a3 3 0 0 1 -3 3h-7a3 3 0 0 1 -3 -3v-3.5a3 3 0 0 1 3 -3z"), Stroke("M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5")) }
    /** 풀림 */
    val Unlock: ImageVector by lazy { icon("Unlock", Stroke("M8.5 10.5h7a3 3 0 0 1 3 3v3.5a3 3 0 0 1 -3 3h-7a3 3 0 0 1 -3 -3v-3.5a3 3 0 0 1 3 -3z"), Stroke("M8.5 10.5V8a3.5 3.5 0 0 1 6.7-1.4")) }
    /** 링크 */
    val Link: ImageVector by lazy { icon("Link", Stroke("M10 14l4-4M9 9l-2 2a3.5 3.5 0 0 0 5 5l1-1M15 15l2-2a3.5 3.5 0 0 0-5-5l-1 1")) }
    /** 페이지 링크 */
    val Clip: ImageVector by lazy { icon("Clip", Stroke("M18 11l-6 6a4 4 0 0 1-6-6l7-7a2.7 2.7 0 0 1 4 4l-7 7a1.3 1.3 0 0 1-2-2l6-6")) }
    /** 고름 */
    val Check: ImageVector by lazy { icon("Check", Stroke("M5 12l5 5 9-10")) }
    /** 사이드 보기 */
    val Panel: ImageVector by lazy { icon("Panel", Stroke("M7 5h10a3.5 3.5 0 0 1 3.5 3.5v7a3.5 3.5 0 0 1 -3.5 3.5h-10a3.5 3.5 0 0 1 -3.5 -3.5v-7a3.5 3.5 0 0 1 3.5 -3.5z"), Stroke("M10 5v14")) }
    /** 화면에 맞추기 */
    val Fit: ImageVector by lazy { icon("Fit", Stroke("M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")) }
    /** 웹 */
    val Globe: ImageVector by lazy { icon("Globe", Stroke("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z"), Stroke("M4 12h16M12 4c5 5 5 11 0 16M12 4c-5 5-5 11 0 16")) }
    /** 밝기 */
    val Theme: ImageVector by lazy { icon("Theme", Stroke("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z"), Stroke("M12 4a8 8 0 0 1 0 16z", fill = true)) }
    /** 글자 */
    val Text: ImageVector by lazy { icon("Text", Stroke("M6 6h12M12 6v13")) }
    /** 가져오기 · 내보내기 */
    val Download: ImageVector by lazy { icon("Download", Stroke("M12 4v11M8 11l4 4 4-4M5 20h14")) }
    /** 끌기 */
    val Drag: ImageVector by lazy { icon("Drag", Stroke("M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01", 2.6f)) }
    /** 위 */
    val Up: ImageVector by lazy { icon("Up", Stroke("M6 14.5l6-6 6 6")) }
    /** 알림 */
    val Alert: ImageVector by lazy { icon("Alert", Stroke("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0z"), Stroke("M12 8v4.5M12 15.8v.200")) }
    /** 바꾸기 */
    val Swap: ImageVector by lazy { icon("Swap", Stroke("M7 8h11l-3-3M17 16H6l3 3")) }
    /** 보기 */
    val Eye: ImageVector by lazy { icon("Eye", Stroke("M3.5 12c4-7 13-7 17 0-4 7-13 7-17 0z"), Stroke("M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z")) }
    /** 복사 */
    val Copy: ImageVector by lazy { icon("Copy", Stroke("M11.5 8.5h5a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-5a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3z"), Stroke("M15.5 5.5a2 2 0 0 0-2-1.5h-7a3 3 0 0 0-3 3v7a2 2 0 0 0 1.5 2")) }
    /** 인용 */
    val Quote: ImageVector by lazy { icon("Quote", Stroke("M6 6v12M10 9h9M10 14h6")) }
    /** 이미지 */
    val Image: ImageVector by lazy { icon("Image", Stroke("M7.5 5h9a3.5 3.5 0 0 1 3.5 3.5v7a3.5 3.5 0 0 1 -3.5 3.5h-9a3.5 3.5 0 0 1 -3.5 -3.5v-7a3.5 3.5 0 0 1 3.5 -3.5z"), Stroke("M7.5 10a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z"), Stroke("M5 17l5-4 3 2 3-3 4 4")) }
    /** 콜아웃 */
    val Callout: ImageVector by lazy { icon("Callout", Stroke("M7.5 6h9a3.5 3.5 0 0 1 3.5 3.5v5a3.5 3.5 0 0 1 -3.5 3.5h-9a3.5 3.5 0 0 1 -3.5 -3.5v-5a3.5 3.5 0 0 1 3.5 -3.5z"), Stroke("M8 10v4M12 11h5M12 14h3")) }
    /** 테마 */
    val Drop: ImageVector by lazy { icon("Drop", Stroke("M12 4c4 5 6 7 6 10a6 6 0 0 1-12 0c0-3 2-5 6-10z")) }
    /** 페이지 */
    val Page: ImageVector by lazy { icon("Page", Stroke("M13 3.5H8a2.5 2.5 0 0 0-2.5 2.5v12A2.5 2.5 0 0 0 8 20.5h8a2.5 2.5 0 0 0 2.5-2.5V9z"), Stroke("M13 3.5V7a2 2 0 0 0 2 2h3.5M9 13h6M9 16.5h3.5")) }
    /** 고정 */
    val Tack: ImageVector by lazy { icon("Tack", Stroke("M9 4h6l-1 6 3 3H7l3-3zM12 13v7")) }
    /** 즐겨찾기 됨 */
    val StarOn: ImageVector by lazy { icon("StarOn", Stroke("M12 4l2.5 5 5.5.8-4 3.9.9 5.5-4.9-2.6-4.9 2.6.9-5.5-4-3.9 5.5-.8z", fill = true)) }

    /** 페이지 종류의 아이콘 열쇠(core:model CategoryIcon) → 그림. */
    fun category(key: String): ImageVector = when (key) {
        "person", "pets" -> User
        "flag" -> Flag
        "shield" -> Shield
        "pin" -> Pin
        "book" -> Book
        "event" -> Clock
        "star" -> Star
        "diamond" -> Drop
        else -> Lines
    }
}
