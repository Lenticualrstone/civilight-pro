package app.civilight.pro.weblink

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 판 ↔ 자세히 ↔ 막대의 모양. 크기를 재지 않고 비율만 가져서, 도중에 접거나 펴도 그 화면의 크기로 바로 이어진다.
 * 어느 순간에 단계가 바뀌어도 지금 값에서 이어 간다.
 */
@Stable
internal class PlateMotion(first: LinkStage) {
    /** 막대인 만큼: 0 = 판, 1 = 막대. */
    val bar = Animatable(if (first == LinkStage.Live) 1f else 0f, 0.0005f)
    /** 자세히인 만큼(판의 높이). */
    val tall = Animatable(if (first == LinkStage.More) 1f else 0f, 0.0005f)
    /** 확인인 만큼(스위치 줄의 높이). */
    val ask = Animatable(if (first == LinkStage.Ask) 1f else 0f, 0.0005f)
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
                launch { veil.animateTo(0f, tween(CvMotion.OUT + 40)) }
                // 이어져 있던 것은 그 자리에서 옅어지고(알림으로 바뀐다), 답하지 않은 판은 내려간다.
                if (was.held || reduced) launch { alpha.animateTo(0f, tween(CvMotion.OUT + 40)) } else launch { sink.animateTo(1f, CvMotion.normal()) }
            }
            present = false
            fresh = true
        } else {
            val b = if (to == LinkStage.Live) 1f else 0f
            val t = if (to == LinkStage.More) 1f else 0f
            val a = if (to == LinkStage.Ask) 1f else 0f
            if (fresh) {
                fresh = false
                bar.snapTo(b); tall.snapTo(t); ask.snapTo(a); veil.snapTo(0f)
                sink.snapTo(if (reduced) 0f else 1f)
                alpha.snapTo(if (reduced) 0f else 1f)
            } else if (bar.value > 0.99f && to != LinkStage.Live) { tall.snapTo(t); ask.snapTo(a) }
            coroutineScope {
                launch { veil.animateTo(if (to.modal) 1f else 0f, tween(CvMotion.IN)) }
                launch { alpha.animateTo(1f, tween(CvMotion.IN)) }
                launch { sink.animateTo(0f, if (reduced) snap() else CvMotion.slow()) }
                launch { bar.animateTo(b, if (reduced) snap() else CvMotion.slow()) }
                // 막대로 줄 때는 지금 높이에서 바로 줄어든다.
                if (to != LinkStage.Live) {
                    launch { tall.animateTo(t, if (reduced) snap() else CvMotion.slow()) }
                    launch { ask.animateTo(a, if (reduced) snap() else CvMotion.slow()) }
                }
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
