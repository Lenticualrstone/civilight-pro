package app.civilight.pro.core.effects.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.WebCard
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassLayout

@Composable
actual fun DevelopFrameStage(
    modifier: Modifier, cover: ImageBitmap?, colors: HourglassColors, tilt: Offset, quality: EffectQuality, lit: Boolean,
    reducedMotion: Boolean, state: DevelopFrameState, layout: HourglassLayout, icon: ImageBitmap?, coverNext: ImageBitmap?, coverMix: Float,
) {
    Box(modifier) {
        BackFallback(Modifier.fillMaxSize(), colors, if (lit) 1f else 0f)
        WebCard(Modifier.fillMaxSize(), if (coverMix > .5f && coverNext != null) coverNext else cover, icon, lit, layout)
    }
}
