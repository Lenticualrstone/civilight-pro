package app.civilight.pro.core.effects.light

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 종이 한 장(접은 화면은 화면 전체)의 둘레를 타는 빛. 앱 껍데기가 하나만 들고 있다.
 * 부르는 쪽은 뜻만 전하고, 움직임은 [PaperLightLayer]의 시계가 잇는다. 도중에 바뀌면 지금 자리에서 이어진다.
 */
@Stable
class PaperLight internal constructor() {
    private var homeState by mutableStateOf(false)
    private var coveredState by mutableStateOf(false)
    internal val wake = Channel<Unit>(Channel.CONFLATED)
    /** 움직이는 빛을 그리는 층이 있는가. 없으면(빛 끔 · 동작 줄이기) 부름을 흘려보낸다. 나중에 켰을 때 지난 진입이 되살아나지 않게. */
    private var live = false

    /** 메인 홈이 보이는가. 켜지고 꺼지는 것은 0.3초 안팎으로 이어진다. */
    var home: Boolean
        get() = homeState
        set(on) {
            if (on == homeState) return
            homeState = on
            if (on && goal == 1f && !held) goal = 0f   // 들어가던 도중에 돌아옴: 온 길로
            wake.trySend(Unit)
        }

    /** 다른 빛(웹 연결의 판 · 막대)이 떠 있는가. 빛은 한 화면에 하나라, 그동안 메인 홈의 빛은 꺼지고 진입 · 돌아오기를 흘려보낸다. */
    var covered: Boolean
        get() = coveredState
        set(on) {
            if (on == coveredState) return
            coveredState = on
            wake.trySend(Unit)
        }

    /** 시작 장면의 빛방울이 바닥에 닿은 순간 한 번: 가운데에서 솟아 양쪽으로 번져 메인 홈의 빛이 된다. 다음에 [home]을 켠다. */
    fun pour() {
        if (!live || covered) return
        poured = 0f
        lit = 1f
        litV = 0f
        wake.trySend(Unit)
    }

    /** 프로젝트로 들어갈 때 한 번. [x] = 누른 자리의 가로 0–1. 부르면 바로 돌아온다. */
    fun enter(x: Float) {
        if (!live || covered) return
        tapAt = x.coerceIn(0f, 1f)
        if (swell < .05f) spot = tapAt
        tap = 1f
        held = false
        goal = 1f
        wake.trySend(Unit)
    }

    /** 원고 스크롤: 매 프레임의 속도(px/s, 아래로 내리면 +). 0이 이어지면 스스로 사라진다. */
    fun scroll(velocity: Float) {
        if (!live) return
        raw = velocity
        rawAge = 0f
        if (velocity != 0f) wake.trySend(Unit)
    }

    /** 프로젝트에서 메인 홈으로 돌아올 때(선택): 빛이 위에서 온 길로 내려와 바닥에 고인다. 부르지 않으면 [home]만으로 켜진다. */
    fun back() {
        if (!live || covered && !held) return
        if (!held && way <= 0f && lit < .01f) { way = 1f; lit = 1f; litV = 0f }
        held = false
        goal = 0f
        wake.trySend(Unit)
    }

    /** 뒤로 가기를 미는 동안(선택): 민 만큼([progress] 0–1) 빛이 거꾸로 내려온다. 손을 떼면 [back] 또는 [stay]. */
    fun pull(progress: Float) {
        if (!live || covered && !held) return
        held = true
        way = 1f - progress.coerceIn(0f, 1f)
        wayV = 0f
        lit = 1f
        litV = 0f
        wake.trySend(Unit)
    }

    /** 밀다가 그만둠: 빛이 다시 위로 올라가 사라진다. 밀지 않았으면 아무 일도 없다. */
    fun stay() {
        if (!live || !held) return
        held = false
        goal = 1f
        wake.trySend(Unit)
    }

    /** 스크롤이 끝에 부딪힘. [speed] = 그때의 속도(px/s, 아래쪽 끝이면 +). */
    internal fun hit(speed: Float) {
        if (!live) return
        bump = speed
        wake.trySend(Unit)
    }

