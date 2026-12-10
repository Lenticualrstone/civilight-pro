package app.civilight.pro.core.effects.hourglass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.effects.EffectQuality

@Composable
actual fun HourglassStage(
    modifier: Modifier, colors: HourglassColors, tilt: Offset, quality: EffectQuality, lit: Boolean,
    reducedMotion: Boolean, state: HourglassStageState, layout: HourglassLayout, focus: HourglassSlot?,
) = HourglassFallback(modifier, colors, if (lit) 1f else 0f)

@Composable
actual fun HourglassStage(
    modifier: Modifier, colors: HourglassColors, tilt: Offset, quality: EffectQuality, lit: Float,
    reducedMotion: Boolean, state: HourglassStageState, layout: HourglassLayout, focus: HourglassSlot?,
) = HourglassFallback(modifier, colors, lit)
