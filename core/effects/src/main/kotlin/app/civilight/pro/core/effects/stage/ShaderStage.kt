package app.civilight.pro.core.effects.stage

import android.graphics.RuntimeShader
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import app.civilight.pro.core.effects.EffectsDebug
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 셰이더를 한 번만 컴파일해 나눠 쓴다(이름별). 실패하면 null + 오류 글을 [EffectsDebug]에 남긴다. */
@RequiresApi(33)
internal object ShaderCache {
    private val failed = HashSet<String>()

    /** 같은 소스로 새 인스턴스를 만든다(무대마다 uniform이 달라서). 컴파일 오류면 null. */
    fun create(name: String, src: String): RuntimeShader? {
        if (name in failed) return null
        val t0 = SystemClock.elapsedRealtime()
        return try {
            RuntimeShader(src).also {
                if (name !in EffectsDebug.compileMs) EffectsDebug.compileMs[name] = SystemClock.elapsedRealtime() - t0
                EffectsDebug.compileResults[name] = null
            }
        } catch (e: Throwable) {
            failed += name
            EffectsDebug.compileResults[name] = e.message ?: e.toString()
            Log.e("CivEffects", "셰이더 컴파일 실패: $name\n${e.message}")
            null
        }
    }
}

/**
 * 프레임 시계. [running]이 참이고 화면이 보이는(STARTED) 동안만 [withFrameNanos]로 돈다.
 * [cap60]이면 120Hz 화면에서 15ms 안에 다시 그리지 않음(원본 cap60 — 늘 도는 모래시계 · 리본).
 * 돌려주는 값 = ms(시작 시각 기준 아님, 단조 시계).
 */
@Composable
internal fun rememberFrameMillis(running: Boolean, cap60: Boolean): State<Long> {
    val clock = remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val started by lifecycle.currentStateAsState()
    val go = running && started.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(go, cap60) {
        if (!go) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { ns ->
                val ms = ns / 1_000_000
                if (!cap60 || ms - last >= 15) { last = ms; clock.longValue = ms }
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
internal fun DrawScope.drawShaderLowRes(layer: GraphicsLayer, shader: RuntimeShader, scale: Float, tag: String, setUniforms: (pxW: Int, pxH: Int) -> Unit) {
    val wDp = size.width / density; val hDp = size.height / density
    val pw = max(2, (wDp * scale).roundToInt()); val ph = max(2, (hDp * scale).roundToInt())
    setUniforms(pw, ph)
    val brush = ShaderBrush(shader)
    layer.compositingStrategy = CompositingStrategy.Offscreen
    layer.record(this, layoutDirection, IntSize(pw, ph)) { drawRect(brush) }
    EffectsDebug.stagePixels[tag] = "${pw}×$ph px (${(pw * ph / 1000)}k)"
    scale(size.width / pw, size.height / ph, pivot = Offset.Zero) { drawLayer(layer) }
}
