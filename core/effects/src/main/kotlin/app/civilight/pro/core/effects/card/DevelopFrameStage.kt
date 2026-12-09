package app.civilight.pro.core.effects.card

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as ACanvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassSim
import app.civilight.pro.core.effects.hourglass.TiltSpring
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.Lq3Frame
import app.civilight.pro.core.effects.stage.Lq3Stage
import app.civilight.pro.core.effects.stage.ShaderCache
import app.civilight.pro.core.effects.stage.StageFailure
import app.civilight.pro.core.effects.stage.drawShaderLowRes
import app.civilight.pro.core.effects.stage.MAX_STAGE_DENSITY
import app.civilight.pro.core.effects.stage.StageRole
import app.civilight.pro.core.effects.stage.rememberStageClock
import app.civilight.pro.core.effects.stage.requestFrameRate
import app.civilight.pro.core.effects.stage.stageScale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 현상 액자 상태 — 누르면 320ms 눌림(3.5%) + 무지개 띠 한 번. */
@Stable
class DevelopFrameState {
    internal var pressAt by mutableLongStateOf(-1L)
    fun press() { pressAt = SystemClock.uptimeMillis() }
}

@Composable
fun rememberDevelopFrameState(): DevelopFrameState = remember { DevelopFrameState() }

/**
 * 홈 보기 「현상 액자」 — 맑은 아크릴 두 장 사이의 표지 그림(네 모서리 45°, 판 다리 = 짧은 변의 8%).
 * 뒤 무대는 모래시계 무대에서 몸 · 빛 고리 · 빛줄기를 뺀 것(실 · 번짐 · 카드 뒤 넓은 번짐 · 옅은 금 먼지 일곱 점).
 *
 * @param cover 표지 그림. 긴 변 1024px로 줄여 쓴다. null이면 [icon] 각인(흰 글리프 · 검은 바탕 그림), 그것도 없으면 앱 마크 각인
 * @param coverNext · [coverMix] 넘기는 동안 다음 프로젝트 그림과 교차(0‥1)
 * @param lit 거짓이면 끝 칸 — 빈 아크릴(그림 없음), 빛 꺼진 무대
 */
@Composable
fun DevelopFrameStage(
    modifier: Modifier = Modifier,
    cover: ImageBitmap? = null,
    colors: HourglassColors = HourglassColors.Default,
    tilt: Offset = Offset.Zero,
    quality: EffectQuality = EffectQuality.High,
    lit: Boolean = true,
    reducedMotion: Boolean = rememberReducedMotion(),
    state: DevelopFrameState = rememberDevelopFrameState(),
    layout: HourglassLayout = HourglassLayout.Cover,
    icon: ImageBitmap? = null,
    coverNext: ImageBitmap? = null,
    coverMix: Float = 0f,
) {
    val litF = if (lit) 1f else 0f
    val sim = remember { HourglassSim() }
    Box(modifier) {
        // 뒤 무대(같은 3D 셰이더, 카드 면 상태)
        Lq3Stage(Modifier.fillMaxSize(), "현상 액자 무대", quality, reducedMotion, layout.pixelBudget, fallback = { BackFallback(it, colors, litF) }) { f, now, wDp, hDp, q ->
            sim.build(f, now, wDp, hDp, colors, litF, tilt.x, tilt.y, q, reducedMotion, layout.areaFraction, layout.areaCenter, layout.sizeScale, flip = 1f, cardScale = layout.cardScale)
        }
        val picA = remember(cover, icon, lit) { preparePicture(cover, icon, lit) }
        val picB = remember(coverNext, icon, lit) { coverNext?.let { preparePicture(it, icon, lit) } }
        val tiltNow by rememberUpdatedState(tilt)
        CardLayer(Modifier.fillMaxSize(), picA, picB, coverMix, colors, { tiltNow }, quality, reducedMotion, state, layout)
    }
}

/** 그림 준비: 긴 변 1024px 상한. 각인이면 kind = 1. */
internal class Picture(val bitmap: Bitmap, val engraved: Boolean)

internal fun preparePicture(cover: ImageBitmap?, icon: ImageBitmap?, lit: Boolean): Picture {
    if (!lit) return Picture(blank, true)                       // 끝 칸: 빈 아크릴
    if (cover != null) return Picture(capped(cover.asAndroidBitmap()), false)
    return Picture(capped(icon?.asAndroidBitmap() ?: defaultMark), true)
}

private fun capped(b: Bitmap): Bitmap {
    val long = max(b.width, b.height)
    if (long <= 1024) return b
    val k = 1024f / long
    return Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true)
}

private val blank: Bitmap by lazy { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) } }

