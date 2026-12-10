package app.civilight.pro.core.effects.melt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.WebCard
import app.civilight.pro.core.effects.card.BackFallback
import app.civilight.pro.core.effects.card.DevelopFrameState
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassFallback
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassSlot
import app.civilight.pro.core.effects.hourglass.HourglassStageState
import kotlinx.coroutines.delay

@Composable
actual fun HomeStage(
    view: HomeStageView, modifier: Modifier, colors: HourglassColors, tilt: () -> Offset, quality: EffectQuality, lit: Float,
    reducedMotion: Boolean, hourglass: HourglassStageState, frame: DevelopFrameState, layout: HourglassLayout,
    cover: ImageBitmap?, icon: ImageBitmap?, focus: HourglassSlot?, coverNext: ImageBitmap?, coverMix: Float,
) {
    when (view) {
        HomeStageView.Hourglass -> HourglassFallback(modifier, colors, lit)
        HomeStageView.Frame -> Box(modifier) {
            BackFallback(Modifier.fillMaxSize(), colors, lit)
            WebCard(Modifier.fillMaxSize(), if (coverMix > .5f && coverNext != null) coverNext else cover, icon, lit > .5f, layout)
        }
    }
}

/** 웹: 녹음 없이 안드로이드 「동작 줄이기」와 같은 순서 — 덮임 신호 → 150ms → 끝(부르는 쪽 교차 페이드). */
@Composable
actual fun HomeOpenMelt(
    state: HomeOpenMeltState, modifier: Modifier, quality: EffectQuality, reducedMotion: Boolean,
    onCovered: () -> Unit, onFinished: () -> Unit,
) {
    val covered = rememberUpdatedState(onCovered)
    val finished = rememberUpdatedState(onFinished)
    LaunchedEffect(state.startAt) {
        if (state.startAt < 0 || !state.running) return@LaunchedEffect
        covered.value(); delay(150); state.running = false; finished.value()
    }
}
