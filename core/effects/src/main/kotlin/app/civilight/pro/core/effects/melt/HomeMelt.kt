package app.civilight.pro.core.effects.melt

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.Ease
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.effects.card.BackFallback
import app.civilight.pro.core.effects.card.CardLayer
import app.civilight.pro.core.effects.card.DevelopFrameState
import app.civilight.pro.core.effects.card.preparePicture
import app.civilight.pro.core.effects.card.rememberDevelopFrameState
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassFallback
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassSim
import app.civilight.pro.core.effects.hourglass.HourglassSlot
import app.civilight.pro.core.effects.hourglass.HourglassStageState
import app.civilight.pro.core.effects.hourglass.rememberHourglassStageState
import app.civilight.pro.core.effects.liquid.LiqOverlay
import app.civilight.pro.core.effects.liquid.LiqParts
import app.civilight.pro.core.effects.liquid.rememberRunClock
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.seg as sg
import app.civilight.pro.core.effects.stage.Lq3Stage
import app.civilight.pro.core.effects.stage.StageRole
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private val NoTilt: () -> Offset = { Offset.Zero }

/** 홈 무대 보기 — 모래시계 · 현상 액자(core:model의 HomeView와 같은 뜻, 효과 모듈은 모델을 모름). */
enum class HomeStageView { Hourglass, Frame }

private fun sgm(x: Float, a: Float, b: Float): Float { val t = clamp01((x - a) / (b - a)); return t * t * (3 - 2 * t) }
private fun sm5(x: Float) = x * x * x * (x * (x * 6 - 15) + 10)

// ───────────────────────── ② 보기 바꾸기 「녹아 다시 굳음」 ─────────────────────────

/**
 * 홈 무대(두 보기를 한 무대로). [view]가 바뀌면 「녹아 다시 굳음」으로 잇는다(원본 9판 보충, 사용자 「이대로」):
 * 모래시계 → 액자 1000ms = 녹기 420 · 퍼짐 260 · 굳음 320(시간은 선형, 구간마다 부드러운 곡선), 액자 → 모래시계 800ms(같은 길 거꾸로).
 * 다 굳을 무렵 판이 맑아지며 카드 그림판으로 넘어가는 마지막 교차는 원본과 같다. 동작 줄이기면 바로 바뀜.
 * [lit]은 0‥1(끝 칸으로 넘길수록 빛이 꺼짐), [coverNext] · [coverMix]는 넘기는 동안 다음 표지와 섞기.
 * [tilt]는 그릴 때만 부른다(센서 값이 바뀌어도 무대를 다시 구성하지 않음 — `rememberDeviceTilt`의 State를 `{ state.value }`로).
 * 모래시계 · 뒤 무대 · 카드가 한 셰이더 무대를 나눠 써서 녹는 중에 무대를 새로 만들지 않는다.
 */
