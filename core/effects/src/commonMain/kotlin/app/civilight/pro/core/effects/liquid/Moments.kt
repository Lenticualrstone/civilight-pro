package app.civilight.pro.core.effects.liquid

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.uptimeMs

/** 연결선 굵기(설정 › 화면 효과 › 연결선 굵기) — 자라는 끝 · 맞붙는 방울에 곱함. */
enum class LinkThickness(internal val k: Float) { Thin(.4f), Normal(1f), Thick(2.1f) }

/**
 * 순간 효과 하나의 재생 상태. [play]로 시작, [progress]는 0‥1(선형 시간), [done]은 끝 상태를 보여 줄 때(효과마다 문턱이 다름 —
 * 저장 .8 · 해결 · 연결 .7 · 새 단서 .55 · 스플래시 .92). 부르는 쪽은 [done]이 참이 되면 자기 끝 상태(「저장됨」 · 연결선 · 별)를 보인다.
 */
@Stable
class MomentState internal constructor(internal val durationMs: Int, internal val doneAt: Float) {
    internal var startAt by mutableLongStateOf(-1L)
    /** 끝 상태를 보일 때(재생 시작 뒤 문턱 시각부터). */
    var done by mutableStateOf(false); internal set
    /** 재생 중인지. */
    var playing by mutableStateOf(false); internal set
    internal fun progressAt(now: Long): Float = if (startAt < 0) 0f else clamp01((now - startAt).toFloat() / durationMs)
    fun play() { startAt = uptimeMs(); done = false; playing = true }
}

object MomentDurations {
    const val SPLASH = 1600
    /** 스플래시가 끝나고 서재로 넘어가는 교차 페이드(부르는 쪽이 함). */
    const val SPLASH_CROSSFADE = 350
    const val SAVE = 900
    const val SOLVE = 900
    const val LINK = 900
    const val CLUE = 700
    /** 동작 줄이기: 끝 상태로 바로, 150ms 페이드. */
    const val REDUCED_FADE = 150
}

@Composable fun rememberSplashMoment() = remember { MomentState(MomentDurations.SPLASH, .92f) }

@Composable fun rememberSaveMoment() = remember { MomentState(MomentDurations.SAVE, .8f) }

@Composable fun rememberSolveMoment() = remember { MomentState(MomentDurations.SOLVE, .7f) }

@Composable fun rememberLinkMoment() = remember { MomentState(MomentDurations.LINK, .7f) }

@Composable fun rememberClueMoment() = remember { MomentState(MomentDurations.CLUE, .55f) }

/** 스플래시 — 물방울 → 「C」 → Civilight 글자(1600ms, 강조 감속 모양 섞기 · 은 방울 넷이 돎). 끝 그림을 유지한다. */
@Composable
expect fun SplashMoment(
    modifier: Modifier = Modifier,
    state: MomentState = rememberSplashMoment(),
    dark: Boolean = true,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)

/**
 * 저장 — 은 방울이 떨어져(강조 가속) 장 제목 밑 선에 닿아 퍼짐(강조 감속), 900ms.
 * @param line 밑선의 자리(이 덮개 안 px). 방울은 선 길이의 62% 자리에 떨어진다.
 */
@Composable
expect fun SaveMoment(
    line: Rect,
    modifier: Modifier = Modifier,
    state: MomentState = rememberSaveMoment(),
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)

/**
 * 사건 해결 — 두 노드에서 은 줄기가 자라 가운데서 맞붙고 가늘어짐(900ms, 강조 감속). 6판 굵기 상한(기본 반지름 2.2 · 끝 3.0).
 * @param from 앞 노드 오른쪽 가운데, [to] 뒤 노드 왼쪽 가운데(이 덮개 안 px)
 */
@Composable
expect fun SolveMoment(
    from: Offset, to: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberSolveMoment(),
    thickness: LinkThickness = LinkThickness.Normal,
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)

/** 연결 성공 — 앞 노드에서 은 줄이 뻗어 뒤 노드에 닿고, 방울 하나가 줄을 따라 건너감(900ms). */
@Composable
expect fun LinkMoment(
    from: Offset, to: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberLinkMoment(),
    thickness: LinkThickness = LinkThickness.Normal,
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)

/** 새 단서 도착 — 오른쪽 밖에서 은 방울이 미끄러져 들어와 넘쳤다 안착(감쇠 6.5, 700ms) + 작은 방울 둘. [badge] = 표식 가운데(px). */
@Composable
expect fun ClueMoment(
    badge: Offset,
    modifier: Modifier = Modifier,
    state: MomentState = rememberClueMoment(),
    dark: Boolean = false,
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)
