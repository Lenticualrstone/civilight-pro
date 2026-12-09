package app.civilight.pro.core.effects.seal

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as ACanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.effects.clamp01
import app.civilight.pro.core.effects.liquid.rememberRunClock
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.effects.stage.ShaderCache
import app.civilight.pro.core.effects.stage.StageFailure
import app.civilight.pro.core.effects.stage.StageLadder
import app.civilight.pro.core.effects.stage.StageTier
import app.civilight.pro.core.effects.stage.rememberInheritedTier
import app.civilight.pro.core.effects.stage.requestFrameRate
import app.civilight.pro.core.effects.stage.MAX_STAGE_DENSITY
import app.civilight.pro.core.effects.stage.drawShaderLowRes
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * 밀랍 봉인 상태. [lock] = 붓고 눌러 굳힘(1500ms), [unlock] = 금이 가고 조각이 밀려남(1100ms). 시간은 선형(곡선은 셰이더 안).
 */
@Stable
class WaxSealState(locked: Boolean = true) {
    internal var t by mutableFloatStateOf(if (locked) 1f else 0f)
    internal var b by mutableFloatStateOf(0f)
    internal var animKey by mutableStateOf<Char?>(null)
    internal var animAt by mutableLongStateOf(-1L)
    var locked by mutableStateOf(locked); private set
    val animating: Boolean get() = animKey != null

    fun lock() { b = 0f; t = 0f; animKey = 't'; animAt = SystemClock.uptimeMillis(); locked = true }
    fun unlock() { t = 1f; b = 0f; animKey = 'b'; animAt = SystemClock.uptimeMillis(); locked = false }

    companion object {
        const val LOCK_MS = 1500
        const val UNLOCK_MS = 1100
    }
}

@Composable
fun rememberWaxSealState(locked: Boolean = true) = remember { WaxSealState(locked) }

/** 밀랍 색 — 진홍(사용자 결정). 바탕색 · 반사색 · 금속감. */
private val CRIMSON = Color(0xFF8B1E2B)
private val SPEC = Color(0xFFA08F7C)
private const val METAL = .06f

private fun lin(c: Color) = floatArrayOf(Math.pow(c.red.toDouble(), 2.2).toFloat(), Math.pow(c.green.toDouble(), 2.2).toFloat(), Math.pow(c.blue.toDouble(), 2.2).toFloat())

/**
 * 큰 연출 — 진홍 밀랍 봉인(기밀 서고 잠금 · 풀기). 정지 그림이고, 잠글 때 · 풀 때만 돈다.
 * 해상도: 멈춘 그림은 화면 밀도(최대 2배) × 품질 sealRes(1 · .85 · .65) · 그림자 표본 sealSamples(4 · 3 · 2)로 또렷하게.
 * 도는 동안은 무대가 자리 잡은 칸을 이어받는다(칸 밀도 · 칸 픽셀 상한 · 칸 품질의 표본 수), 「전환 주사율」을 요청한다.
 * 동작 줄이기면 끝 그림으로 바로.
 * @param paper 봉인이 놓인 종이 색(화면 바탕)
 */
@Composable
fun WaxSeal(
    modifier: Modifier = Modifier,
    state: WaxSealState = rememberWaxSealState(),
    paper: Color = Color(0xFFF3EFE7),
    quality: EffectQuality = EffectQuality.High,
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    LaunchedEffect(state.animAt, reducedMotion) {
        val k = state.animKey ?: return@LaunchedEffect
        if (reducedMotion) { if (k == 't') state.t = 1f else state.b = 1f; state.animKey = null; return@LaunchedEffect }
        delay((if (k == 't') WaxSealState.LOCK_MS else WaxSealState.UNLOCK_MS) + 40L); state.animKey = null
        if (k == 't') state.t = 1f else state.b = 1f
    }
    val clock = rememberRunClock(state.animating && !reducedMotion)
    fun values(now: Long): Pair<Float, Float> {
        val k = state.animKey ?: return state.t to state.b
        val u = clamp01((now - state.animAt).toFloat() / (if (k == 't') WaxSealState.LOCK_MS else WaxSealState.UNLOCK_MS))
        return if (k == 't') u to 0f else 1f to u
    }
    if (Build.VERSION.SDK_INT < 33 || EffectsDebug.forceFallback.value) { SealFallback(modifier, paper) { values(clock.value) }; return }
    val shader = remember(EffectsDebug.forceShaderFailure.value) { ShaderCache.create("밀랍 봉인(seal)", SEAL_AGSL) }
    val failure = remember(shader) { StageFailure() }
    if (shader == null || failure.failed) { SealFallback(modifier, paper) { values(clock.value) }; return }
    val tier = rememberInheritedTier(quality)
    val mod = modifier.requestFrameRate(LocalEffectsPacing.current.transitionFps, state.animating && !reducedMotion)
    SealShaderView(mod, shader, failure, paper, quality, tier) { values(clock.value) to state.animating }
}

