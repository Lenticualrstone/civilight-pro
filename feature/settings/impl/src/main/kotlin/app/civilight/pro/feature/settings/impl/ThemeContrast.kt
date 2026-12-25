package app.civilight.pro.feature.settings.impl

import androidx.compose.ui.graphics.Color
import app.civilight.pro.core.designsystem.contrast
import app.civilight.pro.core.model.ColorRoles
import app.civilight.pro.core.model.ThemeTokens
import kotlin.math.floor

/** 바탕과 글자색의 대비가 권장보다 낮은 곳. 색은 테마 파일에 적힌 그대로. */
internal class DimText(val name: String, val ink: Color, val paper: Color, val ratio: Float) {
    /** 「2.3」. 4.49를 4.5로 올려 적지 않는다. */
    val shown: String get() = (floor(ratio * 10).toInt()).let { "${it / 10}.${it % 10}" }
}

internal const val MIN_CONTRAST = 4.5f

private val Texts: List<Pair<String, (ColorRoles) -> Long>> = listOf(
    "본문" to { it.onSurface }, "보조 글자" to { it.onSurfaceVariant }, "페이지 링크" to { it.link }, "강조" to { it.accent }, "즐겨찾기 별" to { it.tertiary },
)

/** 흐린 글자. 밝게 · 어둡게를 모두 재고, 한 이름은 더 흐린 쪽 하나로 적는다. 종이는 화면의 바닥과 같다(밝게 surface · 어둡게 background). */
internal fun dimTexts(t: ThemeTokens): List<DimText> = Texts.mapNotNull { (name, pick) ->
    listOf(t.light to t.light.surface, t.dark to t.dark.background)
        .map { (roles, paper) -> DimText(name, argb(pick(roles)), argb(paper), contrast(argb(pick(roles)), argb(paper))) }
        .minBy { it.ratio }.takeIf { it.ratio < MIN_CONTRAST }
}

/** 테마 줄의 색 셋: 먹 · 강조 · 셋째. 같은 색이면 다음 것을 쓴다. */
internal fun dots(t: ThemeTokens): List<Color> = t.light.run { listOf(secondary, accent, tertiary, outlineVariant, onSurfaceVariant) }.distinct().take(3).map(::argb)

private fun argb(v: Long) = Color(v.toInt())
