package app.civilight.pro.core.effects.stage

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug

/**
 * 늘 도는 3D 무대(모래시계 · 금 리본 · 액자 뒤 무대)의 공통 틀.
 * - API 33 미만 · 셰이더 실패 · 그리기 실패 → [fallback]
 * - 60fps 상한 · 화면이 안 보이면 멈춤 · 자동 품질 내리기([rememberStageClock])
 * - 픽셀 상한 [budget](dp², 품질 배율을 곱함)
 * [build]는 매 프레임 (프레임, 시각 ms, 무대 dp 폭 · 높이, 실제 품질)을 받아 [Lq3Frame]을 채운다.
 */
@Composable
internal fun Lq3Stage(
    modifier: Modifier,
    tag: String,
    quality: EffectQuality,
    reducedMotion: Boolean,
    budget: Float,
    fallback: @Composable (Modifier) -> Unit,
    adaptive: Boolean = true,
    build: (f: Lq3Frame, now: Double, wDp: Float, hDp: Float, q: EffectQuality) -> Unit,
) {
    if (Build.VERSION.SDK_INT < 33 || EffectsDebug.forceFallback.value) { fallback(modifier); return }
    val shader = remember(EffectsDebug.forceShaderFailure.value) { ShaderCache.create("3D 무대(lq3) · $tag", LQ3_AGSL) }
    val failure = remember(shader) { StageFailure() }
    if (shader == null || failure.failed) { fallback(modifier); return }
    val frame = remember { Lq3Frame() }
    val layer = rememberGraphicsLayer()
    val clock = rememberStageClock(running = !reducedMotion, quality = quality, tag = tag, adaptive = adaptive)
    Box(modifier.drawBehind {
        val now = clock.ms.longValue.toDouble()
        val level = clock.level
        val q = level ?: EffectQuality.Low   // 정지 그림 = 낮음 품질로 한 장
        val wDp = size.width / density; val hDp = size.height / density
        val s = stageScale(density, wDp, hDp, budget, q.res, live = !reducedMotion && level != null)
        drawShaderLowRes(layer, shader, s, tag, failure) { pw, ph ->
            build(frame, now, wDp, hDp, q)
            frame.apply(shader, pw, ph, s)
        }
    })
}