@RequiresApi(33)
@Composable
private fun SealShaderView(
    modifier: Modifier, shader: RuntimeShader, failure: StageFailure, paper: Color, quality: EffectQuality, tier: StageTier,
    read: () -> Pair<Pair<Float, Float>, Boolean>,
) {
    val layer = rememberGraphicsLayer()
    val emb = remember { BitmapShader(Emblem.get(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR } }
    Box(modifier.drawBehind {
        val (tb, anim) = read()
        val wDp = size.width / density; val hDp = size.height / density
        val s = if (anim) StageLadder.scale(density, wDp, hDp, tier.density, StageLadder.pixelCap(tier.density))
        else min(density, MAX_STAGE_DENSITY) * quality.sealRes
        val samples = if (anim) tier.quality.sealSamples else quality.sealSamples
        drawShaderLowRes(layer, shader, s, "밀랍 봉인", failure) { pw, ph ->
            shader.setFloatUniform("uRes", pw.toFloat(), ph.toFloat())
            shader.setFloatUniform("uT", tb.first); shader.setFloatUniform("uB", tb.second)
            shader.setFloatUniform("uAlb", lin(CRIMSON)); shader.setFloatUniform("uSpec", lin(SPEC)); shader.setFloatUniform("uMet", METAL)
            shader.setFloatUniform("uPaper", lin(paper))
            shader.setFloatUniform("uZoom", 1.42f)
            shader.setFloatUniform("uQs", samples)
            shader.setInputShader("uEmb", emb)
        }
    })
}

/** API 29–32 · 셰이더 실패 대체: 진홍 원 + 새김 무늬(정지), 풀면 다섯 조각이 밀려나며 옅어짐. */
@Composable
private fun SealFallback(modifier: Modifier, paper: Color, read: () -> Pair<Float, Float>) {
    val img = remember { Emblem.get().asImageBitmap() }
    Canvas(modifier) {
        drawRect(paper)
        val (t, b) = read()
        val R0 = min(size.width, size.height) * .5f / 1.42f
        val pour = 1 - Math.pow((1 - clamp01(t / .36f)).toDouble(), 3.0).toFloat()
        val r = R0 * (.16f + .84f * pour)
        val c = center
        val fade = 1 - clamp01((b - .34f) / .66f)
        if (fade <= 0f) return@Canvas
        drawCircle(Color.Black.copy(alpha = .18f * fade), r * 1.04f, c + Offset(r * .04f, r * .05f))
        drawCircle(Brush.radialGradient(listOf(CRIMSON.copy(alpha = fade), Color(0xFF5E111B).copy(alpha = fade)), c - Offset(r * .3f, r * .3f), r * 1.6f), r, c)
        if (t > .45f) {
            val e = (r * .64f * 2).toInt()
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset((c.x - e / 2).toInt(), (c.y - e / 2).toInt()), IntSize(e, e), alpha = .22f * fade)
            drawCircle(Color.White.copy(alpha = .12f * fade), r * .66f, c, style = Stroke(r * .03f))
        }
        if (b > 0f) for (i in 0 until 5) {
            val a = (.38f + i * 1.25f); val L = r * 1.2f * clamp01(b / .34f)
            drawLine(Color(0xFF2A0A0E).copy(alpha = fade), c, c + Offset(cos(a) * L, -sin(a) * L), r * .025f)
        }
    }
}

