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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 셰이더 만들기. 컴파일 오류 · 그 밖의 예외는 잡아서 null을 돌려준다 → 부르는 쪽은 대체 그림으로 내려간다(앱이 죽지 않음).
 * 오류 글은 [EffectsDebug]에 남긴다. [EffectsDebug.forceShaderFailure]가 켜져 있으면 일부러 깨진 소스로 실패시킨다.
 */
@RequiresApi(33)
internal object ShaderCache {
    fun create(name: String, src: String): RuntimeShader? {
        val t0 = SystemClock.elapsedRealtime()
        val source = if (EffectsDebug.forceShaderFailure.value) src.replace("half4 main(", "half4 main_broken(") + "\nfloat broken(" else src
        return try {
            RuntimeShader(source).also {
                EffectsDebug.compileMs[name] = SystemClock.elapsedRealtime() - t0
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

/** 한 단계 아래 품질. 낮음 아래는 null = 정지 그림. */
internal fun EffectQuality.lower(): EffectQuality? = when (this) {
    EffectQuality.High -> EffectQuality.Medium
    EffectQuality.Medium -> EffectQuality.Low
    EffectQuality.Low -> null
}

/**
 * 늘 도는 무대의 시계 + 자동 품질 내리기.
 * - [ms]: 프레임 시각(ms). [running]이 참이고 화면이 보이는(STARTED) 동안만 [withFrameNanos]로 돈다.
 *   [cap60]이면 직전에 그린 뒤 15ms 안에는 다시 그리지 않음(원본 cap60, [FramePacing.CAP_MS]).
 * - [level]: 이 화면에서 실제로 쓰는 품질. 처음엔 사용자 설정값. null이면 정지 그림(시계 멈춤).
 *   재는 법([FrameMeter]): 시작 300ms 뒤부터 1.5초 동안 상한을 거쳐 실제로 그린 프레임 사이 간격을 모아,
 *   가운데값이 화면 주사율로 정한 기대 간격(60 · 120Hz 16.7ms, 90Hz 22.2ms, 144Hz 20.8ms)의 1.2배를 넘으면
 *   한 단계 내리고 다시 잰다. 낮음에서도 넘으면 정지 그림. 사용자 설정값은 바꾸지 않는다(화면을 나갔다 오면 다시 잼).
 */
@Stable
internal class StageClock(initial: EffectQuality) {
    val ms = mutableLongStateOf(SystemClock.uptimeMillis())
    var level by mutableStateOf<EffectQuality?>(initial)
    var lastMedianMs by mutableStateOf(0f)
}

@Composable
internal fun rememberStageClock(running: Boolean, quality: EffectQuality, cap60: Boolean = true, tag: String = "", adaptive: Boolean = true): StageClock {
    val clock = remember { StageClock(quality) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val started by lifecycle.currentStateAsState()
    val view = LocalView.current
    val adaptive = adaptive && EffectsDebug.autoDowngrade.value
    LaunchedEffect(quality, adaptive) { clock.level = quality }
    val go = running && started.isAtLeast(Lifecycle.State.STARTED) && clock.level != null
    LaunchedEffect(go, cap60, adaptive, clock.level) {
        if (!go) return@LaunchedEffect
        // 주사율은 잴 때마다 새로 읽는다(커버 ↔ 펼친 화면 · 절전에서 바뀜). 모르면 60Hz.
        val meter = FrameMeter(cap60, view.display?.refreshRate ?: 60f, adaptive)
        while (true) {
            withFrameNanos { ns ->
                val ms = ns / 1_000_000
                if (meter.onFrame(ms)) clock.ms.longValue = ms
            }
            if (meter.verdict == FrameMeter.Verdict.Measuring) continue
            val med = meter.medianMs; clock.lastMedianMs = med
            if (tag.isNotEmpty()) EffectsDebug.frameMedian[tag] =
                "${clock.level?.name ?: "정지"}에서 잰 가운데값 ${"%.1f".format(med)}ms · 예산 ${"%.1f".format(meter.budgetMs)}ms"
            if (meter.verdict == FrameMeter.Verdict.Downgrade) { clock.level = clock.level?.lower(); return@LaunchedEffect }   // 다시 잼(키가 바뀌어 새로 시작)
            // 통과 — 더 재지 않고 시계만 돌린다.
            while (true) withFrameNanos { ns -> val ms = ns / 1_000_000; if (meter.onFrame(ms)) clock.ms.longValue = ms }
        }
    }
    return clock
}

/** 셰이더를 그리는 최대 밀도(px / dp). 폴드 커버 화면(약 2.6)의 77% — 부드러운 유리 · 액체는 이 밖에서 차이가 거의 안 보임. */
internal const val MAX_STAGE_DENSITY = 2f

/**
 * 오프스크린 밀도(px / dp) = min(화면 밀도, [MAX_STAGE_DENSITY]) × √[res], 다만 픽셀 수가 [budget]을 넘지 않게.
 * [budget]은 오프스크린 픽셀 수 상한, [res]는 품질의 픽셀 수 배율(높음 1 · 보통 .7 · 낮음 .45).
 * 0.4.0.0은 원본 웹 시안 식(밀도 1.5 상한 × .85, 16만 px)을 그대로 써서 폴드 커버 전체 화면이 화면 해상도의 1/4 폭으로 그려졌다(흐림 · 계단).
 */
internal fun stageScale(density: Float, wDp: Float, hDp: Float, budget: Float, res: Float): Float {
    app.civilight.pro.core.effects.EffectsDebug.scaleOverride.value?.let { return it }
    var s = min(density, MAX_STAGE_DENSITY) * sqrt(res)
    if (budget > 0f) s = min(s, sqrt(budget / max(1f, wDp * hDp)))
    return s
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
