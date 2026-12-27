package app.civilight.pro.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.model.CategoryIcon

/** 프로필 · 커버에 쓰는 아이콘: 페이지 종류의 아이콘과 이야기에 자주 나오는 몇 개. 앱 아이콘과 같은 틀(24칸, 굵기 1.7, 둥근 끝). */
object PortraitIcons {
    private class Art(val name: String, val image: ImageVector)

    private fun line(name: String, vararg paths: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in paths) addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

    /** 파일에 적힌 열쇠 → 그림. 열쇠는 바꾸지 않는다. */
    private val art: Map<String, Art> by lazy {
        mapOf(
            CategoryIcon.Person to Art("사람", Ic.User),
            CategoryIcon.Flag to Art("깃발", Ic.Flag),
            CategoryIcon.Shield to Art("방패", Ic.Shield),
            CategoryIcon.Pin to Art("장소", Ic.Pin),
            CategoryIcon.Book to Art("책", Ic.Book),
            CategoryIcon.Generic to Art("글줄", Ic.Lines),
            "star" to Art("별", Ic.Star),
            CategoryIcon.Event to Art("시계", Ic.Clock),
            "pets" to Art("발자국", line("Paw", "M4.6 11.5a1.6 1.9 0 1 0 3.2 0a1.6 1.9 0 1 0 -3.2 0z", "M8.1 7.3a1.6 2 0 1 0 3.2 0a1.6 2 0 1 0 -3.2 0z", "M12.7 7.3a1.6 2 0 1 0 3.2 0a1.6 2 0 1 0 -3.2 0z", "M16.2 11.5a1.6 1.9 0 1 0 3.2 0a1.6 1.9 0 1 0 -3.2 0z", "M12 12.5c-2.3 0-4.5 2.4-4.5 4.6 0 1.7 1.4 2.4 2.7 2.1 1.2-.3 2.4-.3 3.6 0 1.3.3 2.7-.4 2.7-2.1 0-2.2-2.2-4.6-4.5-4.6z")),
            "diamond" to Art("보석", line("Gem", "M8 5h8l4.5 5L12 20 3.5 10z", "M3.5 10h17M12 5L8.8 10 12 20l3.2-10z")),
            "castle" to Art("성", line("Castle", "M5 20V7h2.8v2.5h2.8V7h2.8v2.5h2.8V7H19v13z", "M10 20v-3.5a2 2 0 0 1 4 0V20")),
            "forest" to Art("숲", line("Tree", "M12 3.5L7 10h2.5L5.5 16h13l-4-6H17zM12 16v4.5")),
            "anchor" to Art("닻", line("Anchor", "M9.8 6a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z", "M12 8.2V20M8.5 11.5h7M5 13.5c.3 4 3.2 6.5 7 6.5s6.7-2.5 7-6.5")),
            "sun" to Art("해", line("Sun", "M8.3 12a3.7 3.7 0 1 0 7.4 0a3.7 3.7 0 1 0 -7.4 0z", "M12 3.5v1.8M12 18.7v1.8M3.5 12h1.8M18.7 12h1.8M6 6l1.3 1.3M16.7 16.7L18 18M18 6l-1.3 1.3M7.3 16.7L6 18")),
            "moon" to Art("달", line("Moon", "M19.5 14.3A8 8 0 1 1 9.7 4.5a6.3 6.3 0 0 0 9.8 9.8z")),
            "flame" to Art("불꽃", line("Flame", "M12.3 3.5c.4 3.5 5.2 5.5 5.2 10.5a5.5 5.5 0 0 1-11 0c0-2.2 1-3.7 2.3-4.9.3 1.5 1 2.3 1.9 2.7-.4-3.3.2-6.3 1.6-8.3z")),
            "music" to Art("음표", line("Note", "M9 17.5V6.5l9.5-2.5v11", "M4.6 17.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z", "M14.1 15a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z")),
            "key" to Art("열쇠", line("Key", "M4.5 15.5a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z", "M11.4 12.6L19 5M15.5 8.5l3 3")),
        )
    }

    val All: List<String> get() = art.keys.toList()

    fun vector(key: String): ImageVector = art[key]?.image ?: Ic.category(key)

    /** 읽어 주기에 쓰는 이름. */
    fun label(key: String): String = art[key]?.name ?: key
}
