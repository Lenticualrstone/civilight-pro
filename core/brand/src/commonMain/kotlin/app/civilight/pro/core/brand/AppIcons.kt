package app.civilight.pro.core.brand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.unit.dp

/**
 * 앱 아이콘 후보 8개. [id]는 매니페스트 activity-alias 이름 `app.civilight.pro.Icon_<aliasSuffix>`와 짝.
 * 첫 칸 = 기본 아이콘 「한 색 펜촉 불꽃」.
 */
data class AppIcon(val id: String, val label: String, val aliasSuffix: String)

object AppIcons {
    const val DEFAULT_ID = "nib-flame-mono"

    /** 순서 = 시안의 추린 후보(SHORTLIST) 순서 = 설정 격자 순서. 리소스 이름은 `ic_<id의 - 를 _ 로>`. */
    val All: List<AppIcon> = listOf(
        AppIcon(DEFAULT_ID, "한 색 펜촉 불꽃", "NibFlameMono"),
        AppIcon("nib", "불꽃 펜촉", "Nib"),
        AppIcon("nib-flame", "펜촉 불꽃", "NibFlame"),
        AppIcon("book", "책에서 오르는 불", "Book"),
        AppIcon("flame2", "두 색 불꽃", "Flame2"),
        AppIcon("flame-ink", "검정 배경 한 색 불꽃", "FlameInk"),
        AppIcon("nib-ink", "검정 배경 불꽃 펜촉", "NibInk"),
        AppIcon("book-ink", "검정 배경 책 불꽃", "BookInk"),
    )
    fun byId(id: String) = All.firstOrNull { it.id == id } ?: All.first()
    fun aliasName(icon: AppIcon) = "app.civilight.pro.Icon_${icon.aliasSuffix}"
}

/**
 * 아이콘 그림(설정 격자용). 바탕색 + 런처 전경 벡터를 원 마스크 하나로 보여 준다(앱마다 한 모양 — research/app-icon-picker.md).
 * 적응형 아이콘의 보이는 부분(108dp 중 가운데 72dp)을 칸에 맞춰 키운다. 장식용이라 읽기 이름은 부르는 쪽(설정)이 붙인다.
 */
@Composable
fun AppIconImage(id: String, modifier: Modifier = Modifier) {
    val glyph = glyphOf(id)
    val fg = painterResource(glyph.fg)
    Canvas(modifier.defaultMinSize(48.dp, 48.dp).clip(CircleShape)) {
        drawRect(glyph.bg)
        val side = size.minDimension * 108f / 72f
        translate((size.width - side) / 2f, (size.height - side) / 2f) {
            with(fg) { draw(Size(side, side)) }
        }
    }
}

/**
 * 시작 장면 「먹 한 방울」(1.6초 + 퇴장 0.25초, 강제 재생, 반복 없음). 끝나면 [onFinished]를 한 번 부른다.
 * 동작 줄이기면 장면 없이 바로 [onFinished]. 바탕은 MaterialTheme 바탕색(시스템 스플래시 바탕과 같음).
 */
@Composable
fun InkDropSplash(iconId: String, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    InkDropScene(iconId, onFinished, modifier)
}