@Composable
fun HomeStage(
    view: HomeStageView,
    modifier: Modifier = Modifier,
    colors: HourglassColors = HourglassColors.Default,
    tilt: () -> Offset = NoTilt,
    quality: EffectQuality = EffectQuality.High,
    lit: Float = 1f,
    reducedMotion: Boolean = rememberReducedMotion(),
    hourglass: HourglassStageState = rememberHourglassStageState(),
    frame: DevelopFrameState = rememberDevelopFrameState(),
    layout: HourglassLayout = HourglassLayout.Cover,
    cover: ImageBitmap? = null,
    icon: ImageBitmap? = null,
    focus: HourglassSlot? = null,
    coverNext: ImageBitmap? = null,
    coverMix: Float = 0f,
) {
    val litF = lit.coerceIn(0f, 1f)
    val litOn = litF > .02f
    val target = if (view == HomeStageView.Frame) 1f else 0f
    val flipState = remember { mutableFloatStateOf(target) }
    val from = remember { mutableFloatStateOf(target) }
    val at = remember { mutableLongStateOf(-1L) }
    LaunchedEffect(target, reducedMotion) {
        if (flipState.floatValue == target) return@LaunchedEffect
        if (reducedMotion) { flipState.floatValue = target; return@LaunchedEffect }
        from.floatValue = flipState.floatValue; at.longValue = SystemClock.uptimeMillis()
        val dur = if (target > from.floatValue) 1000L else 800L
        delay((dur * kotlin.math.abs(target - from.floatValue)).toLong() + 32)
        while (EffectsDebug.freezeProgress.value != null) delay(100)   // 디버그 진행 멈춤 동안은 중간에 머묾
        flipState.floatValue = target; at.longValue = -1L
    }
    val clock = rememberRunClock(at.longValue >= 0)
    val transitionFps = LocalEffectsPacing.current.transitionFps
    fun flipAt(now: Long): Float {
        if (at.longValue < 0) return flipState.floatValue
        EffectsDebug.freezeProgress.value?.let { return from.floatValue + (target - from.floatValue) * it }
        val dur = if (target > from.floatValue) 1000f else 800f
        val u = clamp01((now - at.longValue) / dur)
        return from.floatValue + (target - from.floatValue) * min(1f, u / kotlin.math.abs(target - from.floatValue).coerceAtLeast(1e-3f))
    }
    val sim = remember { HourglassSim() }
    val picA = remember(cover, icon, litOn) { preparePicture(cover, icon, litOn) }
    val picB = remember(coverNext, icon, litOn) { coverNext?.let { preparePicture(it, icon, litOn) } }
    val melting = at.longValue >= 0
    Box(modifier) {
        // 녹는 동안은 재지 않고(칸은 그대로) 「전환 주사율」로 그린다.
        Lq3Stage(Modifier.fillMaxSize(), "홈 무대", quality, reducedMotion && !melting, layout.pixelBudget,
            fallback = { if (flipState.floatValue < .5f) HourglassFallback(it, colors, litF) else BackFallback(it, colors, litF) },
            measure = !melting, fps = if (melting) transitionFps else null) { f, now, wDp, hDp, q ->
            sim.nudgeAt = hourglass.nudgeAt.toDouble()
            val fl = flipAt(clock.value)
            // 기울기는 지켜보지 않고 읽는다 — 센서 값마다 다시 그리면 그리는 횟수 상한이 깨짐(무대 시계가 다시 그림).
            val tl = Snapshot.withoutReadObservation { tilt() }
            sim.build(f, now, wDp, hDp, colors, litF, tl.x, tl.y, q, reducedMotion, layout.areaFraction, layout.areaCenter, layout.sizeScale,
                flip = fl, cardScale = layout.cardScale)
            if (fl <= 0f) HourglassSim.focus(f, focus, now, reducedMotion)
        }
        val fl = flipAt(clock.value)
        val hard = if (reducedMotion) (if (fl > .5f) 1f else 0f) else sgm(fl, .68f, 1f)
        CardLayer(Modifier.fillMaxSize(), picA, picB, coverMix, colors, tilt, quality, reducedMotion, frame, layout, hardness = hard)
    }
}

// ───────────────────────── ① 홈 「열기」 녹음 ─────────────────────────

/** 「열기」를 누른 순간 무대의 상태. */
@Immutable
data class HomeOpenSnapshot(
    val view: HomeStageView,
    val colors: HourglassColors,
    val tilt: Offset = Offset.Zero,
    val cover: ImageBitmap? = null,
    val layout: HourglassLayout = HourglassLayout.Cover,
    /** 무대 사각형(덮개 좌표계 px, 덮개 = 앱 창 전체). null이면 화면 전체가 무대. 펼친 화면 · 「무대 안」에서 쓴다. */
    val stage: Rect? = null,
)

/**
 * 홈 「열기」 녹음 상태. [open] 홈 → 개요 1800ms(품질 낮음 = 물결 세 박자 960ms), [close] 개요 → 홈 1500ms(낮음 700ms).
 * [uiAlpha] = 홈 글자 · 단추 투명도(녹기 시작과 함께 옅어짐). [hurry] = 녹는 동안 다시 누름 → 남은 녹기(.39까지)를 3배 빠르게.
 */
