package app.civilight.pro.core.effects.liquid

import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.effects.stage.FramePacing
import app.civilight.pro.core.effects.stage.ShaderCache
import app.civilight.pro.core.effects.stage.StageLadder
import app.civilight.pro.core.effects.stage.rememberInheritedTier
import app.civilight.pro.core.effects.stage.requestFrameRate
import app.civilight.pro.core.effects.stage.StageFailure
import app.civilight.pro.core.effects.stage.MAX_STAGE_DENSITY
import app.civilight.pro.core.effects.stage.drawShaderLowRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 색 토큰(선형). glow #6C46C4 · markLine #A08F7C · 먹 #111111. 밝은 종이에서는 그림자 · 잉크도 먹. */
private fun lin(c: Long): FloatArray {
    fun ch(v: Long) = Math.pow((v and 0xFF) / 255.0, 2.2).toFloat()
    return floatArrayOf(ch(c shr 16), ch(c shr 8), ch(c))
}
private val K1 = lin(0x6C46C4); private val K2 = lin(0xA08F7C); private val INK = lin(0x111111)

/**
 * 2D 액체 은 덮개의 공통 틀. [build]가 null을 돌려주면 아무것도 그리지 않는다.
 * - 해상도: [inheritTier](전환 · 녹음 물결)면 도는 동안 무대가 자리 잡은 칸을 이어받은 밀도 · 칸 픽셀 상한([rememberInheritedTier]).
 *   그 밖(순간 효과 · 멈춘 그림)은 화면 밀도(최대 2배) × 품질(높음 1 · 보통 .85 · 낮음 .7) — 스플래시 글자 등이 흐려지지 않게.
 * - 도는 동안만 「전환 주사율」([LocalEffectsPacing])을 요청하고, 시계도 그 횟수까지만 돈다.
 * - API 33 미만 · 셰이더 실패: 같은 조각을 Canvas로 단색 은 모양으로 그린다([drawLiqFallback]).
 * @param dark 뒤 바탕이 어두운지(먹 바탕 = 어두운 스튜디오 반사, 종이 = 밝은 스튜디오)
 * @param running 참인 동안만 프레임마다 다시 그림
 */
@Composable
internal fun LiqOverlay(
    modifier: Modifier,
    tag: String,
    dark: Boolean,
    quality: EffectQuality,
    running: Boolean,
    needsAtlas: Boolean = false,
    inheritTier: Boolean = true,
    build: (f: LiqParts, now: Long, wDp: Float, hDp: Float) -> Boolean,
) {
    val parts = remember { LiqParts() }
    val fps = LocalEffectsPacing.current.transitionFps
    val clock = rememberRunClock(running, fps)
    val tier = rememberInheritedTier(quality)
    val mod = modifier.requestFrameRate(fps, running)
    val atlasReady = if (needsAtlas) rememberAtlas() else remember { mutableStateOf(true) }
    val useShader = Build.VERSION.SDK_INT >= 33 && !EffectsDebug.forceFallback.value
    if (!useShader) { LiqFallback(mod, parts, clock, build); return }
    val shader = remember(EffectsDebug.forceShaderFailure.value) { ShaderCache.create("액체 은 2D(liq)", LIQ_AGSL) }
    val failure = remember(shader) { StageFailure() }
    if (shader == null || failure.failed) { LiqFallback(mod, parts, clock, build); return }
    if (needsAtlas && !atlasReady.value) { Box(mod); return }
    LiqShaderOverlay(mod, tag, shader, failure, parts, clock, dark, quality, if (running && inheritTier) tier.density else null, needsAtlas, build)
}

@RequiresApi(33)
@Composable
private fun LiqShaderOverlay(
    modifier: Modifier, tag: String, shader: RuntimeShader, failure: StageFailure, parts: LiqParts, clock: State<Long>,
    dark: Boolean, quality: EffectQuality, tierDensity: Float?, needsAtlas: Boolean, build: (LiqParts, Long, Float, Float) -> Boolean,
) {
    val layer = rememberGraphicsLayer()
    val atlas = remember(needsAtlas) {
        val b = if (needsAtlas) LiqAtlas.get() else android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    }
    Box(modifier.drawBehind {
        val now = clock.value
        val wDp = size.width / density; val hDp = size.height / density
        parts.clear()
        if (!build(parts, now, wDp, hDp) || parts.n == 0) return@drawBehind
        val s = if (tierDensity != null) StageLadder.scale(density, wDp, hDp, tierDensity, StageLadder.pixelCap(tierDensity))
        else min(density, MAX_STAGE_DENSITY) * when (quality) { EffectQuality.High -> 1f; EffectQuality.Medium -> .85f; EffectQuality.Low -> .7f }
        drawShaderLowRes(layer, shader, s, tag, failure) { pw, ph ->
            shader.setFloatUniform("uRes", pw.toFloat(), ph.toFloat())
            shader.setFloatUniform("uScale", pw / wDp)
            shader.setFloatUniform("uT", if (parts.t.isNaN()) (now % 100_000L) / 1000f else parts.t)
            shader.setFloatUniform("uDark", if (dark) 1f else 0f)
            shader.setFloatUniform("uIr", .5f)
            shader.setFloatUniform("uK1", K1); shader.setFloatUniform("uK2", K2)
            shader.setFloatUniform("uInk", INK); shader.setFloatUniform("uShc", INK)
            shader.setFloatUniform("uN", parts.n.toFloat())
            shader.setFloatUniform("uR", parts.r); shader.setFloatUniform("uP", parts.p); shader.setFloatUniform("uQ", parts.q)
            shader.setFloatUniform("uRip", parts.rip)
            shader.setFloatUniform("uEnc", LiqAtlas.ENC)
            shader.setFloatUniform("uGold", parts.gold)
            shader.setInputShader("uAtlas", atlas)
        }
    })
}

