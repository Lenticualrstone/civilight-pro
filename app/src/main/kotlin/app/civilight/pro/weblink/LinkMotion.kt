package app.civilight.pro.weblink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.civilight.pro.core.designsystem.Cv
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val OPEN = 160
private const val SHUT = 120

/** 판이 뜨고 내려가는 것. 판의 크기와 속은 단계마다 바로 바뀐다. 어느 순간에 단계가 바뀌어도 지금 값에서 이어 간다. */
@Stable
internal class PlateMotion(first: LinkStage) {
    /** 화면 아래로 내려가 있는 만큼. */
    val sink = Animatable(if (first == LinkStage.Off) 1f else 0f, 0.0005f)
    val alpha = Animatable(1f, 0.002f)
    /** 뒤를 덮는 막. */
    val veil = Animatable(if (first.modal) 1f else 0f, 0.002f)

    var target by mutableStateOf(first)
        internal set
    var moving by mutableStateOf(false)
        internal set
    var present by mutableStateOf(first != LinkStage.Off)
        internal set
    private var last = first
    private var fresh = first == LinkStage.Off

    internal suspend fun go(to: LinkStage, reduced: Boolean) {
        val was = last
        last = to
        if (to == LinkStage.Off) {
            coroutineScope {
                launch { veil.animateTo(0f, tween(SHUT)) }
                // 이어져 있던 것은 그 자리에서 옅어지고(알림으로 바뀐다), 답하지 않은 판은 내려간다.
                if (was.held || reduced) alpha.animateTo(0f, tween(SHUT)) else sink.animateTo(1f, tween(SHUT))
            }
            present = false
            fresh = true
        } else {
            if (fresh) {
                fresh = false
                veil.snapTo(0f)
                sink.snapTo(if (reduced) 0f else 1f)
                alpha.snapTo(if (reduced) 0f else 1f)
            }
            coroutineScope {
                launch { veil.animateTo(if (to.modal) 1f else 0f, tween(if (to.modal) OPEN else SHUT)) }
                launch { alpha.animateTo(1f, tween(OPEN)) }
                launch { if (reduced) sink.snapTo(0f) else sink.animateTo(0f, tween(OPEN)) }
            }
        }
        moving = false
    }
}

@Composable
internal fun rememberPlateMotion(stage: LinkStage): PlateMotion {
    val p = remember { PlateMotion(stage) }
    val reduced = Cv.reducedMotion
    if (p.target != stage) { p.target = stage; p.moving = true; if (stage != LinkStage.Off) p.present = true }
    LaunchedEffect(stage) { if (p.moving) p.go(stage, reduced) }
    return p
}