@Stable
class HomeOpenMeltState {
    internal var snapshot by mutableStateOf<HomeOpenSnapshot?>(null)
    internal var reverse by mutableStateOf(false)
    internal var startAt by mutableLongStateOf(-1L)
    internal var lowQ by mutableStateOf(false)
    // 빨리 감기: 누른 시각 · 그때 진행
    internal var ffAt = -1L; internal var ffFrom = 0f
    var running by mutableStateOf(false); internal set
    /** 돌아오기(개요 → 홈) 중인지 — onCovered에서 어느 쪽으로 바꿀지 가를 때. */
    val isClosing: Boolean get() = reverse
    internal var progressNow by mutableFloatStateOf(0f)

    /** 홈 UI(글자 · 단추) 투명도 — 1 − 부드러운(진행 .02 → .26). 물결 대안 · 동작 줄이기에서는 늘 1. */
    val uiAlpha: Float get() = if (!running || lowQ) 1f else 1f - sg(progressNow, .02f, .26f)

    fun open(from: HomeOpenSnapshot) { snapshot = from; reverse = false; ffAt = -1; startAt = SystemClock.uptimeMillis(); running = true }
    fun close(from: HomeOpenSnapshot) { snapshot = from; reverse = true; ffAt = -1; startAt = SystemClock.uptimeMillis(); running = true }
    fun hurry() {
        if (!running || reverse || lowQ || ffAt >= 0) return
        val t = progressNow; if (t >= .39f) return
        ffFrom = t; ffAt = SystemClock.uptimeMillis()
    }

    internal fun durMs() = when { lowQ && !reverse -> 960; lowQ -> 700; !reverse -> 1800; else -> 1500 }
    /** 선형 진행 0‥1(거꾸로면 1 → 0). 빨리 감기 반영(원본 TR ff). */
    internal fun t(now: Long): Float {
        EffectsDebug.freezeProgress.value?.let { return it }
        val d = durMs().toFloat()
        if (ffAt >= 0) {
            val dt = now - ffAt; val dR = (.39f - ffFrom) * d / 3f
            return clamp01(if (dt < dR) ffFrom + dt * 3f / d else .39f + (dt - dR) / d)
        }
        val u = clamp01((now - startAt) / d)
        return if (reverse) 1 - u else u
    }
}

@Composable
fun rememberHomeOpenMeltState(): HomeOpenMeltState = remember { HomeOpenMeltState() }

/** 화면이 다 덮였다고 보는 진행(앞으로는 넘으면, 거꾸로는 내려가면 [HomeOpenMelt]의 onCovered). */
private const val COVER_AT = .78f
private const val COVER_AT_WAVE = .43f

/**
 * 홈 「열기」 녹음 덮개(원본 9판 보충 3 TR.hmopen, 사용자 「이대로 넣기」). 화면 전체에, 홈 · 개요보다 위에 둔다.
 *
 * 앞으로(1800ms): ① 녹기 0–850ms — 모래시계가 위에서부터 무르게 처지고 줄기 다섯이 덩이 겉을 타고 흘러내림(위가 굵고 끝에 방울, 시작 시각이 제각각),
 * 받침 바닥(옅은 바닥 빛 · 맞닿은 그림자 · 되비침)이 함께 나타남, 첫 1/3 동안 카메라 기울기가 풀림, 기운 채 눌렀으면 170ms 안에 곧게 섬
 * → ② 퍼짐 700–1260ms — 웅덩이가 퍼지며 카메라가 내려다봐 막이 화면을 덮음 → 덮인 채 너울 1150–1510ms(짧은 물결 여럿이 엇갈림)
 * → [onCovered](여기서 개요로 이동) → ③ 밀려 올라감 1400–1800ms — 막의 끝이 둥글게 말리며 올라가고 그 아래로 개요가 드러남 → [onFinished].
 * 하나의 3D 무대 셰이더 · 거리장 하나로 끝까지 이어짐(따로 만든 물체 · 교차 페이드 없음).
 * 거꾸로(1500ms) = 같은 길을 되감음: 위에서 막이 내려와 덮고 → [onCovered](여기서 홈으로) → 모여 모래시계로 굳음 → [onFinished].
 * 현상 액자 보기에서 열면(시안 없음): 「녹아 다시 굳음」의 녹기 절반(카드 → 덩이) 뒤 같은 퍼짐 · 덮음 · 밀려 올라감으로 근사.
 * [HomeOpenSnapshot.stage]를 주면 그 사각형 안에서 녹기 시작해 퍼짐 동안 화면 전체로 넓어짐(근사 — 시안은 화면 전체 무대만 있음).
 * 품질 낮음 = 장 넘기기 물결 세 박자(960 · 700ms). 동작 줄이기 = 그리지 않고 [onCovered] 뒤 150ms에 [onFinished](부르는 쪽 기본 교차 페이드).
 */
