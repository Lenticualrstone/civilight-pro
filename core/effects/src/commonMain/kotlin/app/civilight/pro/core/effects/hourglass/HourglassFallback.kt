package app.civilight.pro.core.effects.hourglass

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.min

/**
 * API 29–32(또는 셰이더 컴파일 실패) 대체 그림 — 셰이더 없이 그라디언트 · 정지 그림.
 * 먹 무대 + 가운데 번짐(광원 색) + 육각 모래시계 윤곽(시계 · 유리 색) + 위아래 액체. 움직이지 않는다.
 */
@Composable
internal fun HourglassFallback(modifier: Modifier, colors: HourglassColors, lit: Float) {
    val gray = Color(0xFFB4B7BE)
    val light = lerp(gray, colors.light, lit)
    val liquid = lerp(gray, colors.liquid, lit)
    val clock = lerp(gray, colors.clock, lit * .6f)
    val glass = lerp(gray, colors.glass, lit * .6f)
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A1A1C), Color(0xFF0B0B0C)), center, size.maxDimension * .7f))
        val cx = size.width / 2; val cy = size.height * .47f
        val hh = min(size.height * .34f, size.width * .3f)
        drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .38f * (.3f + .7f * lit)), Color.Transparent), Offset(cx, cy), hh * 1.6f), hh * 1.6f, Offset(cx, cy))
        val B = hh * .5f; val nk = hh * .1f; val y1 = hh * .62f; val tp = hh * .9f
        val body = Path().apply {
            moveTo(cx - B * .9f, cy - tp); lineTo(cx + B * .9f, cy - tp); lineTo(cx + B, cy - y1); lineTo(cx + nk, cy)
            lineTo(cx + B, cy + y1); lineTo(cx + B * .9f, cy + tp); lineTo(cx - B * .9f, cy + tp); lineTo(cx - B, cy + y1)
            lineTo(cx - nk, cy); lineTo(cx - B, cy - y1); close()
        }
        drawPath(body, Brush.verticalGradient(listOf(glass.copy(alpha = .16f), glass.copy(alpha = .05f), glass.copy(alpha = .16f)), cy - tp, cy + tp))
        // 위 · 아래 액체(반쯤 흐른 모양)
        val top = Path().apply { moveTo(cx - B * .62f, cy - y1 * .55f); lineTo(cx + B * .62f, cy - y1 * .55f); lineTo(cx + nk * .6f, cy - hh * .04f); lineTo(cx - nk * .6f, cy - hh * .04f); close() }
        val bot = Path().apply { moveTo(cx - B * .9f, cy + tp * .96f); lineTo(cx + B * .9f, cy + tp * .96f); lineTo(cx + B * .86f, cy + y1 * .95f); quadraticTo(cx, cy + y1 * .45f, cx - B * .86f, cy + y1 * .95f); close() }
        val lb = Brush.verticalGradient(listOf(liquid.copy(alpha = .95f), lerp(liquid, Color.White, .35f)))
        drawPath(top, lb); drawPath(bot, lb)
        drawLine(liquid.copy(alpha = .8f * lit), Offset(cx, cy - hh * .04f), Offset(cx, cy + y1 * .62f), hh * .014f)
        drawPath(body, Brush.linearGradient(listOf(Color.White.copy(alpha = .75f), glass.copy(alpha = .45f), Color.White.copy(alpha = .35f)), Offset(cx - B, cy - tp), Offset(cx + B, cy + tp)), style = Stroke(hh * .022f))
        // 위 · 아래 판(시계 색 금속)
        val plate = Brush.verticalGradient(listOf(lerp(clock, Color.White, .5f), clock, lerp(clock, Color.Black, .45f)))
        drawRoundRect(plate, Offset(cx - B * 1.1f, cy - tp - hh * .09f), androidx.compose.ui.geometry.Size(B * 2.2f, hh * .09f), androidx.compose.ui.geometry.CornerRadius(hh * .02f))
        drawRoundRect(plate, Offset(cx - B * 1.1f, cy + tp), androidx.compose.ui.geometry.Size(B * 2.2f, hh * .09f), androidx.compose.ui.geometry.CornerRadius(hh * .02f))
        drawCircle(lerp(light, Color.White, .6f).copy(alpha = lit), hh * .025f, Offset(cx, cy))
    }
}