    /** 층이 사라질 때(빛 끔). 남은 움직임을 비워, 다시 켜면 처음처럼 켜진다. */
    internal fun rest() {
        live = false
        lit = 0f; litV = 0f; way = 0f; wayV = 0f; goal = 0f; held = false
        tap = 0f; swell = 0f; poured = -1f; raw = 0f; bump = 0f; speed = 0f; down = 0f; up = 0f; gate = 1f
        count = 0
        busy = false
    }

    // ── 시계가 옮기는 값 ──
    private var time = 12.0
    private var lit = 0f
    private var litV = 0f
    private var way = 0f
    private var wayV = 0f
    private var goal = 0f
    private var held = false
    private var tap = 0f
    private var tapAt = .5f
    /** 누른 자리의 솟음과 그 자리. 누름을 0.1초 안에 따라가, 한 장면에 툭 솟거나 옆으로 튀지 않는다. */
    private var swell = 0f
    private var spot = .5f
    /** 빛방울이 닿은 뒤 지난 시간(초). 음수면 다 번졌다. */
    private var poured = -1f
    private var raw = 0f
    private var rawAge = 1f
    private var bump = 0f
    private var speed = 0f
    private var down = 0f
    private var up = 0f
    private var gate = 1f

    /** 그리기 단계만 읽는 표시: 바닥의 띠 · 둘레. */
    internal var footTick by mutableIntStateOf(0)
    internal var rimTick by mutableIntStateOf(0)
    internal var busy by mutableStateOf(false)
        private set
    private var rimOn = false

    /** 이번 장면의 빛(많아야 셋: 홈 · 아래의 스크롤 · 위의 스크롤). */
    internal val poses = Array(3) { LightPose() }
    internal var count = 0
        private set
    internal var clear = 64f
        private set
    internal val now: Double get() = LightDebug.time?.toDouble() ?: time

    internal fun step(dt: Float, density: Float, calm: Boolean, still: Boolean): Pace {
        if (!still) time += dt
        live = !calm
        tap *= exp(-dt * 3.2f)
        swell += (tap - swell) * (1 - exp(-dt * 32))
        spot += (tapAt - spot) * (1 - exp(-dt * 20))
        flow(dt, density)
        if (calm) { way = 0f; wayV = 0f; goal = 0f; held = false; poured = -1f }
        if (poured >= 0f) { poured += dt; if (poured > POUR) poured = -1f }
        // 바닥의 빛: 0.3초 안팎으로 켜지고 꺼짐
        val want = if (home && !covered || poured in 0f..SPREAD || held || goal == 1f || way > 0f) 1f else 0f
        for (i in 0 until 4) { val h = dt / 4; litV += ((want - lit) * LIT - 2 * sqrt(LIT) * litV) * h; lit += litV * h }
        if (abs(want - lit) < .004f && abs(litV) < .05f) { lit = want; litV = 0f }
        // 진입: 목표를 도중에 바꿔도 지금 자리 · 지금 속도에서 이어진다
        if (!held && way != goal) {
            for (i in 0 until 4) { val h = dt / 4; wayV += ((goal - way) * WAY - 2 * sqrt(WAY) * wayV) * h; way += wayV * h }
            if (goal == 0f && abs(way) < .0015f && abs(wayV) < .02f) { way = 0f; wayV = 0f }
        }
        if (!held && goal == 1f && way > .985f) { way = 0f; wayV = 0f; goal = 0f; lit = 0f; litV = 0f; tap = 0f; swell = 0f }
        val r = (LightDebug.way ?: way).coerceIn(0f, 1f)
        gate += ((if (r < .02f) 1f else 0f) - gate) * min(1f, dt * 10)
        pose(r, calm)
        val rolling = !calm && (down > .004f || up > .004f || abs(speed) > 20)
        val moving = lit != want || poured >= 0f || way > 0f || goal == 1f || rolling || (max(tap, swell) > .02f && !calm && lit > 0f)
        busy = moving
        return when { moving -> Pace.Full; lit > 0f && !calm && !still -> Pace.Slow; else -> Pace.Stop }
    }

