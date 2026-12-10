package app.civilight.pro.core.effects.hourglass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * 모래시계 색 네 칸(프로젝트 설정 › 표지 › 모래시계 색).
 * - [clock] 시계(금속: 육각 테 · 위아래 판)
 * - [glass] 유리(몸 흡수색 · 가장자리 빛)
 * - [liquid] 액체(흐르는 모래 · 액체)
 * - [light] 광원(빛줄기 · 고리 · 번짐)
 */
@Immutable
data class HourglassColors(val clock: Color, val glass: Color, val liquid: Color, val light: Color) {
    companion object {
        /** 프로젝트 색이 없을 때 — 중립 은 바탕에 청백 빛(원본 처음 값에 가까움). */
        val Default = HourglassColors(Color(0xFFB8BCC6), Color(0xFFC9D3E6), Color(0xFFA8C6F0), Color(0xFF8FB2F2))
    }
}

/** 넘기는 동안 앞뒤 프로젝트 색을 섞는다(실수 위치의 소수 부분 [t]). */
fun lerp(a: HourglassColors, b: HourglassColors, t: Float): HourglassColors {
    val f = t.coerceIn(0f, 1f)
    return HourglassColors(lerp(a.clock, b.clock, f), lerp(a.glass, b.glass, f), lerp(a.liquid, b.liquid, f), lerp(a.light, b.light, f))
}
