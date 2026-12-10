package app.civilight.pro.core.effects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier

// 웹은 아직 셰이더가 없다(대체 그림) — 예열할 것이 없어 바로 준비됨.
actual fun beginEffectsWarmup() {}

@Composable
actual fun EffectsWarmup(onReady: () -> Unit, modifier: Modifier) {
    val ready by rememberUpdatedState(onReady)
    LaunchedEffect(Unit) { ready() }
}

actual fun startupMark(label: String) {}
