package app.civilight.pro.core.effects.hourglass

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.Lq3Stage




@Composable
actual fun HourglassStage(
    modifier: Modifier,
    colors: HourglassColors,
    tilt: Offset,
    quality: EffectQuality,
    lit: Boolean,
    reducedMotion: Boolean,
    state: HourglassStageState,
    layout: HourglassLayout,
    focus: HourglassSlot?,
) {
    val litLevel by animateFloatAsState(if (lit) 1f else 0f, if (reducedMotion) snap() else tween(420), label = "lit")
    HourglassStage(modifier, colors, tilt, quality, litLevel, reducedMotion, state, layout, focus)
}


@Composable
actual fun HourglassStage(
    modifier: Modifier,
    colors: HourglassColors,
    tilt: Offset,
    quality: EffectQuality,
    lit: Float,
    reducedMotion: Boolean,
    state: HourglassStageState,
    layout: HourglassLayout,
    focus: HourglassSlot?,
) {
    val sim = remember { HourglassSim() }
    sim.nudgeAt = state.nudgeAt.toDouble()
    Lq3Stage(modifier, "모래시계", quality, reducedMotion, layout.pixelBudget, fallback = { HourglassFallback(it, colors, lit) }) { f, now, wDp, hDp, q ->
        sim.nudgeAt = state.nudgeAt.toDouble()
        sim.build(f, now, wDp, hDp, colors, lit, tilt.x, tilt.y, q, reducedMotion, layout.areaFraction, layout.areaCenter, layout.sizeScale)
        HourglassSim.focus(f, focus, now, reducedMotion)
    }
}
