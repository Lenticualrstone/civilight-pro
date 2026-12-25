package app.civilight.pro.core.effects.light

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.designsystem.Cv
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** 웹 연결의 단계: 꺼짐 · 찾는 중(좌우로 훑음) · 확인(잔잔히) · 연결하는 중(양옆으로 오름) · 편집 중(한 바퀴 돌고 낮게) · 실패(꺼짐). */
enum class LinkGlow { Off, Find, Ask, Join, Live, Fail }

/** 단계마다 갈 곳: 켜짐 · 키 · 솟음 · 훑음 · 양옆으로 오른 만큼. */
private fun goal(g: LinkGlow): FloatArray = when (g) {
    LinkGlow.Off, LinkGlow.Fail -> floatArrayOf(0f, .3f, 0f, 0f, 0f)
    LinkGlow.Find -> floatArrayOf(1f, .9f, 0f, 1f, 0f)
    LinkGlow.Ask -> floatArrayOf(1f, .62f, 0f, 0f, 0f)
    LinkGlow.Join -> floatArrayOf(1f, 1f, .14f, 0f, 1f)
    LinkGlow.Live -> floatArrayOf(1f, .5f, 0f, 0f, 0f)
}

/** 멈춘 그림의 키(편집 중과 같은 낮은 빛). 단계마다 다르면 움직임 없이 툭 바뀌므로 하나만 쓴다. */
private const val CALM = .5f

/** 따라가는 빠르기: 커질 때 · 작아질 때. */
private val Rising = floatArrayOf(9f, 7f, 6f, 5f, 2.4f)
private val Falling = floatArrayOf(5f, 3.4f, 3f, 4f, 14f)

/** 지수로 따라가므로 단계가 도중에 바뀌어도 이어진다. */
@Stable
private class LinkState {
    val wake = Channel<Unit>(Channel.CONFLATED)
    val v = floatArrayOf(0f, .3f, 0f, 0f, 0f)
    var glow = LinkGlow.Off
        private set
    private var to = goal(LinkGlow.Off)
    private var sweep = 0f
    private var ring = 2f
    var time = 6.0
        private set
    var tick by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
    /** 판의 높이(dp). */
    var tall = 240f
    val poses = Array(2) { LightPose() }
    var count = 0

    fun go(g: LinkGlow) {
        if (g == glow) return
        if (g == LinkGlow.Live && glow == LinkGlow.Join) ring = 0f
        glow = g
        to = goal(g)
        wake.trySend(Unit)
    }

    fun step(dt: Float, calm: Boolean, still: Boolean): Pace {
        if (!still) time += dt
        var far = false
        for (i in v.indices) {
            val target = if (!calm || i == 0) to[i] else if (i == 1) CALM else 0f
            v[i] += (target - v[i]) * (1 - exp(-dt * (if (target > v[i]) Rising[i] else Falling[i])))
            if (calm && i > 0) v[i] = target
            if (abs(target - v[i]) < .003f) v[i] = target else far = true
        }
        sweep = if (v[3] > .01f) sweep + dt * 1.5f else 0f
        if (ring < 1.02f) ring = if (calm) 2f else ring + 1.35f * dt
        count = 0
        if (v[0] > .01f) poses[count++].run {
            reset()
            a = v[0]; k = v[1]; lv = v[2]
            bx = .5f + .36f * sin(sweep); bw = .17f; ba = .8f * v[3]
            // 시안은 머리를 .24에서 밀어 올려 첫 순간에 바닥 양끝이 꺼진다. 머리는 두고 둘레로 잇는 만큼을 늘린다
            // 얇은 막대에서는 위아래가 맞닿아 둘레로 이을 자리가 없으므로 줄어들기 전에 푼다
            loc = smooth(0f, .8f, v[4]) * smooth(110f, 230f, tall); head = .54f
        }
        val lap = LightDebug.way ?: ring
        if (lap < 1) poses[count++].run { reset(); loc = 1f; head = lap + .34f; tail = lap * 1.45f - .52f; a = 1 - smooth(.82f, 1f, lap) }
        tick++
        busy = far || ring < 1 || (!calm && glow == LinkGlow.Find)
        return when { busy -> Pace.Full; count > 0 && !calm && !still -> Pace.Slow; else -> Pace.Stop }
    }
}

/**
 * 연결 막대 · 판의 바탕에 깔리는 빛. 모양([shape])대로 잘린다. 크기가 바뀌는 동안(판 → 막대)에도 이어진다.
 * 막대(높이 64)에서는 글이 바닥까지 놓이므로 본문 색 글만 둔다.
 */
@Composable
fun LinkLight(glow: LinkGlow, shape: Shape, modifier: Modifier = Modifier) {
    val palette = LocalLightPalette.current ?: return
    val dark = Cv.colors.dark
    val shader = rememberLightShader()
    val calm = calmLight(shader)
    val saving = rememberPowerSaving()
    val link = remember { LinkState() }
    val density = LocalDensity.current.density
    val field = remember { LightField() }
    LaunchedEffect(glow) { link.go(glow) }
    val veil = remember(palette, dark) { LightVeil(32f, LightVeil.cap(palette, dark), LightVeil.foot(palette, dark), link = true) }
    // 판(240 이상)에서는 버튼 줄까지, 막대(64)에서는 온통
    fun thin(h: Float) = ((240 - h) / 176).coerceIn(0f, 1f)
    fun LightVeil.fit(h: Float) = apply { z = 32 + 32 * thin(h); ramp = 14 - 8 * thin(h); base = 1 + (foot - 1) * .8f * thin(h) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val still = if (shader == null) rememberStill(palette, dark, 6.0, CALM, { box }) { h -> LightVeil(32f, veil.cap, veil.foot, link = true).fit(h) } else null
    LightClock(link.wake, calm, saving, palette, dark, LightDebug.time, LightDebug.way) { dt -> link.step(dt, calm, saving || LightDebug.time != null) }
    Spacer(
        modifier.onSizeChanged { box = it; link.tall = it.height / density }.lightRate(if (link.busy) 120 else 30).clip(shape).drawBehind {
            if (link.tick < 0) return@drawBehind
            val w = size.width / density
            val h = size.height / density
            veil.fit(h)
            for (i in 0 until link.count) {
                val u = link.poses[i]
                if (shader == null) { still?.value?.let { drawStill(it, w, h, u.a) }; continue }
                field.frame(w, h, LightDebug.time?.toDouble() ?: if (calm) 6.0 else link.time, dark, palette, u)
                drawLight(shader, field, veil, w, h, u.top)
            }
        },
    )
}