/** 앱 마크(펜촉 불꽃) 각인용 — 흰 글리프 · 검은 바탕 2:3. 원본 liquid.py NIB_FLAME 경로. */
private val defaultMark: Bitmap by lazy {
    val w = 400; val h = 600
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = ACanvas(b); c.drawColor(android.graphics.Color.BLACK)
    val p = android.graphics.Path()
    // NIB_FLAME(아이콘 108 격자) → 가운데로
    val pts = floatArrayOf(54f, 86f, 40.5f, 63.5f, 46f, 43.5f, 52f, 52.5f, 57f, 22f, 68.5f, 53.5f, 67.5f, 63.5f)
    val s = 6.2f; val ox = w / 2f - 54f * s; val oy = h / 2f - 54f * s
    p.moveTo(ox + pts[0] * s, oy + pts[1] * s)
    p.lineTo(ox + pts[2] * s, oy + pts[3] * s)
    p.quadTo(ox + 38f * s, oy + 52f * s, ox + pts[4] * s, oy + pts[5] * s)
    p.quadTo(ox + 48f * s, oy + 50f * s, ox + pts[6] * s, oy + pts[7] * s)
    p.quadTo(ox + 50f * s, oy + 38f * s, ox + pts[8] * s, oy + pts[9] * s)
    p.quadTo(ox + 70f * s, oy + 40f * s, ox + pts[10] * s, oy + pts[11] * s)
    p.lineTo(ox + pts[12] * s, oy + pts[13] * s); p.close()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    c.drawPath(p, paint)
    paint.color = android.graphics.Color.BLACK; paint.strokeWidth = 3f * s
    c.drawLine(ox + 54f * s, oy + 69f * s, ox + 54f * s, oy + 87f * s, paint)
    b
}

@Composable
internal fun CardLayer(
    modifier: Modifier, a: Picture, b: Picture?, mix: Float, colors: HourglassColors, tilt: () -> Offset, quality: EffectQuality,
    rm: Boolean, state: DevelopFrameState, layout: HourglassLayout, hardness: Float = 1f,
) {
    if (hardness <= 0f) return
    if (Build.VERSION.SDK_INT < 33 || EffectsDebug.forceFallback.value) { CardFallback(modifier, a, layout); return }
    val shader = remember(EffectsDebug.forceShaderFailure.value) { ShaderCache.create("현상 액자(card)", CARD_AGSL) }
    val failure = remember(shader) { StageFailure() }
    if (shader == null || failure.failed) { CardFallback(modifier, a, layout); return }
    CardShaderLayer(modifier, shader, failure, a, b, mix, colors, tilt, quality, rm, state, layout, hardness)
}

@RequiresApi(33)
@Composable
private fun CardShaderLayer(
    modifier: Modifier, shader: RuntimeShader, failure: StageFailure, a: Picture, b: Picture?, mix: Float, colors: HourglassColors,
    tilt: () -> Offset, quality: EffectQuality, rm: Boolean, state: DevelopFrameState, layout: HourglassLayout, hardness: Float,
) {
    val spring = remember { TiltSpring() }
    val tint = remember { Lq3Frame() }
    val layer = rememberGraphicsLayer()
    // 카드는 재지 않고 뒤 무대(또는 홈 무대)가 자리 잡은 칸을 따라간다 — 한 화면에서 두 시계가 함께 재면 한 번 느려질 때 두 칸이 내려감.
    val clock = rememberStageClock(running = !rm, quality = quality, role = StageRole.Follow, tag = "현상 액자")
    val shA = remember(a) { BitmapShader(a.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR } }
    val pb = b ?: a
    val shB = remember(pb) { BitmapShader(pb.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR } }
    Box(modifier.requestFrameRate(clock.runFps, clock.go).drawBehind {
        val now = clock.ms.longValue.toDouble()
        val wDp = size.width / density; val hDp = size.height / density
        // 표지 그림이 흐려지지 않게 칸 밀도의 1.5배(최대 2배, 카드 셰이더는 가벼움 — 원본 0.7–1ms). 멈춘 그림은 2배.
        val cardDensity = if (rm) MAX_STAGE_DENSITY else min(MAX_STAGE_DENSITY, clock.tier.density * CARD_DENSITY_K)
        val s = stageScale(density, wDp, hDp, layout.pixelBudget * 2.5f, cardDensity)
        drawShaderLowRes(layer, shader, s, "현상 액자", failure) { pw, ph ->
            // 기울기는 그릴 때만 읽고 지켜보지 않는다 — 센서 값마다 다시 그리면 그리는 횟수 상한이 깨짐(시계가 다시 그림).
            val tl = Snapshot.withoutReadObservation { tilt() }
            spring.step(now, tl.x, tl.y, rm)
            val tt = (now / 1000.0 % 10000.0).toFloat()
            val idle = if (rm) 0f else 1f
            val nu = if (state.pressAt >= 0) ((now - state.pressAt) / 320.0).toFloat() else 1f
            val nk = if (nu > 0f && nu < 1f) nu else 0f
            val press = if (nk > 0f && !rm) 1 - .035f * sin(PI.toFloat() * min(1f, nk * 1.6f)) else 1f
            HourglassSim.tint(tint, colors, 1f)
            shader.setFloatUniform("uRes", pw.toFloat(), ph.toFloat())
            shader.setFloatUniform("uScale", s)
            shader.setFloatUniform("uT", if (rm) 7f else tt)
            shader.setFloatUniform("uOff", if (layout.areaFraction < 1f) wDp * (layout.areaCenter - .5f) else 0f)
            shader.setFloatUniform("uRot", (if (rm) 0f else spring.g * .55f) + idle * .06f * sin(tt * .45f), (if (rm) 0f else spring.p * .9f) + idle * .045f * sin(tt * .33f + 1f), 1f, 1f)
            shader.setFloatUniform("uHue", tint.hue)
            shader.setFloatUniform("uGt", tint.gt)
            shader.setInputShader("uImgA", shA); shader.setInputShader("uImgB", shB)
            shader.setFloatUniform("uSzA", a.bitmap.width.toFloat(), a.bitmap.height.toFloat())
            shader.setFloatUniform("uSzB", pb.bitmap.width.toFloat(), pb.bitmap.height.toFloat())
            shader.setFloatUniform("uMix", if (b == null) 0f else clamp01(mix))
            shader.setFloatUniform("uKnd", if (a.engraved) 1f else 0f, if (pb.engraved) 1f else 0f, if (layout.areaFraction < 1f) layout.areaFraction else 0f, layout.cardScale * press)
            shader.setFloatUniform("uShp", 0f, 0f, if (rm) 1f else 0f, 2f)
            shader.setFloatUniform("uFx", hardness, if (nk > 0f) (if (rm) 1f else nk) else 1f, 0f, 1f)
        }
    })
}

