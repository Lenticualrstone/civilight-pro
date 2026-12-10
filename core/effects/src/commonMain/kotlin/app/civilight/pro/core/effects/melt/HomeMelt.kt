package app.civilight.pro.core.effects.melt

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.ImageBitmap
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.card.DevelopFrameState
import app.civilight.pro.core.effects.card.rememberDevelopFrameState
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassSlot
import app.civilight.pro.core.effects.hourglass.HourglassStageState
import app.civilight.pro.core.effects.hourglass.rememberHourglassStageState
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.seg as sg
import app.civilight.pro.core.effects.uptimeMs

internal val NoTilt: () -> Offset = { Offset.Zero }

/** 홈 무대 보기 — 모래시계 · 현상 액자(core:model의 HomeView와 같은 뜻, 효과 모듈은 모델을 모름). */
enum class HomeStageView { Hourglass, Frame }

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

    fun open(from: HomeOpenSnapshot) { snapshot = from; reverse = false; ffAt = -1; startAt = uptimeMs(); running = true }
    fun close(from: HomeOpenSnapshot) { snapshot = from; reverse = true; ffAt = -1; startAt = uptimeMs(); running = true }
    fun hurry() {
        if (!running || reverse || lowQ || ffAt >= 0) return
        val t = progressNow; if (t >= .39f) return
        ffFrom = t; ffAt = uptimeMs()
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

/**
 * 홈 무대(두 보기를 한 무대로). [view]가 바뀌면 「녹아 다시 굳음」으로 잇는다(원본 9판 보충, 사용자 「이대로」):
 * 모래시계 → 액자 1000ms = 녹기 420 · 퍼짐 260 · 굳음 320(시간은 선형, 구간마다 부드러운 곡선), 액자 → 모래시계 800ms(같은 길 거꾸로).
 * 다 굳을 무렵 판이 맑아지며 카드 그림판으로 넘어가는 마지막 교차는 원본과 같다. 동작 줄이기면 바로 바뀜.
 * [lit]은 0‥1(끝 칸으로 넘길수록 빛이 꺼짐), [coverNext] · [coverMix]는 넘기는 동안 다음 표지와 섞기.
 * [tilt]는 그릴 때만 부른다(센서 값이 바뀌어도 무대를 다시 구성하지 않음 — `rememberDeviceTilt`의 State를 `{ state.value }`로).
 * 모래시계 · 뒤 무대 · 카드가 한 셰이더 무대를 나눠 써서 녹는 중에 무대를 새로 만들지 않는다.
 */
@Composable
expect fun HomeStage(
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
)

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
expect fun HomeOpenMelt(
    state: HomeOpenMeltState,
    modifier: Modifier = Modifier,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
    onCovered: () -> Unit,
    onFinished: () -> Unit,
)
