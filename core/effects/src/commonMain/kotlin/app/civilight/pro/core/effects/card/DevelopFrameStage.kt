package app.civilight.pro.core.effects.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.uptimeMs

/** 현상 액자 상태 — 누르면 320ms 눌림(3.5%) + 무지개 띠 한 번. */
@Stable
class DevelopFrameState {
    internal var pressAt by mutableLongStateOf(-1L)
    fun press() { pressAt = uptimeMs() }
}

@Composable
fun rememberDevelopFrameState(): DevelopFrameState = remember { DevelopFrameState() }

/**
 * 홈 보기 「현상 액자」 — 맑은 아크릴 두 장 사이의 표지 그림(네 모서리 45°, 판 다리 = 짧은 변의 8%).
 * 뒤 무대는 모래시계 무대에서 몸 · 빛 고리 · 빛줄기를 뺀 것(실 · 번짐 · 카드 뒤 넓은 번짐 · 옅은 금 먼지 일곱 점).
 *
 * @param cover 표지 그림. 긴 변 1024px로 줄여 쓴다. null이면 [icon] 각인(흰 글리프 · 검은 바탕 그림), 그것도 없으면 앱 마크 각인
 * @param coverNext · [coverMix] 넘기는 동안 다음 프로젝트 그림과 교차(0‥1)
 * @param lit 거짓이면 끝 칸 — 빈 아크릴(그림 없음), 빛 꺼진 무대
 */
@Composable
expect fun DevelopFrameStage(
    modifier: Modifier = Modifier,
    cover: ImageBitmap? = null,
    colors: HourglassColors = HourglassColors.Default,
    tilt: Offset = Offset.Zero,
    quality: EffectQuality = EffectQuality.High,
    lit: Boolean = true,
    reducedMotion: Boolean = rememberReducedMotion(),
    state: DevelopFrameState = rememberDevelopFrameState(),
    layout: HourglassLayout = HourglassLayout.Cover,
    icon: ImageBitmap? = null,
    coverNext: ImageBitmap? = null,
    coverMix: Float = 0f,
)
