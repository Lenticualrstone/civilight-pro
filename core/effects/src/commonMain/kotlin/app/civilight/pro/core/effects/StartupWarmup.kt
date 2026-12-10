package app.civilight.pro.core.effects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier

/*
 * 앱 시작 예열 — 시작 장면(스플래시)이 중간에 멈추지 않게.
 *
 * 문제(0.4.x, 폴드8): 첫 화면(홈 무대)을 처음 구성하는 프레임에서
 *  ① 3D 무대 · 현상 액자 AGSL을 메인 스레드에서 컴파일(`RuntimeShader(src)`, 컴포지션 안의 remember)하고
 *  ② 그 셰이더로 처음 그릴 때 렌더 스레드가 GPU 프로그램을 만든다.
 * 연출 시계는 벽시계 기준이라 그동안 프레임이 안 나가면 장면이 멈춘 채로 있다가 끝으로 건너뛴다
 * (은 스플래시의 350ms 교차 페이드가 통째로 먹힘 → 끝 그림에서 멈춘 뒤 홈이 툭 나타남).
 *
 * 그래서: ① 컴파일은 백그라운드에서 일찍([beginEffectsWarmup], Application에서) 하고 한 개씩 맡겨 두어 첫 화면이 그대로 받아 쓰게,
 * ② 시작 장면이 움직이기 전의 빈 바탕 프레임(시스템 스플래시와 같은 바탕)에서 화면 밖 작은 층에 한 번 그려 GPU 프로그램을 미리 만든다([EffectsWarmup]).
 * 시작 장면은 [EffectsWarmup]의 onReady 뒤에 재생한다 — 장면의 모양 · 길이는 그대로, 기다림은 움직이기 전 빈 바탕에서.
 */

/** 셰이더 컴파일 · 스플래시 아틀라스를 백그라운드에서 시작한다(여러 번 불러도 한 번). 셰이더가 없는 곳(웹 · API 33 미만)은 아무것도 안 함. */
expect fun beginEffectsWarmup()

/**
 * 시작 장면 **아래**(같은 Box에서 장면보다 먼저)에 둔다. 예열 셰이더를 화면 밖 작은 층에 한 번 그려 GPU 프로그램을 만든 뒤
 * 그 프레임이 화면에 나가면 [onReady]를 한 번 부른다. 오래 걸리면 [WARMUP_MAX_MS]에 그냥 부른다(예열은 뒤에서 계속).
 */
@Composable
expect fun EffectsWarmup(onReady: () -> Unit, modifier: Modifier = Modifier)

/** 시작 시간 표시: 안드로이드 시스템 추적(Perfetto) 구간 + 로그(`adb shell setprop log.tag.CivStartup DEBUG`일 때만). 웹은 아무것도 안 함. */
expect fun startupMark(label: String)

/** 예열을 기다리는 최대 시간(ms). 넘으면 시작 장면을 그냥 재생한다. */
const val WARMUP_MAX_MS = 1200L

/**
 * 프레임이 다시 고르게 나올 때까지 기다린다(최대 [maxWaitMs]). 무거운 화면을 처음 구성 · 그린 직후에 부르면,
 * 그 화면의 첫 프레임 · GPU 준비로 생긴 긴 틈이 지나간 뒤에 돌아온다 — 그 뒤에 시작하는 애니메이션은 처음부터 끝까지 보인다.
 * @return 기다린 시간(ms)
 */
suspend fun awaitSmoothFrames(maxWaitMs: Long = FrameSettle.MAX_WAIT_MS): Long {
    val settle = FrameSettle(maxWaitMs)
    while (!settle.settled) withFrameNanos { settle.onFrame(it / 1_000_000) }
    return settle.waitedMs
}

/**
 * [awaitSmoothFrames]의 판단(순수 코드 — 단위 테스트). 프레임 시각(ms)을 받아,
 * 이웃 프레임 사이 틈이 [GAP_OK_MS] 이하인 것이 [NEED]번 이어지면 고르다고 본다. 첫 프레임부터 [maxWaitMs]가 지나면 그냥 끝.
 */
class FrameSettle(private val maxWaitMs: Long = MAX_WAIT_MS) {
    private var first = -1L
    private var last = -1L
    private var run = 0
    var settled = false; private set
    /** 첫 프레임부터 마지막 프레임까지(ms). */
    val waitedMs: Long get() = if (first < 0) 0 else last - first

    fun onFrame(ms: Long) {
        if (settled) return
        if (first < 0) { first = ms; last = ms; return }
        val gap = ms - last
        last = ms
        run = if (gap in 0..GAP_OK_MS) run + 1 else 0
        if (run >= NEED || ms - first >= maxWaitMs) settled = true
    }

    companion object {
        /** 고른 프레임으로 칠 틈(ms) = 20fps. 셰이더 준비 · 첫 구성 같은 수백 ms 틈은 넘고, 무대가 자리 잡기 전의 느린 칸은 넘지 않게 넉넉히. */
        const val GAP_OK_MS = 50L
        /** 연달아 몇 번 고르면 끝으로 볼지. */
        const val NEED = 2
        /** 기다림 상한(ms). */
        const val MAX_WAIT_MS = 1500L
    }
}
