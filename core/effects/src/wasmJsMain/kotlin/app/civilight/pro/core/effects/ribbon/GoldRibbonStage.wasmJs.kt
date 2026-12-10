package app.civilight.pro.core.effects.ribbon

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.civilight.pro.core.effects.EffectQuality

@Composable
actual fun GoldRibbonStage(modifier: Modifier, quality: EffectQuality, reducedMotion: Boolean, state: GoldRibbonState) = RibbonFallback(modifier)
