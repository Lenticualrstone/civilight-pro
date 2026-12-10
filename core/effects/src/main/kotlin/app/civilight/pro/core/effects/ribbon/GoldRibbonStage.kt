package app.civilight.pro.core.effects.ribbon

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.Ease
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.mix
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.Lq3Frame
import app.civilight.pro.core.effects.stage.Lq3Stage
import app.civilight.pro.core.effects.stage.StageRole
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** 금 리본 상태 — [windIn]으로 한 번 감기(1800ms, 강조 감속)를 다시 재생. */
@Stable
class GoldRibbonState {
    internal var windAt by mutableLongStateOf(-1L)
    fun windIn() { windAt = SystemClock.uptimeMillis() }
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
fun GoldRibbonStage(
    modifier: Modifier = Modifier,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
    state: GoldRibbonState = rememberGoldRibbonState(),
) {
    Lq3Stage(modifier, "금 리본", quality, reducedMotion, 300_000f, fallback = { RibbonFallback(it) }, role = StageRole.Inherit) { f, now, wDp, hDp, _ ->
        buildRibbon(f, now, wDp, hDp, state.windAt, reducedMotion)
    }
}

private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun crs(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun nz(a: FloatArray): FloatArray { val l = sqrt(dot(a, a)).takeIf { it > 0f } ?: 1f; return floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }

internal fun buildRibbon(f: Lq3Frame, now: Double, W: Float, H: Float, windAt: Long, rm: Boolean) {
    f.clear()
    val t = if (rm) 4f else (now / 1000.0 % 10000.0).toFloat()
    val k = if (windAt >= 0 && !rm) Ease.EMD(clamp01(((now - windAt) / 1800.0).toFloat())) else 1f
    // 리본 중심선: 무대를 비스듬히 한 바퀴 감는 3D 곡선(z = 깊이)
    fun C(u: Float): FloatArray {
        val s = u * 6.2832f * .9f + .5f + t * .045f
        return floatArrayOf(W * .5f + W * .36f * sin(s), H * .46f + H * .2f * sin(2 * s + .7f) + H * .05f * cos(3 * s + t * .4f), min(H * .3f, W * .16f) * cos(s))
    }
    fun TW(u: Float) = 1.05f * sin(u * 6.2832f * 1.5f + t * .55f)
    val N = 46; val u1 = mix(.05f, 1f, k)
    val P = Array(N + 1) { C(u1 * it / N) }
    // 회전 최소 틀(평행 이동)로 너비 방향을 이어 가고 ± 1.05rad 비틀림
    val WD = ArrayList<FloatArray>(N + 1); var n: FloatArray? = null
    for (i in 0..N) {
        val T = nz(sub(P[min(i + 1, N)], P[maxOf(i - 1, 0)]))
        n = if (n != null) nz(sub(n, floatArrayOf(T[0] * dot(n, T), T[1] * dot(n, T), T[2] * dot(n, T)))) else nz(crs(crs(T, floatArrayOf(0f, 0f, 1f)), T))
        val b2 = crs(T, n); val a = TW(u1 * i / N)
        WD += FloatArray(3) { j -> cos(a) * n[j] + sin(a) * b2[j] }
    }
    for (i in 1..N) {
        val e = nz(sub(P[i], P[i - 1])); val n1 = nz(crs(e, floatArrayOf(0f, 0f, 1f))); val n2 = crs(e, n1)
        val pa = atan2(dot(WD[i - 1], n2), dot(WD[i - 1], n1)); var pb = atan2(dot(WD[i], n2), dot(WD[i], n1))
        pb += round((pa - pb) / 6.2832f) * 6.2832f
        val u = u1 * i / N; val tp = minOf(1f, u / .07f, (u1 - u + .015f) / .08f)
        f.rib(P[i - 1][0], P[i - 1][1], P[i - 1][2], P[i][0], P[i][1], P[i][2], pa, pb, H * .032f * (.3f + .7f * tp), 1.3f)
    }
    val m = H * .07f   // 띠를 감싸는 상자 — 밖의 광선은 걷지 않음
    f.box = floatArrayOf(W * .14f - m, H * .21f - m, -H * .3f - m, W * .86f + m, H * .71f + m, H * .3f + m)
    f.t = t; f.gold = 1f; f.ir = .8f
    f.cam[0] = .12f * sin(t * .2f); f.cam[1] = .06f; f.cam[2] = H * .9f; f.cam[3] = 0f
    f.zb = H * .55f + W * .5f * kotlin.math.abs(sin(f.cam[0])) + H * .5f * kotlin.math.abs(sin(f.cam[1]))
    f.glass.fill(0f); f.glass[2] = 1f
    f.orbit.fill(0f); f.light.fill(0f); f.la.fill(0f); f.lb.fill(0f)
    f.hue[3] = 0f; f.mt[3] = 0f; f.gt[3] = 0f; f.lq[3] = 0f; f.foc.fill(0f)
}

/** API 29–32 대체 — 금 그라디언트 곡선 한 줄(정지 그림). */
@Composable
private fun RibbonFallback(modifier: Modifier) {
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A1A1C), Color(0xFF0B0B0C)), center, size.maxDimension * .7f))
        val W = size.width; val H = size.height
        val path = Path()
        for (i in 0..80) {
            val s = i / 80f * 6.2832f * .9f + .5f
            val x = W * .5f + W * .36f * sin(s); val y = H * .46f + H * .2f * sin(2 * s + .7f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Brush.linearGradient(listOf(Color(0xFF8A6A2E), Color(0xFFF4D58A), Color(0xFFB08A3C), Color(0xFFFFE7A8)), Offset(0f, 0f), Offset(W, H)),
            style = Stroke(H * .045f, cap = StrokeCap.Round))
    }
}