    /** 이번 장면에 그릴 빛들. */
    private fun pose(r: Float, calm: Boolean) {
        count = 0
        var rim = false
        val shown = if (LightDebug.way != null) 1f else lit
        if (shown > .01f && r < .999f) poses[count++].run {
            reset()
            a = shown * (1 - smooth(.82f, 1f, r))
            if (!calm) {
                k = 1 - .85f * (1 - shown)
                lv = .12f * min(1f, down + up)
                bx = spot
                ba = .9f * swell * (1 - smooth(0f, .3f, r))
                if (poured >= 0f) {
                    val p = Spread.transform((poured / SPREAD).coerceAtMost(1f))
                    val drop = 1.1f * exp(-poured * 4.2f)
                    open = .2f + 1.05f * p
                    a *= min(1f, .5f + p)
                    if (drop > ba) { ba = drop; bx = .5f; bw = .16f + .2f * p }
                }
                mv = smooth(0f, .3f, r)
                head = r + .34f
                tail = r * 1.45f - .52f
                rim = mv > 0
            }
        }
        // 글이 바닥에 나타나기 전에 가림을 내린다. 스크롤만 있을 때는 바닥에 낮게
        clear = mix(20f, 64f, shown) - 112 * smooth(.06f, .34f, r)
        if (!calm) for (n in 0..1) {
            val g = (if (n == 0) down else up) * gate * (1 - .1f * shown)
            if (g <= .02f) continue
            poses[count++].run { reset(); top = n == 1; loc = 1f; lv = .3f * g; head = .24f + .5f * g; a = smooth(0f, .3f, g) }
            rim = true
        }
        footTick++
        if (rim || rimOn) rimTick++
        rimOn = rim
    }

    /** 속도에서 방향과 세기를 뽑는다: 켜질 때 0.1초, 꺼질 때 0.6초. */
    private fun flow(dt: Float, density: Float) {
        LightDebug.roll?.let { down = max(0f, it); up = max(0f, -it); return }
        rawAge += dt
        val v = if (rawAge > .06f) 0f else raw / density
        speed += (v - speed) * min(1f, dt * (if (abs(v) > abs(speed)) 16f else 7f))
        val g = min(1f, abs(speed) / FASTEST)
        down = ease(down, if (speed > 0) g else 0f, dt)
        up = ease(up, if (speed < 0) g else 0f, dt)
        if (bump == 0f) return
        val b = .55f + .45f * min(1f, abs(bump) / density / 2600)
        if (bump > 0) down = max(down, b) else up = max(up, b)
        bump = 0f
    }

    private fun ease(m: Float, to: Float, dt: Float): Float {
        val n = m + (to - m) * min(1f, dt * (if (to > m) 14f else 3.2f))
        return if (to == 0f && n < .004f) 0f else n
    }

    private companion object {
        const val LIT = 200f
        const val WAY = 26f
        /** 빛방울이 폭 전체로 번지는 시간 · 솟음까지 가라앉는 시간(초). */
        const val SPREAD = .46f
        const val POUR = 1.3f
        val Spread = CubicBezierEasing(.16f, 1f, .3f, 1f)
        /** 가장 밝아지는 속도(dp/s). */
        const val FASTEST = 1900f
    }
}

@Composable
fun rememberPaperLight(): PaperLight = remember { PaperLight() }

val LocalPaperLight: ProvidableCompositionLocal<PaperLight?> = staticCompositionLocalOf { null }

/** 쉬는 빛이 닿는 바닥의 띠. 이만큼만 층을 따로 두어, 쉴 때는 화면의 나머지를 다시 그리지 않는다. */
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
    val still = if (shader == null) rememberStill(palette, dark, 12.0, 1f, { paper }) { LightVeil(64f, veil.cap, veil.foot, link = false) } else null
    LightClock(light.wake, light, density, calm, saving, palette, dark, LightDebug.way, LightDebug.roll, LightDebug.time) { dt ->
        light.step(dt, density, calm, saving || LightDebug.time != null)
    }
    DisposableEffect(light) { onDispose { light.rest() } }
    fun DrawScope.paint(from: Float) {
        val w = paper.width / density
        val h = paper.height / density
        if (w <= 0 || h <= 0) return
        veil.z = light.clear
        translate(top = -from) {
            for (i in 0 until light.count) {
                val u = light.poses[i]
                if (u.a < .01f) continue
                if (shader == null) { still?.value?.let { drawStill(it, w, h, u.a) }; continue }
                field.frame(w, h, if (calm) LightDebug.time?.toDouble() ?: 12.0 else light.now, dark, palette, u)
                drawLight(shader, field, veil, w, h, u.top)
            }
        }
    }
    Box(modifier.onSizeChanged { paper = it }) {
        Spacer(Modifier.fillMaxSize().padding(bottom = Foot).lightRate(120).clip(RoundedCornerShape(topStart = corner, topEnd = corner)).drawBehind {
            if (light.rimTick >= 0) paint(0f)
        })
        Spacer(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Foot).lightRate(if (light.busy) 120 else 30)
                .clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
                .drawBehind { if (light.footTick >= 0) paint(paper.height - size.height) },
        )
    }
}

