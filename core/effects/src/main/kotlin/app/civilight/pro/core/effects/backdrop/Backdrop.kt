package app.civilight.pro.core.effects.backdrop

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.channels.Channel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 뒤 배경 처리(설정 › 화면 효과 › 뒤 배경 처리). 원본: focus.py(가 · 나) · README 5-5절.
 * - [DimOnly] 어둡게만(처음 값) — 먹 스크림 32%(M3 ScrimTokens)
 * - [Blur] 배경 블러 — 뒤 화면 16dp 흐림 + 스크림 32%. API 31 미만이면 흐림 없이 스크림 40%
 * - [Frosted] 서리유리 — 뒤 화면은 선명, 앞 면(시트 · 창)이 반투명 종이 + 그 아래만 흐림([FrostStrength])
 */
enum class BackdropMode { DimOnly, Blur, Frosted }

/**
 * 서리유리 세기 셋(캡슐바). 종이 비율 · 흐림 · 채도 · 밝기 = 원본 GLASS_LV.
 * 강하게 44% · 10px / 적당히 34% · 6px(처음 값 제안) / 약하게 24% · 4px
 */
enum class FrostStrength(val paperAlpha: Float, val blur: Dp, val saturation: Float, val brightness: Float) {
    Strong(.44f, 10.dp, 1.2f, 1.04f),
    Medium(.34f, 6.dp, 1.15f, 1.02f),
    Weak(.24f, 4.dp, 1.1f, 1f),
}

/** 이 기기에서 흐림을 쓸 수 있는지(API 31+). 창 블러 설정 · 배터리 절약은 부르는 쪽이 더 따진다. */
val canBlurBackdrop: Boolean get() = Build.VERSION.SDK_INT >= 31

/** 뒤 배경 열림 정도 — 열 때 200ms 표준, 닫을 때 150ms 표준(부르는 쪽 animateFloatAsState). 동작 줄이기면 바로 끝 값. */
object BackdropMotion {
    const val OPEN_MS = 200
    const val CLOSE_MS = 150
    const val BLUR_DP = 16
    const val SCRIM = .32f
    const val SCRIM_NO_BLUR = .40f
}

/**
 * 뒤 화면(앞 면에 가려지는 화면)에 건다. [Blur]면 열림 [progress]만큼 흐려진다(API 31+, 그 아래는 그대로).
 * 다른 모드에서는 아무것도 하지 않는다.
 */
fun Modifier.backdropBehind(mode: BackdropMode, progress: Float): Modifier =
    if (mode == BackdropMode.Blur && canBlurBackdrop && progress > 0f) graphicsLayer {
        val r = BackdropMotion.BLUR_DP.dp.toPx() * progress
        renderEffect = BlurEffect(r, r, TileMode.Decal)
    } else this

/**
 * 스크림 층(뒤 화면과 앞 면 사이에 화면 가득). 서리유리면 스크림 없음.
 * 어둡게만 32% · 배경 블러 32%(흐림 못 하면 40%).
 */
fun Modifier.backdropScrim(mode: BackdropMode, progress: Float, scrim: Color = Color.Black): Modifier = drawBehind {
    val a = when (mode) {
        BackdropMode.DimOnly -> BackdropMotion.SCRIM
        BackdropMode.Blur -> if (canBlurBackdrop) BackdropMotion.SCRIM else BackdropMotion.SCRIM_NO_BLUR
        BackdropMode.Frosted -> 0f
    }
    if (a > 0f && progress > 0f) drawRect(scrim, alpha = a * progress)
}

/**
 * 서리유리용 — 뒤 화면을 한 번 그려 둔 층. 뒤 화면에 [frostSource], 앞 면에 [frostedPanel].
 * Compose에는 backdrop-filter가 없어서, 뒤 화면을 층에 기록해 앞 면 자리에서 흐림 · 채도 · 밝기를 걸어 다시 그린다.
 */