/** 새김 무늬(512px): 점 40개 테 · 두 원 · 둘레 글자 · 가운데 네 갈래 별 + 열쇠 구멍. 원본 buildEmb + 흐림(3px 55% · 1.2px). */
internal object Emblem {
    @Volatile private var cached: Bitmap? = null
    fun get(): Bitmap = cached ?: synchronized(this) { cached ?: build().also { cached = it } }

    private fun build(): Bitmap {
        val S = 512
        val b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val x = ACanvas(b); x.drawColor(android.graphics.Color.BLACK)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        x.translate(S / 2f, S / 2f)
        for (i in 0 until 40) { val a = i / 40.0 * PI * 2; x.drawCircle((cos(a) * 236).toFloat(), (sin(a) * 236).toFloat(), 6.5f, p) }
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; x.drawCircle(0f, 0f, 218f, p)
        p.strokeWidth = 3f; x.drawCircle(0f, 0f, 158f, p)
        p.style = Paint.Style.FILL
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); p.textSize = 27f; p.textAlign = Paint.Align.CENTER
        val txt = "CIVILIGHT · 기밀 서고 · CIVILIGHT · 기밀 서고 · "
        val chars = txt.codePoints().toArray(); val step = 360f / chars.size
        val fm = p.fontMetrics
        chars.forEachIndexed { i, ch ->
            x.save(); x.rotate(i * step - 90f + step / 2); x.translate(0f, -188f)
            x.drawText(String(Character.toChars(ch)), 0f, -(fm.ascent + fm.descent) / 2, p); x.restore()
        }
        val R = 132f; val w = 20f
        val star = Path().apply { moveTo(0f, -R); lineTo(w, -w); lineTo(R, 0f); lineTo(w, w); lineTo(0f, R); lineTo(-w, w); lineTo(-R, 0f); lineTo(-w, -w); close() }
        x.drawPath(star, p)
        p.color = android.graphics.Color.BLACK
        x.drawCircle(0f, -14f, 19f, p)
        x.drawPath(Path().apply { moveTo(-9f, -6f); lineTo(9f, -6f); lineTo(14f, 40f); lineTo(-14f, 40f); close() }, p)
        // 흐림: 원본 = 3px 흐림을 55%로 겹친 뒤 1.2px 흐림
        val px = IntArray(S * S); b.getPixels(px, 0, S, 0, 0, S, S)
        val v = FloatArray(S * S) { (px[it] and 0xFF) / 255f }
        val b3 = gauss(v, S, 3f)
        for (i in v.indices) v[i] = v[i] * .45f + b3[i] * .55f
        val o = gauss(v, S, 1.2f)
        for (i in px.indices) { val g = (o[i] * 255f).toInt().coerceIn(0, 255); px[i] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g }
        b.setPixels(px, 0, S, 0, 0, S, S)
        return b
    }

    /** 분리 가우스 흐림(CSS blur(r)의 r = 표준편차). */
    private fun gauss(src: FloatArray, n: Int, sigma: Float): FloatArray {
        val rad = (sigma * 3).toInt().coerceAtLeast(1)
        val k = FloatArray(2 * rad + 1) { exp(-((it - rad) * (it - rad)) / (2 * sigma * sigma)) }
        val ks = k.sum(); for (i in k.indices) k[i] /= ks
        val tmp = FloatArray(n * n); val out = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) { var s = 0f; for (j in -rad..rad) s += src[y * n + (x + j).coerceIn(0, n - 1)] * k[j + rad]; tmp[y * n + x] = s }
        for (y in 0 until n) for (x in 0 until n) { var s = 0f; for (j in -rad..rad) s += tmp[(y + j).coerceIn(0, n - 1) * n + x] * k[j + rad]; out[y * n + x] = s }
        return out
    }
}
