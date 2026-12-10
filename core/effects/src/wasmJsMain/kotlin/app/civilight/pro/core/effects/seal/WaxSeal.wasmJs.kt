package app.civilight.pro.core.effects.seal

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import app.civilight.pro.core.effects.EffectQuality
import kotlin.math.min

/** 웹: 진홍 원(정지) — 잠그면 바로 굳은 봉인, 풀면 바로 사라짐(안드로이드 「동작 줄이기」와 같은 끝 상태). */
@Composable
actual fun WaxSeal(modifier: Modifier, state: WaxSealState, paper: Color, quality: EffectQuality, reducedMotion: Boolean) {
    LaunchedEffect(state.animAt) {
        val k = state.animKey ?: return@LaunchedEffect
        if (k == 't') state.t = 1f else state.b = 1f
        state.animKey = null
    }
    Canvas(modifier) {
        drawRect(paper)
        if (!state.locked || state.b >= 1f) return@Canvas
        val r = min(size.width, size.height) * .5f / 1.42f
        val c = center
        drawCircle(Color.Black.copy(alpha = .18f), r * 1.04f, c + Offset(r * .04f, r * .05f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF8B1E2B), Color(0xFF5E111B)), c - Offset(r * .3f, r * .3f), r * 1.6f), r, c)
        drawCircle(Color.White.copy(alpha = .12f), r * .66f, c, style = Stroke(r * .03f))
    }
}