/** 카드 밀도 = 칸 밀도 × 이 값(최대 [MAX_STAGE_DENSITY]). 1.34 → 2.0, 1.0 → 1.5, 0.67 → 1.0. */
private const val CARD_DENSITY_K = 1.5f

/** 대체(API 29–32): 깎인 팔각 판에 그림 + 판 두 장 윤곽(정지 그림). */
@Composable
private fun CardFallback(modifier: Modifier, a: Picture, layout: HourglassLayout) {
    val img = remember(a) { a.bitmap.asImageBitmap() }
    Canvas(modifier) {
        val nr = min(size.width * 1.55f, size.height) * layout.cardScale
        val cx = size.width / 2; val cy = size.height * .47f
        fun oct(hw: Float, hh: Float, c: Float, dx: Float = 0f, dy: Float = 0f) = Path().apply {
            moveTo(cx + dx - hw + c, cy + dy - hh); lineTo(cx + dx + hw - c, cy + dy - hh); lineTo(cx + dx + hw, cy + dy - hh + c)
            lineTo(cx + dx + hw, cy + dy + hh - c); lineTo(cx + dx + hw - c, cy + dy + hh); lineTo(cx + dx - hw + c, cy + dy + hh)
            lineTo(cx + dx - hw, cy + dy + hh - c); lineTo(cx + dx - hw, cy + dy - hh + c); close()
        }
        val hw = .66f * nr; val hh = .96f * nr; val c = .105f * nr
        drawPath(oct(hw, hh, c, .055f * nr, .065f * nr), Color.White.copy(alpha = .35f), style = Stroke(1.2f * density))
        val front = oct(hw, hh, c)
        drawPath(front, Color.White.copy(alpha = .05f))
        if (!a.engraved) {
            val inner = oct(hw - .08f * nr, hh - .08f * nr, (.105f - .08f * .5858f) * nr)
            clipPath(inner) {
                val iw = 2 * (hw - .08f * nr); val ih = 2 * (hh - .08f * nr)
                drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((cx - iw / 2).toInt(), (cy - ih / 2).toInt()), IntSize(iw.toInt(), ih.toInt()))
            }
        }
        drawPath(front, Brush.linearGradient(listOf(Color.White.copy(alpha = .9f), Color.White.copy(alpha = .25f)), Offset(cx - hw, cy - hh), Offset(cx + hw, cy + hh)), style = Stroke(1.5f * density))
    }
}

/** 대체(API 29–32) 뒤 무대: 먹 바탕 + 광원 색 번짐. */
@Composable
internal fun BackFallback(modifier: Modifier, colors: HourglassColors, lit: Float) {
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF1A1A1C), Color(0xFF0B0B0C)), center, size.maxDimension * .7f))
        val r = min(size.width, size.height) * .7f
        drawCircle(Brush.radialGradient(listOf(colors.light.copy(alpha = .22f * (.3f + .7f * lit)), Color.Transparent), Offset(size.width / 2, size.height * .47f), r), r, Offset(size.width / 2, size.height * .47f))
    }
}
