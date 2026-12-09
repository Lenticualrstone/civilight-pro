package app.civilight.pro.core.effects.hourglass

import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.LQ3_AGSL
import app.civilight.pro.core.effects.stage.Lq3Frame
import app.civilight.pro.core.effects.stage.ShaderCache
import app.civilight.pro.core.effects.stage.drawShaderLowRes
import app.civilight.pro.core.effects.stage.rememberFrameMillis
import app.civilight.pro.core.effects.stage.stageScale

/**
 * 무대 배치. 원본 home.py의 data-aw · data-ax · data-hs · data-bud.
 * - [areaFraction] 모래시계 영역 폭(무대 폭 비율), [areaCenter] 그 가운데(무대 폭 비율) — 렌즈를 옆으로 옮겨 원근이 비틀리지 않음
 * - [sizeScale] 모래시계 크기 배율, [pixelBudget] 픽셀 상한(dp², 품질 배율을 곱함)
 */
@Immutable
data class HourglassLayout(
    val areaFraction: Float = 1f,
    val areaCenter: Float = .5f,
    val sizeScale: Float = 1f,
    val pixelBudget: Float = 160_000f,
) {
    companion object {
        /** 커버 화면 · 전체 화면 홈(16만 px). */
        val Cover = HourglassLayout()
        /** 펼친 화면 · 옆 요약 판(무대 폭 58% 영역, 23만 px). */
        val WideSideSummary = HourglassLayout(.577f, .2885f, .64f, 230_000f)
        /** 펼친 화면 · 전체 화면(23만 px, 작게). */
        val WideFull = HourglassLayout(1f, .5f, .5f, 230_000f)
    }
}

/** 모래시계 무대 상태 — 누르면 살짝 반응(340ms 기울며 출렁). */
@Stable
class HourglassStageState {
    internal var nudgeAt by mutableLongStateOf(-1L)
    /** 누름 반응을 한 번 재생한다. 동작 줄이기면 아무것도 하지 않는다. */
    fun nudge() { nudgeAt = SystemClock.uptimeMillis() }
}

@Composable
fun rememberHourglassStageState(): HourglassStageState = remember { HourglassStageState() }

/**
 * 홈 무대 — 유리 모래시계(실시간 3D, AGSL). 늘 도는 연출이라 60fps 상한, 화면이 안 보이면 멈춘다.
 *
 * @param colors 색 네 칸. 넘기는 동안은 [lerp]로 앞뒤 프로젝트 색을 섞어 넘긴다.
 * @param tilt 기울기(-1‥1, [app.civilight.pro.core.effects.rememberDeviceTilt]). x = 좌우(중력 ±35°), y = 앞뒤(±8.6°)
 * @param lit 거짓이면 끝 칸 — 빛 꺼진 무채 은, 모래가 멈춤
 * @param reducedMotion 참이면 멈춘 그림(모래 반쯤, 기울기 · 누름 반응 없음)
 */
@Composable
fun HourglassStage(
    modifier: Modifier = Modifier,
    colors: HourglassColors = HourglassColors.Default,
    tilt: Offset = Offset.Zero,
    quality: EffectQuality = EffectQuality.High,
    lit: Boolean = true,
    reducedMotion: Boolean = rememberReducedMotion(),
    state: HourglassStageState = rememberHourglassStageState(),
    layout: HourglassLayout = HourglassLayout.Cover,
) {
    val litLevel by animateFloatAsState(if (lit) 1f else 0f, if (reducedMotion) snap() else tween(420), label = "lit")
    HourglassStage(modifier, colors, tilt, quality, litLevel, reducedMotion, state, layout)
}

/** [lit]을 실수(0‥1)로 받는 판 — 끝 칸으로 넘기는 손가락을 따라 빛이 꺼질 때. */
@Composable
fun HourglassStage(
    modifier: Modifier,
    colors: HourglassColors,
    tilt: Offset,
    quality: EffectQuality,
    lit: Float,
    reducedMotion: Boolean,
    state: HourglassStageState,
    layout: HourglassLayout,
) {
    val useShader = Build.VERSION.SDK_INT >= 33 && !EffectsDebug.forceFallback.value
    if (!useShader) { HourglassFallback(modifier, colors, lit); return }
    val shader = remember { ShaderCache.create("모래시계 무대(lq3)", LQ3_AGSL) }
    if (shader == null) { HourglassFallback(modifier, colors, lit); return }
    HourglassShaderStage(modifier, shader, colors, tilt, quality, lit, reducedMotion, state, layout)
}

@androidx.annotation.RequiresApi(33)
@Composable
private fun HourglassShaderStage(
    modifier: Modifier, shader: RuntimeShader, colors: HourglassColors, tilt: Offset, quality: EffectQuality,
    lit: Float, reducedMotion: Boolean, state: HourglassStageState, layout: HourglassLayout,
) {
    val sim = remember { HourglassSim() }
    val frame = remember { Lq3Frame() }
    val layer = rememberGraphicsLayer()
    val clock = rememberFrameMillis(running = !reducedMotion, cap60 = true)
    Box(modifier.drawBehind {
        val now = clock.value.toDouble()
        sim.nudgeAt = state.nudgeAt.toDouble()
        val wDp = size.width / density; val hDp = size.height / density
        val s = stageScale(density, wDp, hDp, layout.pixelBudget, quality.res, live = !reducedMotion)
        drawShaderLowRes(layer, shader, s, "모래시계") { pw, ph ->
            sim.build(frame, now, wDp, hDp, colors, lit, tilt.x, tilt.y, quality, reducedMotion, layout.areaFraction, layout.areaCenter, layout.sizeScale)
            frame.apply(shader, pw, ph, s)
        }
    })
}
