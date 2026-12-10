package app.civilight.pro.core.effects.stage

import android.graphics.RuntimeShader
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.LocalEffectsPacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 셰이더 만들기. 컴파일 오류 · 그 밖의 예외는 잡아서 null을 돌려준다 → 부르는 쪽은 대체 그림으로 내려간다(앱이 죽지 않음).
 * 오류 글은 [EffectsDebug]에 남긴다. [EffectsDebug.forceShaderFailure]가 켜져 있으면 일부러 깨진 소스로 실패시킨다.
 */
@RequiresApi(33)
internal object ShaderCache {
    /** 시작 예열이 백그라운드에서 만들어 맡겨 둔 셰이더(소스 → 하나). 처음 [create]하는 쪽이 컴파일 없이 가져간다. */
    private class Spare(val shader: RuntimeShader, val compileMs: Long)
    private val spares = java.util.concurrent.ConcurrentHashMap<String, Spare>()

    /** 예열(app.civilight.pro.core.effects.EffectsWarmup)이 만든 셰이더를 맡긴다. 같은 소스가 이미 있으면 버린다. 아무 스레드. */
    fun offer(src: String, shader: RuntimeShader, compileMs: Long) { spares.putIfAbsent(src, Spare(shader, compileMs)) }

    fun create(name: String, src: String): RuntimeShader? {
        if (!EffectsDebug.forceShaderFailure.value) spares.remove(src)?.let { s ->
            // 컴파일은 예열이 메인 밖에서 이미 함 — 확인 화면에는 그때 걸린 시간을 남긴다.
            EffectsDebug.compileMs[name] = s.compileMs
            EffectsDebug.compileResults[name] = null
            app.civilight.pro.core.effects.startupMark("셰이더 예열분 사용 · $name")
            return s.shader
        }
        val t0 = SystemClock.elapsedRealtime()
        val source = if (EffectsDebug.forceShaderFailure.value) src.replace("half4 main(", "half4 main_broken(") + "\nfloat broken(" else src
        return try {
            RuntimeShader(source).also {
                EffectsDebug.compileMs[name] = SystemClock.elapsedRealtime() - t0
                app.civilight.pro.core.effects.startupMark("셰이더 컴파일(이 스레드) · $name ${EffectsDebug.compileMs[name]}ms")
                EffectsDebug.compileResults[name] = null
            }
        } catch (e: Throwable) {
            EffectsDebug.compileResults[name] = e.message ?: e.toString()
            Log.e("CivEffects", "셰이더 만들기 실패: $name\n${e.message}")
            null
        }
    }
}

/** 오프스크린 그리기 도중 예외(uniform 이름 · 크기 등)가 나면 그 무대를 대체 그림으로 돌린다. */
@Stable
internal class StageFailure {
    var failed by mutableStateOf(false)
    fun report(name: String, e: Throwable) {
        if (failed) return
        failed = true
        EffectsDebug.compileResults[name] = "그리기 실패: " + (e.message ?: e.toString())
        Log.e("CivEffects", "그리기 실패: $name", e)
    }
}

/** 무대 시계의 역할. */
internal enum class StageRole {
    /** 사용자 「연출 품질」 칸에서 시작해 재고, 자리 잡으면 나눠 준다(홈 무대 · 모래시계 · 액자 뒤 무대). */
    Lead,
    /** 이어받은 칸에서 시작해 재고, 자리 잡으면 나눠 준다(금 리본). */
    Inherit,
    /** 이어받은 칸 그대로 — 재지 않고, 나눠 쓰는 칸이 바뀌면 따라간다(녹음 · 액자 카드). */
    Follow,
}