@Composable
fun HomeOpenMelt(
    state: HomeOpenMeltState,
    modifier: Modifier = Modifier,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
    onCovered: () -> Unit,
    onFinished: () -> Unit,
) {
    val covered = rememberUpdatedState(onCovered); val finished = rememberUpdatedState(onFinished)
    val clock = rememberRunClock(state.running && !reducedMotion)
    // 시작할 때 한 번 정함 — 품질 낮음이거나 3D 무대를 못 쓰면 물결 대안(첫 프레임부터)
    val low = remember(state.startAt) { quality == EffectQuality.Low || android.os.Build.VERSION.SDK_INT < 33 || EffectsDebug.forceFallback.value }
    LaunchedEffect(state.startAt, reducedMotion) {
        state.lowQ = low
        if (!state.running) return@LaunchedEffect
        if (reducedMotion) { covered.value(); delay(150); state.running = false; finished.value(); return@LaunchedEffect }
        val cAt = if (state.lowQ) COVER_AT_WAVE else COVER_AT
        var sent = false
        while (true) {
            delay(16)
            val t = state.t(SystemClock.uptimeMillis())
            if (!sent && (if (state.reverse) t <= cAt else t >= cAt)) { sent = true; covered.value() }
            if (if (state.reverse) t <= 0f else t >= 1f) break
        }
        if (!sent) covered.value()
        state.running = false; finished.value()
    }
    val snap = state.snapshot
    val frozen = EffectsDebug.freezeProgress.value != null
    if ((!state.running && !frozen) || snap == null || reducedMotion) return
    if (low) { WaveCover(modifier, state, quality, clock.value); return }
    val sim = remember { HourglassSim() }
    val pic = remember(snap.cover, snap.view) { if (snap.view == HomeStageView.Frame) preparePicture(snap.cover, null, true) else null }
    val cardState = rememberDevelopFrameState()
    Box(modifier.graphicsLayer { clip = true; shape = AboveEdge(state.t(clock.value), density) }) { Box(stageBox(snap.stage) { state.t(clock.value) }) {
        // 녹음은 중간에 재지 않고 홈 무대가 자리 잡은 칸의 밀도 · 품질로, 「전환 주사율」로 그린다.
        Lq3Stage(Modifier.fillMaxSize(), "홈 열기", quality, false, snap.layout.pixelBudget, fallback = { WaveCover(it, state, quality, clock.value) },
            role = StageRole.Follow, fps = LocalEffectsPacing.current.transitionFps) { f, now, wDp, hDp, q ->
            val t = state.t(clock.value); state.progressNow = t
            val v = openValues(t, hDp, snap.view == HomeStageView.Frame)
            sim.build(f, now, wDp, hDp, snap.colors, 1f, snap.tilt.x, snap.tilt.y, q, false, snap.layout.areaFraction, snap.layout.areaCenter, snap.layout.sizeScale,
                flip = v.flip, open = v.open, cardScale = snap.layout.cardScale)
        }
        if (pic != null) {
            val v = openValues(state.t(clock.value), 1000f, true)
            CardLayer(Modifier.fillMaxSize(), pic, null, 0f, snap.colors, { snap.tilt }, quality, false, cardState, snap.layout, hardness = sgm(v.flip, .68f, 1f))
        }
    } }
}

