package app.civilight.pro.core.effects

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 시스템 「동작 줄이기」(애니메이션 삭제) — 애니메이터 길이 배율이 0이면 참.
 * 연출마다 `reducedMotion` 처음 값으로 쓴다. 참이면 늘 도는 연출은 멈춘 그림, 순간 · 전환은 150ms 교차 페이드.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** 원본(liquid.py)의 곡선 — CSS cubic-bezier를 뉴턴법으로 푼 것과 같은 값. */
internal object Ease {
    private fun bez(x1: Float, y1: Float, x2: Float, y2: Float): (Float) -> Float = { x ->
        var t = x
        repeat(8) {
            val cx = 3 * x1 * t * (1 - t) * (1 - t) + 3 * x2 * t * t * (1 - t) + t * t * t - x
            val d = 3 * x1 * (1 - t) * (1 - t) + 6 * (x2 - x1) * t * (1 - t) + 3 * (1 - x2) * t * t
            if (kotlin.math.abs(d) < 1e-6f) return@repeat
            t = (t - cx / d).coerceIn(0f, 1f)
        }
        3 * y1 * t * (1 - t) * (1 - t) + 3 * y2 * t * t * (1 - t) + t * t * t
    }
    /** 강조 감속 */
    val EMD = bez(.05f, .7f, .1f, 1f)
    /** 표준 감속 */
    val STD = bez(.2f, 0f, 0f, 1f)
    /** 강조 가속 */
    val EMA = bez(.3f, 0f, .8f, .15f)
    /** 가운데가 보이는 앞뒤 대칭 곡선(전환 이동) */
    val SP = bez(.4f, 0f, .2f, 1f)
}

internal fun clamp01(x: Float) = x.coerceIn(0f, 1f)
internal fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun seg(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))
internal fun smooth(x: Float, a: Float, b: Float): Float { val t = seg(x, a, b); return t * t * (3 - 2 * t) }
