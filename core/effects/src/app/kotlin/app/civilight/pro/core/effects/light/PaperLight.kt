package app.civilight.pro.core.effects.light

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import kotlinx.coroutines.channels.Channel

/**
 * 메인 홈의 종이 바닥에 고인 빛. 앱 껍데기가 하나만 들고 있다.
 * 켜지고 꺼지는 것은 제자리에서 옅어짐뿐이고, 켜 있는 동안 느리게 일렁인다. 시계는 [PaperLightLayer]가 돌린다.
 */
@Stable
class PaperLight internal constructor() {
    private var homeState by mutableStateOf(false)
    private var coveredState by mutableStateOf(false)
    internal val wake = Channel<Unit>(Channel.CONFLATED)

    /** 메인 홈이 보이는가. */
    var home: Boolean
        get() = homeState
        set(on) {
            if (on == homeState) return
            homeState = on
            wake.trySend(Unit)
        }

    /** 다른 빛(웹 연결의 판 · 막대)이 떠 있는가. 빛은 한 화면에 하나라, 그동안 메인 홈의 빛은 꺼진다. */
    var covered: Boolean
        get() = coveredState
        set(on) {
            if (on == coveredState) return
            coveredState = on
            wake.trySend(Unit)
        }

    /** 시작 장면이 걷힐 때 한 번: 이미 켜져 있었더라도 처음부터 옅게 켜진다. [home]이 꺼져 있으면 아무것도 보이지 않는다. */
    fun pour() {
        lit = 0f
        wake.trySend(Unit)
    }

    /** 층이 사라질 때(빛 끔). 다시 켜면 처음처럼 켜진다. */
    internal fun rest() {
        lit = 0f
        pose.a = 0f
        busy = false
    }

    // ── 시계가 옮기는 값 ──
    private var time = 12.0
    /** 켜진 만큼 0–1. 도중에 뒤집혀도 지금 자리에서 되돌아간다. */
    private var lit = 0f

    /** 그리기 단계만 읽는 표시. */
    internal var tick by mutableIntStateOf(0)
    internal var busy by mutableStateOf(false)
        private set
    internal val pose = LightPose().apply { a = 0f }
    internal val now: Double get() = time

    internal fun step(dt: Float, calm: Boolean, still: Boolean): Pace {
        if (!still) time += dt
        val want = if (home && !covered) 1f else 0f
        lit += (want - lit).coerceIn(-dt / FADE, dt / FADE)
        pose.a = smooth(0f, 1f, lit)
        tick++
        busy = lit != want
        return when { busy -> Pace.Full; lit > 0f && !calm && !still -> Pace.Slow; else -> Pace.Stop }
    }

    private companion object {
        /** 켜지고 꺼지는 시간(초). */
        const val FADE = .3f
    }
}

@Composable
fun rememberPaperLight(): PaperLight = remember { PaperLight() }

val LocalPaperLight: ProvidableCompositionLocal<PaperLight?> = staticCompositionLocalOf { null }

/** 빛이 닿는 바닥의 띠. 이만큼만 층을 따로 두어, 화면의 나머지를 다시 그리지 않는다. */
private val Foot = 236.dp

/** 종이 바탕 바로 위, 글 아래에 그린다. 누름을 가로채지 않는다. [corner] = 종이의 둥글기(펼친 화면 20, 접은 화면 0). */
@Composable
fun PaperLightLayer(light: PaperLight, corner: Dp, modifier: Modifier = Modifier) {
    val palette = LocalLightPalette.current ?: return
    val dark = Cv.colors.dark
    val shader = rememberLightShader()
    val calm = calmLight(shader)
    val saving = rememberPowerSaving()
    val density = LocalDensity.current.density
    var paper by remember { mutableStateOf(IntSize.Zero) }
    val field = remember { LightField() }
    val veil = remember(palette, dark) { LightVeil(64f, LightVeil.cap(palette, dark), LightVeil.foot(palette, dark), link = false) }
    val still = if (shader == null) rememberStill(palette, dark, 12.0, 1f, { paper }) { veil } else null
    LightClock(light.wake, light, calm, saving, palette, dark, LightDebug.time) { dt -> light.step(dt, calm, saving || LightDebug.time != null) }
    DisposableEffect(light) { onDispose { light.rest() } }
    Box(modifier.onSizeChanged { paper = it }) {
        Spacer(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Foot).lightRate(if (light.busy) 120 else 30)
                .clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner)).drawBehind {
                    val u = light.pose
                    val w = paper.width / density
                    val h = paper.height / density
                    if (light.tick < 0 || u.a < .01f || w <= 0 || h <= 0) return@drawBehind
                    translate(top = size.height - paper.height) {
                        if (shader == null) { still?.value?.let { drawStill(it, w, h, u.a) }; return@translate }
                        field.frame(w, h, LightDebug.time?.toDouble() ?: if (calm) 12.0 else light.now, dark, palette, u)
                        drawLight(shader, field, veil, w, h)
                    }
                },
        )
    }
}