/**
 * 무대 자리: 녹는 동안(진행 .39까지)은 [stage] 사각형 그대로 — 홈 무대와 같은 자리 · 크기에서 녹기 시작하고,
 * 퍼짐 .39–.62 동안 화면 전체로 넓어져 덮음(거꾸로는 화면 전체에서 사각형 안으로 모여 굳음). null이면 늘 화면 전체.
 * 넓어지는 동안 가장자리는 둥근 모서리 + 부드러운 가장자리(거리 기반 페더)로 가려 직선이 보이지 않게 — 화면 전체가 되면 페더 0.
 */
private fun stageBox(stage: Rect?, t: () -> Float): Modifier {
    if (stage == null) return Modifier.fillMaxSize()
    fun grow(): Float = sm5(sg(t(), .39f, .62f))
    val edge = FloatArray(4)   // 왼 · 위 · 오른 · 아래 페더 너비(px) — 재기에서 정하고 그리기에서 씀
    return Modifier
        .layout { m, c ->
            val e = grow()
            val W = c.maxWidth.toFloat(); val H = c.maxHeight.toFloat()
            val l0 = stage.left * (1 - e); val t0 = stage.top * (1 - e)
            val w0 = stage.width + (W - stage.width) * e; val h0 = stage.height + (H - stage.height) * e
            // 페더는 무대 사각형 바깥으로만 — 원래 무대 자리는 늘 다 덮여 아래 홈 무대의 테가 비치지 않음. 화면 끝에 닿은 변은 페더 없음
            val f = if (e <= 0f || e >= 1f) 0f else 44.dp.toPx() * sin(PI.toFloat() * e)
            edge[0] = min(f, l0); edge[1] = min(f, t0); edge[2] = min(f, W - l0 - w0).coerceAtLeast(0f); edge[3] = min(f, H - t0 - h0).coerceAtLeast(0f)
            val w = (w0 + edge[0] + edge[2]).roundToInt().coerceIn(1, c.maxWidth)
            val h = (h0 + edge[1] + edge[3]).roundToInt().coerceIn(1, c.maxHeight)
            val p = m.measure(Constraints.fixed(w, h))
            layout(c.maxWidth, c.maxHeight) { p.place((l0 - edge[0]).roundToInt(), (t0 - edge[1]).roundToInt()) }
        }
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (edge.all { it < .5f }) return@drawWithContent
            // 가로 · 세로 가장자리 페더를 차례로 곱함(DstIn) — 모서리는 두 페더가 겹쳐 둥글게 옅어짐
            val clear = Color.Transparent; val keep = Color.Black
            val a0 = edge[0] / size.width; val a1 = 1 - edge[2] / size.width
            val b0 = edge[1] / size.height; val b1 = 1 - edge[3] / size.height
            drawRect(Brush.horizontalGradient(0f to (if (a0 > 0f) clear else keep), a0 to keep, a1 to keep, 1f to (if (a1 < 1f) clear else keep)), blendMode = BlendMode.DstIn)
            drawRect(Brush.verticalGradient(0f to (if (b0 > 0f) clear else keep), b0 to keep, b1 to keep, 1f to (if (b1 < 1f) clear else keep)), blendMode = BlendMode.DstIn)
        }
}

private class OpenValues(val flip: Float, val open: FloatArray?)

