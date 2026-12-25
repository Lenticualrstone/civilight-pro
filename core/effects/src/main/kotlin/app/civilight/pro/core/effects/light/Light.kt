package app.civilight.pro.core.effects.light

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.civilight.pro.core.designsystem.Cv
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min

/** 빛의 색 두 벌. [Book] = 앱 아이콘 「열리는 책」의 띠, [Spectrum] = 일곱 색. */
enum class LightPalette { Book, Spectrum }

/** null이면 끔. 앱 뿌리에서 설정값으로 넣는다. */
val LocalLightPalette: ProvidableCompositionLocal<LightPalette?> = staticCompositionLocalOf { LightPalette.Book }

/** 시험용: 값을 넣으면 그 순간에 멈춰 그린다. 앱에서는 모두 처음 값 그대로 둔다. */
object LightDebug {
    /** 빛의 시각(초). */
    var time: Float? by mutableStateOf(null)
    /** 진입의 자리 0–1. */
    var way: Float? by mutableStateOf(null)
    /** 스크롤의 세기: 아래로 내리면 0–1, 위로 올리면 -1–0. */
    var roll: Float? by mutableStateOf(null)
    /** 테두리 빛의 지난 시간(ms). */
    var ring: Float? by mutableStateOf(null)
    /** 셰이더를 못 쓰는 기기처럼. */
    var plain: Boolean by mutableStateOf(false)
    /** 동작 줄이기처럼. */
    var calm: Boolean by mutableStateOf(false)
}

/** 다음 장면까지: 멈춤(부를 때까지 쉼) · 쉬엄쉬엄(초당 30장) · 쉬지 않고. */
internal enum class Pace { Stop, Slow, Full }

/** 초당 30장: 이만큼 쉬고 다음 화면 주기에 그린다. */
private const val SLOW_MS = 26L
/** 한 장면에 지난 것으로 치는 가장 긴 시간. 멈췄다 돌아와도 건너뛰지 않는다. */
private const val LONGEST = 0.05f

/**
 * 빛의 시계. 화면이 보이는 동안만 돌고, [step]이 지난 시간(초)을 받아 다음 걸음을 정한다.
 * 상태를 읽지 않으므로 구성을 다시 부르지 않는다. [wake]로 쉬는 시계를 바로 깨운다.
 */
@Composable
internal fun LightClock(wake: Channel<Unit>, vararg keys: Any?, step: (Float) -> Pace) {
    val shown = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(shown, wake, *keys) {
        if (!shown) return@LaunchedEffect
        var last = 0L
        var pace = Pace.Full
        while (true) {
            when (pace) {
                Pace.Stop -> { wake.receive(); last = 0L }
                Pace.Slow -> withTimeoutOrNull(SLOW_MS) { wake.receive() }
                Pace.Full -> {}
            }
            withFrameNanos { now ->
                val dt = if (last == 0L) 1 / 60f else min(LONGEST, (now - last) / 1e9f)
                last = now
                pace = step(dt)
            }
        }
    }
}

/** 멈춘 그림만 그리는가: 동작 줄이기 · 셰이더를 못 쓰는 기기. */
@Composable
internal fun calmLight(shader: LightShader?): Boolean = Cv.reducedMotion || LightDebug.calm || shader == null

@Composable
internal fun rememberLightShader(): LightShader? = if (LightDebug.plain) null else remember { lightShader(LIGHT_SHADER) }

/** 빛 한 장을 닿는 자리에만 칠한다. 좌표는 종이의 왼쪽 위가 (0, 0). */
internal fun DrawScope.drawLight(shader: LightShader, f: LightField, veil: LightVeil, w: Float, h: Float, top: Boolean) {
    f.push(shader, density, veil)
    val brush = shader.brush()
    fun part(x: Float, y: Float, pw: Float, ph: Float) {
        if (pw > 0 && ph > 0) drawRect(brush, Offset(x * density, (if (top) h - y - ph else y) * density), Size(pw * density, ph * density))
    }
    // 이음매가 화소 가운데에 걸리면 겹쳐 진해지므로 화소에 맞춘다
    fun snap(v: Float) = kotlin.math.round(v * density) / density
    val foot = snap(min(f.reach, h))
    part(0f, h - foot, w, foot)
    if (f.side <= 0) return
    val rest = h - foot
    val s = snap(min(f.side, rest))
    part(0f, 0f, w, s)
    val sw = snap(min(f.side, w / 2))
    part(0f, s, sw, rest - s)
    part(w - sw, s, sw, rest - s)
}
