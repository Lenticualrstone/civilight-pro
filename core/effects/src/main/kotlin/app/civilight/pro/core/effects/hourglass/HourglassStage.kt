package app.civilight.pro.core.effects.hourglass

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.Lq3Stage

/**
 * 무대 배치. 원본 home.py의 data-aw · data-ax · data-hs · data-bud.
 * - [areaFraction] 모래시계 영역 폭(무대 폭 비율), [areaCenter] 그 가운데(무대 폭 비율) — 렌즈를 옆으로 옮겨 원근이 비틀리지 않음
 * - [sizeScale] 모래시계 크기 배율, [pixelBudget] 오프스크린 픽셀 수 상한(바깥 상한 — 보통은 사다리 칸 상한 `StageLadder.pixelCap`이 먼저 걸림)
 * - [cardScale] 현상 액자 크기(원본 data-cs)
 */
@Immutable
data class HourglassLayout(
    val areaFraction: Float = 1f,
    val areaCenter: Float = .5f,
    val sizeScale: Float = 1f,
    val pixelBudget: Float = 2_000_000f,
    val cardScale: Float = .64f,
) {
    companion object {
        /** 커버 화면 · 전체 화면 홈(약 41만 dp² × 4 = 160만 px까지). */
        val Cover = HourglassLayout()
        /** 펼친 화면 · 옆 요약 판(무대 폭 58% 영역). */
        val WideSideSummary = HourglassLayout(.577f, .2885f, .64f, 2_600_000f, .6f)
        /** 펼친 화면 · 전체 화면(작게). */
        val WideFull = HourglassLayout(1f, .5f, .5f, 2_600_000f)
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
 * 홈 무대 — 유리 모래시계(실시간 3D, AGSL). 늘 도는 연출이라 품질 사다리 · 평소 무대 주사율 상한을 따르고, 화면이 안 보이면 멈춘다.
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
    focus: HourglassSlot? = null,
) {
    val litLevel by animateFloatAsState(if (lit) 1f else 0f, if (reducedMotion) snap() else tween(420), label = "lit")
    HourglassStage(modifier, colors, tilt, quality, litLevel, reducedMotion, state, layout, focus)
}

/**
 * 모래시계 색 네 칸 — 색 고치기에서 고치는 칸을 숨 쉬듯 강조할 때([HourglassStage]의 focus).
 * 1.25초 주기(원본 home.py 「고치는 칸 숨 쉬는 강조」), 동작 줄이기면 고정 강조.
 */
enum class HourglassSlot { Clock, Glass, Liquid, Light }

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
    focus: HourglassSlot? = null,
) {
    val sim = remember { HourglassSim() }
    sim.nudgeAt = state.nudgeAt.toDouble()
    Lq3Stage(modifier, "모래시계", quality, reducedMotion, layout.pixelBudget, fallback = { HourglassFallback(it, colors, lit) }) { f, now, wDp, hDp, q ->
        sim.nudgeAt = state.nudgeAt.toDouble()
        sim.build(f, now, wDp, hDp, colors, lit, tilt.x, tilt.y, q, reducedMotion, layout.areaFraction, layout.areaCenter, layout.sizeScale)
        HourglassSim.focus(f, focus, now, reducedMotion)
    }
}
