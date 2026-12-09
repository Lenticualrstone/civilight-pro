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
 *   [cap60]이면 120Hz 화면에서 15ms 안에 다시 그리지 않음(원본 cap60).
 * - [level]: 이 화면에서 실제로 쓰는 품질. 처음엔 사용자 설정값. null이면 정지 그림(시계 멈춤).
 *   재는 법: 시작 300ms 뒤부터 1.5초 동안 그린 프레임 사이 간격을 모아 가운데값이 예산(16.7ms)의 1.2배를 넘으면
 *   한 단계 내리고 다시 잰다. 낮음에서도 넘으면 정지 그림. 사용자 설정값은 바꾸지 않는다(화면을 나갔다 오면 다시 잼).
 */
@Stable
internal class StageClock(initial: EffectQuality) {
    val ms = mutableLongStateOf(SystemClock.uptimeMillis())
    var level by mutableStateOf<EffectQuality?>(initial)
    var lastMedianMs by mutableStateOf(0f)
}

@Composable
internal fun rememberStageClock(running: Boolean, quality: EffectQuality, cap60: Boolean = true, budgetMs: Float = 16.7f, tag: String = "", adaptive: Boolean = true): StageClock {
    val clock = remember { StageClock(quality) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val started by lifecycle.currentStateAsState()
    val adaptive = adaptive && EffectsDebug.autoDowngrade.value
    LaunchedEffect(quality, adaptive) { clock.level = quality }
    val go = running && started.isAtLeast(Lifecycle.State.STARTED) && clock.level != null
    LaunchedEffect(go, cap60, adaptive, clock.level) {
        if (!go) return@LaunchedEffect
        var last = 0L
        var startMs = -1L
        val gaps = ArrayList<Float>(128)
        while (true) {
            withFrameNanos { ns ->
                val ms = ns / 1_000_000
                if (startMs < 0) startMs = ms
                if (!cap60 || ms - last >= 15) {
                    if (adaptive && last > 0 && ms - startMs > 300) gaps += (ms - last).toFloat()
                    last = ms; clock.ms.longValue = ms
                }
            }
            if (adaptive && startMs >= 0 && last - startMs > 1800 && gaps.size >= 5) {
                gaps.sort(); val med = gaps[gaps.size / 2]; clock.lastMedianMs = med
                if (tag.isNotEmpty()) EffectsDebug.frameMedian[tag] = "${clock.level?.name ?: "정지"}에서 잰 가운데값 ${"%.1f".format(med)}ms"
                if (med > budgetMs * 1.2f) { clock.level = clock.level?.lower(); return@LaunchedEffect }   // 다시 잼(키가 바뀌어 새로 시작)
                gaps.clear(); startMs = Long.MAX_VALUE   // 통과 — 더 재지 않음
            }
        }
    }
    return clock
}

/**
 * 픽셀 상한: 원본 `S = min(dpr·0.85, sqrt(bud·res / 면적))`. 단위 = 오프스크린 px / dp.
 * [budget]은 dp² 기준 픽셀 수(원본 css px), [res]는 품질 배율.
 */
internal fun stageScale(density: Float, wDp: Float, hDp: Float, budget: Float, res: Float, live: Boolean): Float {
    var s = min(density, 1.5f) * (if (live) .85f else 1f)
    if (budget > 0f) s = min(s, sqrt(budget * res / max(1f, wDp * hDp)))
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
