package app.civilight.pro.core.effects.ribbon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.uptimeMs

/** 금 리본 상태 — [windIn]으로 한 번 감기(1800ms, 강조 감속)를 다시 재생. */
@Stable
class GoldRibbonState {
    internal var windAt by mutableLongStateOf(-1L)
    fun windIn() { windAt = uptimeMs() }
}

@Composable
fun rememberGoldRibbonState(): GoldRibbonState = remember { GoldRibbonState() }

/**
 * 큰 연출 — 금 액체 리본(실시간 3D, 평소 무대 주사율 상한). 원본 liquid.py `rib.build` · liquid3d.py 띠 조각.
 * 무대가 자리 잡은 칸(아직 없으면 사용자 설정의 한 칸 아래)에서 시작해 다시 재고, 더 내려가면 그 칸을 나눠 준다.
 * 무대를 비스듬히 한 바퀴 감는 3D 곡선 위에 비틀린 금 띠(조각 46개, 평행 이동 틀). 바닥 되비침 · 커스틱 있음.
 * 동작 줄이기면 멈춘 그림.
 */
@Composable
expect fun GoldRibbonStage(
    modifier: Modifier = Modifier,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
    state: GoldRibbonState = rememberGoldRibbonState(),
)