/**
 * LazyListState · ScrollState(· LazyGridState)의 움직임을 LocalPaperLight에 전한다. 글자를 넣는 동안(자판이 올라온 동안)에는 전하지 않는다.
 * [trail]을 주면 블록이 늦게 따라오는 손맛도 함께 움직인다(빛을 꺼도 남는다). 동작 줄이기에서는 둘 다 없다.
 */
@Composable
fun ScrollLight(state: ScrollableState, trail: ScrollTrail? = null) {
    val light = LocalPaperLight.current?.takeIf { LocalLightPalette.current != null }
    if (light == null && trail == null || Cv.reducedMotion) return
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    LaunchedEffect(state, light, trail, density) {
        try {
            snapshotFlow { state.isScrollInProgress }.collect { on ->
                if (!on) return@collect
                val seen = Track(state)
                var last = 0L
                var speed = 0f
                var quiet = 0   // 끝에 닿은 장면은 스크롤이 끝난 다음에야 보이므로 몇 장 더 잰다
                while (quiet < 3 || trail?.moving == true) withFrameNanos { now ->
                    quiet = if (state.isScrollInProgress) 0 else quiet + 1
                    val v = seen.moved() * 1e9f / max(1L, now - last)
                    if (last != 0L) {
                        val typing = ime.getBottom(density) > 0
                        trail?.step(if (typing) 0f else v / density.density, min(.05f, (now - last) / 1e9f))
                        if (light != null && !typing) {
                            val end = v != 0f && speed * v > 0 && abs(speed) > 500 * density.density && !(if (v > 0) state.canScrollForward else state.canScrollBackward)
                            if (end) light.hit(speed)
                            light.scroll(v)
                            speed = v
                        }
                    }
                    last = now
                }
            }
        } finally { trail?.rest() }
    }
}

/** 지난 장면에서 얼마나 움직였나(px, 아래로 내리면 +). 목록은 두 장면에 모두 보이는 같은 줄의 자리로 잰다. 배열을 다시 써서 장면마다 새로 만드는 것이 없다. */
private class Track(private val state: ScrollableState) {
    private class Seen { var keys = arrayOfNulls<Any>(48); var at = IntArray(48); var n = 0 }

    private var offset = (state as? ScrollState)?.value ?: 0
    private var last = Seen()
    private var next = Seen()

    init { moved() }

    fun moved(): Float {
        if (state is ScrollState) return (state.value - offset).toFloat().also { offset = state.value }
        next.n = 0
        when (state) {
            is LazyListState -> state.layoutInfo.visibleItemsInfo.let { for (i in it.indices) see(it[i].key, it[i].offset) }
            is LazyGridState -> state.layoutInfo.visibleItemsInfo.let { for (i in it.indices) see(it[i].key, it[i].offset.y) }
        }
        var delta = 0
        search@ for (i in 0 until next.n) for (j in 0 until last.n) if (next.keys[i] == last.keys[j]) { delta = last.at[j] - next.at[i]; break@search }
        val old = last
        last = next
        next = old
        return delta.toFloat()
    }

    private fun see(key: Any, y: Int) {
        val s = next
        if (s.n == s.at.size) return   // 한 화면에 이보다 많은 줄은 재는 데 필요 없다
        s.keys[s.n] = key
        s.at[s.n++] = y
    }
}
