package app.civilight.pro.core.effects.seal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.uptimeMs

/**
 * 밀랍 봉인 상태. [lock] = 붓고 눌러 굳힘(1500ms), [unlock] = 금이 가고 조각이 밀려남(1100ms). 시간은 선형(곡선은 셰이더 안).
 */
@Stable
class WaxSealState(locked: Boolean = true) {
    internal var t by mutableFloatStateOf(if (locked) 1f else 0f)
    internal var b by mutableFloatStateOf(0f)
    internal var animKey by mutableStateOf<Char?>(null)
    internal var animAt by mutableLongStateOf(-1L)
    var locked by mutableStateOf(locked); private set
    val animating: Boolean get() = animKey != null

    fun lock() { b = 0f; t = 0f; animKey = 't'; animAt = uptimeMs(); locked = true }
    fun unlock() { t = 1f; b = 0f; animKey = 'b'; animAt = uptimeMs(); locked = false }

    companion object {
        const val LOCK_MS = 1500
        const val UNLOCK_MS = 1100
    }
}

@Composable
fun rememberWaxSealState(locked: Boolean = true) = remember { WaxSealState(locked) }

/**
 * 큰 연출 — 진홍 밀랍 봉인(기밀 서고 잠금 · 풀기). 정지 그림이고, 잠글 때 · 풀 때만 돈다.
 * 해상도: 멈춘 그림은 화면 밀도(최대 2배) × 품질 sealRes(1 · .85 · .65) · 그림자 표본 sealSamples(4 · 3 · 2)로 또렷하게.
 * 도는 동안은 무대가 자리 잡은 칸을 이어받는다(칸 밀도 · 칸 픽셀 상한 · 칸 품질의 표본 수), 「전환 주사율」을 요청한다.
 * 동작 줄이기면 끝 그림으로 바로.
 * @param paper 봉인이 놓인 종이 색(화면 바탕)
 */
@Composable
expect fun WaxSeal(
    modifier: Modifier = Modifier,
    state: WaxSealState = rememberWaxSealState(),
    paper: Color = Color(0xFFF3EFE7),
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
)