/**
 * 늘 도는 무대의 시계 + 품질 사다리([StageLadder]).
 * - [ms]: 프레임 시각(ms). 도는 동안(화면이 보이고 움직임이 있음)만 [withFrameNanos]로 돈다.
 *   직전에 그린 뒤 [FramePacing.capMs]([runFps]) 안이면 다시 그리지 않는다.
 * - [step] · [tier]: 이 화면에서 실제로 쓰는 칸.
 *   재는 법([FrameMeter]): 시작 300ms 뒤부터 1.5초 동안 상한을 거쳐 실제로 그린 프레임 사이 간격을 모아,
 *   가운데값이 화면 주사율 · 목표 fps로 정한 기대 간격의 1.2배를 넘으면 한 칸 내리고 다시 잰다.
 *   맨 아래에서도 넘으면 그 칸 그대로 계속 돈다(정지 그림 없음). 자리 잡으면 [StageShare]에 나눠 준다.
 * - 발열: 재는 무대가 도는 동안 10초마다 [ThermalWatch]를 읽어 0.85 이상이면 한 칸, 0.95 이상이면 맨 아래로 내린다.
 * 사용자 설정값은 바꾸지 않는다. 다시 들어오면(홈에 돌아옴 · 화면을 다시 켬) 설정 칸부터 다시 재서 해상도가 되돌아온다.
 * 설정 › 화면 효과 「자동 해상도 조절」을 끄면 재지도 · 발열로 내리지도 않고 설정 칸 그대로 그린다.
 */
@Stable
internal class StageClock(ladder: List<StageTier>, step: Int) {
    val ms = mutableLongStateOf(SystemClock.uptimeMillis())
    var ladder by mutableStateOf(ladder)
    var step by mutableIntStateOf(step)
    val tier: StageTier get() = ladder[step.coerceIn(0, ladder.lastIndex)]
    var lastMedianMs by mutableFloatStateOf(0f)
    /** 부르는 쪽이 준 fps(전환 동안 등). null이면 칸의 fps. 구성할 때마다 다시 넣는다. */
    internal var fpsOverride: Int? = null
    /** 시계가 도는지(화면이 보이고 움직임이 있음). 구성할 때마다 다시 넣는다. */
    var go = false; internal set
    /** 지금 그리는 횟수 상한이자 화면에 요청하는 주사율. */
    val runFps: Int get() = fpsOverride ?: tier.fps
    /** 이 시계가 이미 반영한 발열 읽기 시각(같은 읽기로 두 번 내리지 않게). */
    internal var thermalSeenAt = Long.MIN_VALUE
    /** 마지막으로 그린 오프스크린 픽셀 수(그리는 쪽이 넣음) — 칸을 나눠 줄지 가를 때. */
    internal var drawnPx = 0
}

/** 이어받는 칸(재지 않는 연출용). 「자동 해상도 조절」을 끄면 사용자 설정 칸 그대로. */
@Composable
internal fun rememberInheritedTier(quality: EffectQuality): StageTier {
    val stageFps = LocalEffectsPacing.current.stageFps
    val ladder = remember(stageFps) { StageLadder.ladder(stageFps) }
    return ladder[startOrInherited(StageRole.Follow, quality, ladder.size, null)]
}

/** 지금 맥락(사용자 품질 · 평소 주사율 · 화면 크기). 커버 ↔ 펼침이면 바뀐다. */
@Composable
private fun rememberStageContext(quality: EffectQuality, stageFps: Int): StageContext {
    val conf = LocalConfiguration.current
    val key = StageContext.screenKey(conf.screenWidthDp, conf.screenHeightDp)
    return remember(quality, stageFps, key) { StageContext(quality, stageFps, key) }
}

@Composable
private fun startOrInherited(role: StageRole, quality: EffectQuality, size: Int, ctx: StageContext?): Int {
    val auto = LocalEffectsPacing.current.autoScale && EffectsDebug.autoDowngrade.value
    val step = when {
        !auto -> StageLadder.startStep(quality)
        // 재는 무대는 들어올 때마다 설정 칸부터 다시 잰다(0.4.0.3까지는 기억한 낮은 칸부터 — 한 번 내려가면 되돌아오지 않았음).
        role == StageRole.Lead -> StageLadder.startStep(quality)
        else -> StageLadder.inheritedStep(StageShare.settled.value, quality, size)
    }
    return step.coerceIn(0, size - 1)
}