/** 진행 t → (녹아 다시 굳음 flip, 열기 값). 원본 TR.hmopen.build와 같은 구간 · 곡선. */
private fun openValues(t: Float, H: Float, frame: Boolean): OpenValues {
    val m = sgm(t, 0f, .47f)          // 녹기 = 아주 천천히 시작
    val sp = sm5(sg(t, .39f, .7f)); val dv = sm5(sg(t, .42f, .74f)); val rp = sin(PI.toFloat() * sg(t, .64f, .84f)); val b = sg(t, .78f, 1f)
    val yB = H + 60 - Ease.SP(b) * (H + 130); val amp = 12 * sin(PI.toFloat() * b) + 2; val ph = t * 9
    val up = clamp01(t * 1800f / 170f)   // 기운 채 눌렀으면 녹기 시작 170ms 안에 곧게 섬(확정)
    if (frame) {
        // 근사: 카드가 녹아 덩이가 되는 동안(flip 1 → .42)은 녹아 다시 굳음, 그 뒤는 다 녹은 웅덩이에서 같은 퍼짐 · 덮음 · 밀려 올라감.
        // 두 거리장은 .32–.46 동안 거리값 자체를 섞어 잇는다(셰이더 sdObj, 무게 = 마지막 값) — 한 프레임에 바뀌지 않게. 빛 · 바닥 · 기울기도 같은 무게로.
        val fl = 1f - .58f * sgm(t, 0f, .39f)
        val w = sgm(t, .32f, .46f)
        if (w <= 0f) return OpenValues(fl, null)
        return OpenValues(if (w >= 1f) 0f else fl, floatArrayOf(1f, sp, dv, if (b > 0f) yB else 1e5f, amp, ph, rp, w, w))
    }
    return OpenValues(0f, floatArrayOf(m, sp, dv, if (b > 0f) yB else 1e5f, amp, ph, rp, up))
}

/** 밀려 올라가는 끝(물결선) 위만 — 그 아래는 개요가 보임(원본 clipBelow의 반대쪽, 같은 물결). */
private data class AboveEdge(val t: Float, val d: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val W = size.width / d; val H = size.height / d
        val b = sg(t, .78f, 1f); val y = H + 60 - Ease.SP(b) * (H + 130); val amp = 12 * sin(PI.toFloat() * b) + 2; val ph = t * 9
        val p = Path()
        if (y >= H + 30) { p.addRect(Rect(0f, 0f, size.width, size.height)); return Outline.Generic(p) }
        p.moveTo(0f, 0f); p.lineTo(size.width, 0f)
        for (i in 24 downTo 0) { val x = W * i / 24; p.lineTo(x * d, (y + LiqParts.wave(x, amp, .022f, ph)) * d) }
        p.close()
        return Outline.Generic(p)
    }
}

private fun waveTime(t: Float): Float = when {
    t < .7f -> .36f * t / .7f
    t < .78f -> .36f + .14f * (t - .7f) / .08f
    else -> .5f + .5f * (t - .78f) / .22f
}

/** 품질 낮음 대안: 장 넘기기 물결 세 박자(원본 TR.wave) — 2D 은 띠가 쓸고 들어와 덮고 밀려 올라감. */
@Composable
private fun WaveCover(modifier: Modifier, state: HomeOpenMeltState, quality: EffectQuality, @Suppress("UNUSED_PARAMETER") tick: Long) {
    LiqOverlay(modifier, "홈 열기(물결)", dark = true, quality = quality, running = true) { f, now, w, h ->
        val t0 = state.t(now); state.progressNow = t0
        val t = if (state.lowQ) t0 else waveTime(t0)   // 3D 무대가 실패해 대신 그릴 때: 녹음 시간표(덮음 .7 · 밀려 올라감 .78–1)에 맞춤
        val a = sg(t, 0f, .36f); val b = sg(t, .5f, 1f); val ph = t * 9
        val yT = if (t <= 0f) h + 60 else h + 16 - Ease.SP(a) * (h + 70); val yB = h + 60 - Ease.SP(b) * (h + 130)
        val amp = 13 * sin(PI.toFloat() * a) * (1 - b) + 13 * sin(PI.toFloat() * b) + 2
        val sw = sin(PI.toFloat() * sg(t, .3f, .62f))
        if (t <= 0f || yB < -40) return@LiqOverlay false
        f.band(yT, yB, amp, .022f, ph, 9f)
        if (b > 0f && b < 1f) for (i in 0 until 4) {
            val x = w * (.14f + .24f * i); val hs = (sin(i * 127.1 + 311.7) * 43758.5453).let { (it - floor(it)).toFloat() }; val dd = (t * 3 + hs) % 1f
            f.cir(x, yB + LiqParts.wave(x, amp, .022f, ph) + 8 + 34 * dd, 3.4f * (1 - dd) * sin(PI.toFloat() * b), 7f)
        }
        if (sw > .02f) f.rip(w / 2, h * .45f, t * 2.2f, 10 + 1.8f * sw)
        true
    }
}