@Stable
class FrostCapture internal constructor(internal val source: GraphicsLayer, internal val blurred: GraphicsLayer) {
    internal var sourceOrigin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberFrostCapture(): FrostCapture {
    val a = rememberGraphicsLayer(); val b = rememberGraphicsLayer()
    return remember(a, b) { FrostCapture(a, b) }
}

/** 뒤 화면에 건다 — 그리는 내용을 [capture]에 기록하고 그대로 보인다. */
fun Modifier.frostSource(capture: FrostCapture): Modifier = this
    .onGloballyPositioned { capture.sourceOrigin = it.positionOnScreen() }
    .drawWithContent {
        capture.source.record { this@drawWithContent.drawContent() }
        drawLayer(capture.source)
    }

/**
 * 앞 면(시트 · 창 바탕)에 건다. [mode]가 [BackdropMode.Frosted]면 그 아래 뒤 화면을 흐려 깔고 종이색을 [FrostStrength.paperAlpha]만큼 덮는다.
 * 그 밖의 모드 · API 31 미만이면 불투명 종이([paper]).
 */
fun Modifier.frostedPanel(mode: BackdropMode, strength: FrostStrength, paper: Color, capture: FrostCapture?): Modifier {
    if (mode != BackdropMode.Frosted || capture == null || !canBlurBackdrop) return drawBehind { drawRect(paper) }
    return composed {
        // 자리(화면 좌표). 다시 그려도 남아 있어야 함(재구성 때 0으로 돌아가지 않게).
        // 메뉴(Popup)는 열릴 때 바깥 graphicsLayer 크기 변화(.8 → 1)가 걸리는데, 이것은 onGloballyPositioned를 다시 부르지 않음 —
        // 그래서 자리가 잡힐 때마다 짧은 동안(700ms) 프레임마다 다시 읽어 끝 자리에 맞춘다(그 뒤에는 프레임을 깨우지 않음).
        var pos by remember { mutableStateOf(Offset.Zero) }
        val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val placed = remember { Channel<Unit>(Channel.CONFLATED) }   // 상태가 아니라 신호 — 재구성을 부르지 않게
        LaunchedEffect(placed) {
            for (x in placed) {
                val t0 = withFrameMillis { it }
                while (true) {
                    val now = withFrameMillis { it }
                    coords[0]?.takeIf { it.isAttached }?.let { val o = it.positionOnScreen(); if (o != pos) pos = o }
                    if (now - t0 > 700) break
                }
            }
        }
        Modifier.onGloballyPositioned { coords[0] = it; pos = it.positionOnScreen(); placed.trySend(Unit) }.drawBehind {
            val origin = pos
            val r = strength.blur.toPx()
            val blurred = capture.blurred
            blurred.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            blurred.colorFilter = ColorFilter.colorMatrix(satBright(strength.saturation, strength.brightness))
            blurred.record(size = capture.source.size) { drawLayer(capture.source) }
            val d = capture.sourceOrigin - origin
            clipRect { translate(d.x, d.y) { drawLayer(blurred) } }
            drawRect(paper.copy(alpha = strength.paperAlpha))
        }
    }
}

/** 채도 · 밝기 행렬(CSS saturate() · brightness()와 같은 식). */
private fun satBright(s: Float, b: Float): ColorMatrix {
    val m = ColorMatrix(); m.setToSaturation(s)
    val v = m.values
    for (i in 0 until 3) for (j in 0 until 3) v[i * 5 + j] *= b
    return m
}

/**
 * 글자 번짐 그림자(halo) — 서리유리 위 글자 뒤에 종이색이 깔리게(원본 text-shadow 네 겹: 1 · 2 · 4px + 8px 70%의 근사).
 * 서리유리일 때만 쓰고, 단추 · 선택된 칸 글자에는 쓰지 않는다.
 */
fun TextStyle.withFrostHalo(paper: Color, blur: Float = 6f): TextStyle = copy(shadow = Shadow(paper.copy(alpha = .85f), Offset.Zero, blur))