/**
 * @param running 움직임이 있는지(동작 줄이기면 거짓 = 멈춘 그림)
 * @param quality 사용자 「연출 품질」(시작 칸 · 아직 재지 않았을 때 이어받을 칸을 정함)
 * @param measure 거짓이면 이 동안 재지 않는다(칸은 그대로 — 홈 무대가 녹아 바뀌는 동안)
 * @param fps 주면 칸의 fps 대신 이 값으로 그리고 요청한다(전환 주사율)
 */
@Composable
internal fun rememberStageClock(
    running: Boolean,
    quality: EffectQuality,
    role: StageRole = StageRole.Lead,
    tag: String = "",
    measure: Boolean = true,
    fps: Int? = null,
): StageClock {
    val stageFps = LocalEffectsPacing.current.stageFps
    val ladder = remember(stageFps) { StageLadder.ladder(stageFps) }
    val ctx = rememberStageContext(quality, stageFps)
    val start = startOrInherited(role, quality, ladder.size, ctx)
    val clock = remember { StageClock(ladder, start) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val started by lifecycle.currentStateAsState()
    val view = LocalView.current
    val context = LocalContext.current
    val auto = LocalEffectsPacing.current.autoScale && EffectsDebug.autoDowngrade.value
    // 시작 칸: 맥락(품질 · 평소 주사율 · 화면 크기) · 디버그 자동 내리기가 바뀌면 다시 정한다 — 재는 무대는 이때만 올려 본다.
    // 재는 시계는 들어올 때(맥락이 바뀔 때) 설정 칸부터. 이어받는 시계는 나눠 쓰는 칸이 바뀔 때마다.
    LaunchedEffect(ctx, ladder, auto, if (role == StageRole.Lead) Unit else start) { clock.ladder = ladder; clock.step = start }
    val go = running && started.isAtLeast(Lifecycle.State.STARTED)
    clock.go = go
    clock.fpsOverride = fps
    val measuring = role != StageRole.Follow && measure && auto
    val capMs = FramePacing.capMs(clock.runFps)
    LaunchedEffect(go, capMs, measuring, clock.step, clock.ladder) {
        if (!go) return@LaunchedEffect
        val lad = clock.ladder
        val step = clock.step.coerceIn(0, lad.lastIndex)
        val tier = lad[step]
        if (tag.isNotEmpty()) EffectsDebug.stageTier[tag] = tier.label + (if (fps != null) " · 지금 ${fps}fps" else "") + (if (measuring) " · 재는 중" else "")
        // 발열: 재는 무대만, 도는 동안만, 앱 전체에서 10초에 한 번.
        if (measuring) launch {
            while (true) {
                val r = ThermalWatch.poll(context, SystemClock.uptimeMillis()) ?: break   // API 30 미만
                if (r.atMs != clock.thermalSeenAt) {
                    clock.thermalSeenAt = r.atMs
                    val ns = StageLadder.thermalStep(step, r.value, lad.size)
                    EffectsDebug.thermal.value = "열 여유 ${if (r.value.isFinite()) "%.2f".format(r.value) else "읽기 없음"}(${ThermalWatch.FORECAST_S}초 앞) · " +
                        (if (ns != step) "$tag ${lad[ns].label}로 내림" else "그대로")
                    if (ns != step) { StageShare.publish(ns, lad[ns], tag, clock.drawnPx, ctx); clock.step = ns; break }   // 키가 바뀌어 새로 시작
                }
                delay(ThermalWatch.waitMs(SystemClock.uptimeMillis()).coerceAtLeast(250L))
            }
        }
        // 주사율은 잴 때마다 새로 읽는다(커버 ↔ 펼친 화면 · 절전 · ARR에서 바뀜). 모르면 60Hz.
        val meter = FrameMeter(capMs, view.display?.refreshRate ?: 60f, measuring)
        while (true) {
            withFrameNanos { ns ->
                val ms = ns / 1_000_000
                if (meter.onFrame(ms)) clock.ms.longValue = ms
            }
            if (meter.verdict == FrameMeter.Verdict.Measuring) continue
            val med = meter.medianMs; clock.lastMedianMs = med
            val down = meter.verdict == FrameMeter.Verdict.Downgrade
            val bottom = step >= lad.lastIndex
            if (tag.isNotEmpty()) EffectsDebug.frameMedian[tag] =
                "${tier.label}에서 잰 가운데값 ${"%.1f".format(med)}ms · 예산 ${"%.1f".format(meter.budgetMs)}ms · " +
                    when { !down -> "통과"; bottom -> "맨 아래 — 그대로 계속"; else -> "한 칸 내림" }
            if (down && !bottom) { clock.step = step + 1; return@LaunchedEffect }   // 다시 잼(키가 바뀌어 새로 시작)
            // 통과 · 맨 아래 — 자리 잡음. 나눠 주고 시계만 돌린다.
            StageShare.publish(step, tier, tag, clock.drawnPx, ctx)
            if (tag.isNotEmpty()) EffectsDebug.stageTier[tag] = tier.label + " · 자리 잡음"
            while (true) withFrameNanos { ns -> val ms = ns / 1_000_000; if (meter.onFrame(ms)) clock.ms.longValue = ms }
        }
    }
    return clock
}

/** 멈춘 그림(동작 줄이기)을 그리는 밀도(px / dp) 상한 — 한 장만 그리므로 또렷하게. 폴드 커버 화면(약 2.6)의 77%. */
internal const val MAX_STAGE_DENSITY = 2f

/**
 * 오프스크린 밀도(px / dp) = min(화면 밀도, [density]), 다만 픽셀 수가 칸 상한([StageLadder.pixelCap])과 [budget] 중 작은 것을 넘지 않게.
 * 도는 동안은 [density] = 칸 밀도, 멈춘 그림이면 [MAX_STAGE_DENSITY].
 * 0.4.0.1은 밀도 2.0 · 1.67 · 1.34를 써서 폴드8에서 어느 단계도 60fps를 못 냈다(실기기 측정 0.67 → 60, 1.34 → 약 40, 2.0 → 19fps).
 */
internal fun stageScale(screenDensity: Float, wDp: Float, hDp: Float, budget: Float, density: Float): Float {
    EffectsDebug.scaleOverride.value?.let { return it }
    val cap = StageLadder.pixelCap(density)
    return StageLadder.scale(screenDensity, wDp, hDp, density, if (budget > 0f) min(budget, cap) else cap)
}

/**
 * 셰이더를 작은 오프스크린 층(px = 무대 dp × [scale])에 그린 뒤 무대 크기로 늘려 찍는다.
 * 층은 CompositingStrategy.Offscreen이라 자기 크기로 래스터 → 화소 수가 실제로 줄어든다.
 */
@RequiresApi(33)
internal fun DrawScope.drawShaderLowRes(
    layer: GraphicsLayer, shader: RuntimeShader, scale: Float, tag: String, failure: StageFailure,
    setUniforms: (pxW: Int, pxH: Int) -> Unit,
) {
    if (failure.failed) return
    val wDp = size.width / density; val hDp = size.height / density
    val pw = max(2, (wDp * scale).roundToInt()); val ph = max(2, (hDp * scale).roundToInt())
    try {
        setUniforms(pw, ph)
        val brush = ShaderBrush(shader)
        layer.compositingStrategy = CompositingStrategy.Offscreen
        layer.record(this, layoutDirection, IntSize(pw, ph)) { drawRect(brush) }
    } catch (e: Throwable) { failure.report(tag, e); return }
    EffectsDebug.stagePixels[tag] = "${pw}×$ph px (${(pw * ph / 1000)}k)"
    scale(size.width / pw, size.height / ph, pivot = Offset.Zero) { drawLayer(layer) }
}