/**
 * 돌 때만 도는 시계(ms, uptime 기준). 직전에 바꾼 뒤 [FramePacing.capMs]([fps]) 안이면 값을 바꾸지 않아
 * 이 시계를 읽는 그림은 [fps]까지만 다시 그린다(처음 값 = 「전환 주사율」).
 */
@Composable
internal fun rememberRunClock(running: Boolean, fps: Int = LocalEffectsPacing.current.transitionFps): State<Long> {
    val clock = remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    val cap = FramePacing.capMs(fps)
    LaunchedEffect(running, cap) {
        if (!running) { clock.longValue = android.os.SystemClock.uptimeMillis(); return@LaunchedEffect }
        var last = 0L; var has = false
        while (true) withFrameNanos { ns ->
            val ms = ns / 1_000_000
            if (!has || ms - last >= cap) { last = ms; has = true; clock.longValue = android.os.SystemClock.uptimeMillis() }
        }
    }
    return clock
}

@Composable
private fun rememberAtlas(): State<Boolean> {
    val ready = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { LiqAtlas.get() }; ready.value = true }
    return ready
}

/** API 29–32 · 셰이더 실패 대체: 같은 조각을 단색 은(위가 밝은 그라디언트)으로. 녹아 붙음 · 반사는 없음. */
@Composable
private fun LiqFallback(modifier: Modifier, parts: LiqParts, clock: State<Long>, build: (LiqParts, Long, Float, Float) -> Boolean) {
    Canvas(modifier) {
        val now = clock.value
        parts.clear()
        if (!build(parts, now, size.width / density, size.height / density)) return@Canvas
        drawLiqFallback(parts)
    }
}

internal fun DrawScope.drawLiqFallback(f: LiqParts) {
    val d = density
    val silver = Brush.verticalGradient(listOf(Color(0xFFF2F3F5), Color(0xFF9EA2AA), Color(0xFFD9DCE1)))
    for (i in 0 until f.n) {
        val j = i * 4; val r = f.r; val p = f.p
        when (f.kind[i]) {
            1 -> drawRoundRect(silver, Offset((r[j] - r[j + 2]) * d, (r[j + 1] - r[j + 3]) * d), Size(2 * r[j + 2] * d, 2 * r[j + 3] * d), CornerRadius(p[j + 1] * d))
            2 -> drawRoundRect(silver, Offset((r[j] - r[j + 2]) * d, (r[j + 1] - r[j + 3]) * d), Size(2 * r[j + 2] * d, 2 * r[j + 3] * d), CornerRadius(p[j + 1] * d), style = Stroke(2 * p[j + 2] * d))
            3 -> if (r[j + 2] > 0f) drawCircle(silver, r[j + 2] * d, Offset(r[j] * d, r[j + 1] * d))
            4 -> drawLine(silver, Offset(r[j] * d, r[j + 1] * d), Offset(r[j + 2] * d, r[j + 3] * d), 2 * max(p[j + 1], p[j + 2]) * d, StrokeCap.Round)
            6 -> {   // 모양 아틀라스(스플래시): 물방울 → 「C」는 은 원, 글자로 넘어가면 글자를 섞음
                val sc = r[j + 2]; val m = p[j + 3]; val toWord = p[j + 2] > 14.5f
                val c = Offset(r[j] * d, r[j + 1] * d)
                if (!toWord || m < .5f) drawCircle(silver, 58 * sc * d * (if (toWord) 1 - m * 2 else 1f), c)
                if (toWord) drawContext.canvas.nativeCanvas.drawText("Civilight", c.x, c.y + 50 * sc * d, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb((255 * m).toInt(), 0xD9, 0xDC, 0xE1); textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 150 * sc * d; typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
                })
            }
            7 -> {
                val path = Path(); val w = size.width; val n = 24
                for (k in 0..n) { val x = w * k / n; val y = (r[j + 1] + LiqParts.wave(x / d, p[j + 1], p[j + 2], p[j + 3])) * d; if (k == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                for (k in n downTo 0) { val x = w * k / n; path.lineTo(x, (r[j + 2] + .8f * LiqParts.wave(x / d, p[j + 1], p[j + 2], p[j + 3])) * d) }
                path.close(); drawPath(path, silver)
            }
            8 -> {
                val cnt = p[j + 1].toInt(); val c = Offset(r[j] * d, r[j + 1] * d)
                for (k in 0 until cnt) {
                    val a = k * 6.2832f / cnt - p[j + 3]
                    drawLine(silver, c + Offset(cos(a), sin(a)) * (r[j + 2] * d), c + Offset(cos(a), sin(a)) * ((r[j + 2] + r[j + 3] * .7f) * d), p[j + 2] * d, StrokeCap.Round)
                }
            }
        }
    }
}
