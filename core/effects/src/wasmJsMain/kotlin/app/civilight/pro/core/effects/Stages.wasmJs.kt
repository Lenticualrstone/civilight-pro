// 웹 무대 — 아직 셰이더 없이 안드로이드 API 29–32와 같은 대체 그림(정지). 상태 · 시간 흐름(끝남 · 덮임 신호)은 안드로이드 「동작 줄이기」와 같다.
// Skia RuntimeEffect(SkSL) 이식은 다음 단계.
package app.civilight.pro.core.effects

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import app.civilight.pro.core.effects.card.BackFallback
import app.civilight.pro.core.effects.card.CardFallback
import app.civilight.pro.core.effects.card.DevelopFrameState
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassFallback
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassSlot
import app.civilight.pro.core.effects.hourglass.HourglassStageState
import app.civilight.pro.core.effects.liquid.LinkThickness
import app.civilight.pro.core.effects.liquid.LiquidTransitionKind
import app.civilight.pro.core.effects.liquid.LiquidTransitionState
import app.civilight.pro.core.effects.liquid.MomentState
import app.civilight.pro.core.effects.melt.HomeOpenMeltState
import app.civilight.pro.core.effects.melt.HomeStageView
import app.civilight.pro.core.effects.ribbon.GoldRibbonState
import app.civilight.pro.core.effects.ribbon.RibbonFallback
import app.civilight.pro.core.effects.seal.WaxSealState
import kotlinx.coroutines.delay
import kotlin.math.min

/** 표지 · 각인 그림 없을 때의 빈 판(웹은 앱 마크 각인을 아직 그리지 않음 — 판 윤곽만). */
@Composable
internal fun WebCard(modifier: Modifier, cover: ImageBitmap?, icon: ImageBitmap?, lit: Boolean, layout: HourglassLayout) {
    val img = if (lit) cover ?: icon else null
    if (img == null) CardFallbackEmpty(modifier, layout)
    else CardFallback(modifier, img, engraved = cover == null, layout)
}

@Composable
private fun CardFallbackEmpty(modifier: Modifier, layout: HourglassLayout) {
    Canvas(modifier) {
        val nr = min(size.width * 1.55f, size.height) * layout.cardScale
        val hw = .66f * nr; val hh = .96f * nr
        val cx = size.width / 2; val cy = size.height * .47f
        drawRect(Color.White.copy(alpha = .05f), Offset(cx - hw, cy - hh), androidx.compose.ui.geometry.Size(2 * hw, 2 * hh))
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .9f), Color.White.copy(alpha = .25f)), Offset(cx - hw, cy - hh), Offset(cx + hw, cy + hh)),
            Offset(cx - hw, cy - hh), androidx.compose.ui.geometry.Size(2 * hw, 2 * hh), style = Stroke(1.5f * density))
    }
}
