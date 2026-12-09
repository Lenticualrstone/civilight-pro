package app.civilight.pro.core.effects.stage

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.preferredFrameRate
import app.civilight.pro.core.effects.EffectsDebug

/**
 * 자리 잡은 사다리 칸을 앱 전체(한 프로세스)에서 나눠 쓴다.
 * 홈 무대(또는 처음 도는 무대)가 재서 자리 잡으면 [publish] → 녹음 · 전환 · 봉인 · 액자 카드가 그 칸을 이어받는다.
 * 아직 아무도 재지 않았으면 이어받는 쪽은 사용자 설정의 한 칸 아래로 시작한다([StageLadder.inheritedStep]).
 */
internal object StageShare {
    /** 자리 잡은 칸(사다리 index). null = 아직 안 잼. 앱을 새로 시작하면 비어 있다. */
    val settled = mutableStateOf<Int?>(null)
    /** [settled]를 잰 맥락. 같은 맥락이면 재는 무대가 다음에 들어올 때 그 칸에서 시작한다([StageLadder.leadStartStep]). */
    var context: StageContext? = null; private set

    /**
     * [drawnPx] = 그 무대가 마지막으로 그린 오프스크린 픽셀 수. 작은 무대는 칸을 올리지 못한다([StageLadder.mayPublish]).
     * 맥락이 다른 기억은 없는 것으로 친다. 발열로 내린 칸도 같은 길로 기억한다.
     */
    fun publish(step: Int, tier: StageTier, tag: String, drawnPx: Int, ctx: StageContext): Boolean {
        val cur = if (context == ctx) settled.value else null
        if (!StageLadder.mayPublish(step, cur, drawnPx, tier.density)) {
            EffectsDebug.sharedTier.value = "$tag ${tier.label}는 작은 무대라 나눠 주지 않음 · 지금 ${settled.value?.let { "${it + 1}단계" } ?: "아직 없음"}"
            return false
        }
        settled.value = step; context = ctx
        EffectsDebug.sharedTier.value = "$tag → ${tier.label}"
        return true
    }
}

/**
 * ADPF 발열 여유(`PowerManager.getThermalHeadroom`) 읽기. 10초에 한 번 넘게 부르면 NaN이라 앱 전체에서 한 문([CallGate])으로 막는다.
 * 무대 시계(메인 스레드)에서만 부른다. 문이 닫혀 있으면 마지막 값을 돌려준다(같은 값인지는 [Reading.atMs]로 가린다).
 */
internal object ThermalWatch {
    const val INTERVAL_MS = 10_000L
    /** 몇 초 뒤를 내다볼지. */
    const val FORECAST_S = 10

    class Reading(val value: Float, val atMs: Long)

    private val gate = CallGate(INTERVAL_MS)
    private var last: Reading? = null

    /** API 30 미만이면 null. */
    fun poll(context: Context, nowMs: Long): Reading? {
        if (Build.VERSION.SDK_INT < 30) return null
        if (gate.tryPass(nowMs)) {
            val v = try {
                context.getSystemService(PowerManager::class.java)?.getThermalHeadroom(FORECAST_S) ?: Float.NaN
            } catch (_: Throwable) { Float.NaN }
            last = Reading(v, nowMs)
        }
        return last
    }

    fun waitMs(nowMs: Long): Long = gate.waitMs(nowMs)
}

/**
 * 이 노드가 다시 그려지는 동안 화면에 [fps]를 요청한다(ARR 투표, Android 15+). [active]가 거짓이면 요청을 없앤다.
 * 요청은 층(layer)에 걸리므로 바로 뒤에 graphicsLayer를 둔다. 그보다 낮은 API에서는 아무것도 하지 않는다(층만 남음).
 * 이 기기(폴드8)는 범주 high가 90이라 120은 숫자로 요청해야 한다.
 */
internal fun Modifier.requestFrameRate(fps: Int, active: Boolean): Modifier =
    (if (active && fps > 0 && Build.VERSION.SDK_INT >= 35) preferredFrameRate(fps.toFloat()) else this).graphicsLayer { }
