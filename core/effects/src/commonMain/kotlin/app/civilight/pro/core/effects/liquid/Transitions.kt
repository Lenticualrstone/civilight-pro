package app.civilight.pro.core.effects.liquid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.uptimeMs

/**
 * 화면 전환 셋(사용자 선택). 시간은 선형으로 흘리고 단계마다 곡선을 준다(6판). 뒤로 = 같은 길을 거꾸로, 약 75% 길이.
 * - [PageWave] 장 넘기기 물결: ① 쓸고 들어옴 345ms → ② 화면 가득 덮고 너울 135ms → ③ 밀려 올라가며 다음 장 480ms(합 960 · 뒤로 700). 떨어지는 방울 넷
 * - [BlackSun] 검은 태양: 가운데 작은 문이 맺히고(은 고리 + 바늘 72개) → 열리며 커짐 → 바늘이 사라짐(900 · 650)
 * - [MercuryVeil] 수은 막: 아래에서 은 띠가 쓸고 올라가며 그 아래에 다음 화면(760 · 570)
 * 동작 줄이기면 150ms 교차 페이드.
 */
enum class LiquidTransitionKind(val forwardMs: Int, val backMs: Int) {
    PageWave(960, 700),
    BlackSun(900, 650),
    MercuryVeil(760, 570),
}

/** 전환 상태. [forward]는 나가는 화면 → 들어오는 화면, [back]은 거꾸로. 끝나면 한쪽만 그린다. */
@Stable
class LiquidTransitionState(showingIncoming: Boolean = false) {
    internal var startAt by mutableLongStateOf(-1L)
    internal var reverse by mutableStateOf(false)
    /** 전환이 도는 중인지. */
    var running by mutableStateOf(false); internal set
    /** 마지막으로 정해진 쪽(참 = 들어오는 화면). 전환 중에는 향하는 쪽. */
    var showingIncoming by mutableStateOf(showingIncoming); internal set

    fun forward() { if (showingIncoming && !running) return; reverse = false; showingIncoming = true; startAt = uptimeMs(); running = true }
    fun back() { if (!showingIncoming && !running) return; reverse = true; showingIncoming = false; startAt = uptimeMs(); running = true }

    internal fun t(now: Long, kind: LiquidTransitionKind): Float {
        EffectsDebug.freezeProgress.value?.let { return it }
        if (!running) return if (showingIncoming) 1f else 0f
        val d = if (reverse) kind.backMs else kind.forwardMs
        val u = clamp01((now - startAt).toFloat() / d)
        return if (reverse) 1 - u else u
    }
}

@Composable
fun rememberLiquidTransitionState(showingIncoming: Boolean = false) = remember { LiquidTransitionState(showingIncoming) }

/**
 * 액체 전환으로 두 화면을 잇는다. 나가는 화면 위에 들어오는 화면을 액체 경계 모양으로 잘라 그리고, 그 위에 은 덮개를 그린다.
 * @param dark 화면 바탕이 어두운지(은 반사 환경)
 */
@Composable
expect fun LiquidTransition(
    state: LiquidTransitionState,
    kind: LiquidTransitionKind,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
    outgoing: @Composable () -> Unit,
    incoming: @Composable () -> Unit,
)
