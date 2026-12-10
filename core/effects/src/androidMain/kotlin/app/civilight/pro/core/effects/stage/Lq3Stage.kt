package app.civilight.pro.core.effects.stage

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.effects.EffectsDebug

/**
 * 늘 도는 3D 무대(모래시계 · 금 리본 · 액자 뒤 무대 · 녹음)의 공통 틀.
 * - API 33 미만 · 셰이더 실패 · 그리기 실패 → [fallback]
 * - 품질 사다리 · 그리는 횟수 상한 · 화면이 안 보이면 멈춤 · 발열 내리기([rememberStageClock])
 * - 도는 동안 화면에 주사율을 요청한다([requestFrameRate]): 평소 무대 주사율(칸의 fps), [fps]를 주면 그 값(전환 주사율)
 * - 픽셀 상한: 칸 상한([StageLadder.pixelCap])과 [budget](px) 중 작은 것
 * - 동작 줄이기(멈춘 그림)는 사용자 품질 · 화면 밀도(최대 [MAX_STAGE_DENSITY])로 또렷하게 한 장
 * [build]는 매 프레임 (프레임, 시각 ms, 무대 dp 폭 · 높이, 실제 품질 칸)을 받아 [Lq3Frame]을 채운다.
 */
@Composable
internal fun Lq3Stage(
    modifier: Modifier,
    tag: String,
    quality: EffectQuality,
    reducedMotion: Boolean,
    budget: Float,
    fallback: @Composable (Modifier) -> Unit,
    role: StageRole = StageRole.Lead,
    measure: Boolean = true,
    fps: Int? = null,
    build: (f: Lq3Frame, now: Double, wDp: Float, hDp: Float, q: EffectQuality) -> Unit,
) {
    if (Build.VERSION.SDK_INT < 33 || EffectsDebug.forceFallback.value) { fallback(modifier); return }
    val shader = remember(EffectsDebug.forceShaderFailure.value) { ShaderCache.create("3D 무대(lq3) · $tag", LQ3_AGSL) }
    val failure = remember(shader) { StageFailure() }
    if (shader == null || failure.failed) { fallback(modifier); return }
    val frame = remember { Lq3Frame() }
    val layer = rememberGraphicsLayer()
    val clock = rememberStageClock(running = !reducedMotion, quality = quality, role = role, tag = tag, measure = measure, fps = fps)
    val clearGlass = LocalEffectsPacing.current.clearGlass
    Box(modifier.requestFrameRate(clock.runFps, clock.go).drawBehind {
        val now = clock.ms.longValue.toDouble()
        val tier = clock.tier
        val q = if (reducedMotion) quality else tier.quality
        val wDp = size.width / density; val hDp = size.height / density
        val s = stageScale(density, wDp, hDp, budget, if (reducedMotion) MAX_STAGE_DENSITY else tier.density)
        drawShaderLowRes(layer, shader, s, tag, failure) { pw, ph ->
            clock.drawnPx = pw * ph
            build(frame, now, wDp, hDp, q)
            frame.clearGlass = clearGlass
            frame.apply(shader, pw, ph, s)
        }
    })
}
