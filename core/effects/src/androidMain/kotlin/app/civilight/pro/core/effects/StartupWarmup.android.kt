package app.civilight.pro.core.effects

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.effects.card.CARD_AGSL
import app.civilight.pro.core.effects.liquid.LIQ_AGSL
import app.civilight.pro.core.effects.liquid.LiqAtlas
import app.civilight.pro.core.effects.stage.LQ3_AGSL
import app.civilight.pro.core.effects.stage.ShaderCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "CivStartup"

/**
 * 첫 화면 · 시작 장면이 처음 쓰는 셰이더. 이름은 확인 화면(EffectsDebug)과 같게.
 * [children] = `uniform shader` 이름 — 예열 그리기에서 실제와 같은 꼴(BitmapShader · 선형 거르기 · CLAMP)로 채운다(GPU 프로그램 키가 같게).
 * - 3D 무대(lq3): 홈 무대(모래시계 · 액자 뒤 무대) — 가장 무거움
 * - 현상 액자(card): 홈 「현상 액자」 보기의 카드
 * - 액체 은 2D(liq): 은 스플래시(탐정 테마) 자체
 */
private class Target(val name: String, val src: String, val children: List<String>)

private val TARGETS = listOf(
    Target("3D 무대(lq3)", LQ3_AGSL, emptyList()),
    Target("현상 액자(card)", CARD_AGSL, listOf("uImgA", "uImgB")),
    Target("액체 은 2D(liq)", LIQ_AGSL, listOf("uAtlas")),
)

/** 백그라운드에서 만든 셰이더 하나(실패면 [shader] null, [error]에 까닭). */
private class Warmed(val target: Target, val shader: RuntimeShader?, val ms: Long, val error: String?)

/** 앱 전체에서 한 번 — CPU 쪽 준비(셰이더 컴파일 · 스플래시 아틀라스). */
private object Warm {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var job: Deferred<List<Warmed>>? = null
    /** 맡기기(ShaderCache.offer)는 한 번만. */
    @Volatile var handedOver = false

    fun begin(): Deferred<List<Warmed>> = job ?: synchronized(this) {
        job ?: scope.async { prepare() }.also { job = it }
    }

    private suspend fun prepare(): List<Warmed> {
        if (Build.VERSION.SDK_INT < 33) return emptyList()
        // 중간에 멈췄다 다른 스레드에서 이어질 수 있어 비동기 구간으로 잰다.
        Trace.beginAsyncSection("CivStartup:셰이더 예열(CPU)", 0)
        try {
            return coroutineScope {
                // 아틀라스(은 스플래시 글자 거리장, 768×384)도 함께 — 스플래시가 첫 그림을 기다리지 않게.
                val atlas = async { runCatching { LiqAtlas.get() } }
                val shaders = TARGETS.map { t -> async { compile(t) } }.awaitAll()
                atlas.await()
                shaders
            }
        } finally { Trace.endAsyncSection("CivStartup:셰이더 예열(CPU)", 0) }
    }

    private fun compile(t: Target): Warmed {
        if (Build.VERSION.SDK_INT < 33) return Warmed(t, null, 0, "API 33 미만")
        val t0 = SystemClock.elapsedRealtime()
        return try {
            Warmed(t, RuntimeShader(t.src), SystemClock.elapsedRealtime() - t0, null)
        } catch (e: Throwable) {
            Warmed(t, null, SystemClock.elapsedRealtime() - t0, e.message ?: e.toString())
        }
    }

    /** 만든 셰이더를 ShaderCache에 맡긴다 — 첫 화면의 remember가 컴파일 없이 가져간다. 예열 그리기가 끝난 뒤에만. */
    fun handOver(list: List<Warmed>) {
        if (handedOver || Build.VERSION.SDK_INT < 33) return
        handedOver = true
        list.forEach { w -> w.shader?.let { ShaderCache.offer(w.target.src, it, w.ms) } }
    }

    /** 예열을 기다리다 상한에 걸렸을 때: 뒤에서 마저 끝나면 맡긴다. */
    fun handOverWhenDone(job: Deferred<List<Warmed>>) { scope.launch { handOver(job.await()) } }
}

actual fun beginEffectsWarmup() { Warm.begin() }

@Composable
actual fun EffectsWarmup(onReady: () -> Unit, modifier: Modifier) {
    val ready by rememberUpdatedState(onReady)
    var drawing by remember { mutableStateOf<List<Warmed>?>(null) }
    LaunchedEffect(Unit) {
        // 같은 프로세스에서 이미 예열했으면(화면만 다시 만든 따뜻한 시작) 렌더 스레드의 GPU 프로그램도 남아 있다 — 바로 준비됨.
        if (Warm.handedOver) { ready(); return@LaunchedEffect }
        val t0 = SystemClock.uptimeMillis()
        startupMark("예열 기다림 시작")
        val job = Warm.begin()
        val finished = withTimeoutOrNull(WARMUP_MAX_MS) {
            val list = job.await()
            list.forEach { w ->
                EffectsDebug.compileResults[w.target.name] = w.error
                if (w.shader != null) EffectsDebug.compileMs[w.target.name] = w.ms
                startupMark("셰이더 컴파일(백그라운드) · ${w.target.name} ${w.ms}ms" + (w.error?.let { " 실패: $it" } ?: ""))
            }
            if (list.any { it.shader != null }) {
                // 빈 바탕 프레임 아래에서 한 번 그린다 → 그 프레임을 렌더 스레드가 마칠 때까지(= 다음다음 프레임이 시작될 때까지) 기다린다.
                drawing = list
                repeat(3) { withFrameNanos { } }
            }
            list
        }
        drawing = null
        if (finished != null) Warm.handOver(finished)
        // 상한에 걸렸으면 예열은 뒤에서 마저 하고, 끝나면 맡긴다(그리기 예열은 없음 — 첫 화면이 그때 GPU 프로그램을 만든다).
        else Warm.handOverWhenDone(job)
        startupMark("예열 끝 ${SystemClock.uptimeMillis() - t0}ms" + if (finished == null) " (상한 ${WARMUP_MAX_MS}ms에 걸림)" else "")
        ready()
    }
    val list = drawing
    if (list != null && Build.VERSION.SDK_INT >= 33) WarmDraw(list, modifier)
}

/** 예열 그리기: 셰이더마다 4×4px 화면 밖 층(실제 무대와 같은 Offscreen 층)에 그리고 1dp 칸에 찍는다. 장면 아래라 보이지 않는다. */
@RequiresApi(33)
@Composable
private fun WarmDraw(list: List<Warmed>, modifier: Modifier) {
    // 대상 수는 고정(TARGETS) — 층을 같은 차례로 만든다.
    val layers = TARGETS.map { rememberGraphicsLayer() }
    val child = remember {
        val b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
    }
    Box(modifier.size(1.dp).drawBehind {
        Trace.beginSection("CivStartup:셰이더 예열 그리기")
        try {
            list.forEachIndexed { i, w ->
                val shader = w.shader ?: return@forEachIndexed
                try { warmOne(layers[i], shader, w.target, child) } catch (e: Throwable) { Log.w(TAG, "예열 그리기 실패: ${w.target.name}", e) }
            }
        } finally { Trace.endSection() }
    })
}

@RequiresApi(33)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.warmOne(layer: GraphicsLayer, shader: RuntimeShader, t: Target, child: BitmapShader) {
    // 값은 GPU 프로그램과 무관 — 크기만 채우고 나머지는 0. 자식 셰이더는 비워 두면 그리기가 빠질 수 있어 채운다.
    shader.setFloatUniform("uRes", 4f, 4f)
    shader.setFloatUniform("uScale", 1f)
    t.children.forEach { shader.setInputShader(it, child) }
    if ("uImgA" in t.children) { shader.setFloatUniform("uSzA", 2f, 2f); shader.setFloatUniform("uSzB", 2f, 2f) }
    layer.compositingStrategy = CompositingStrategy.Offscreen
    layer.record(this, layoutDirection, IntSize(4, 4)) { drawRect(ShaderBrush(shader)) }
    drawLayer(layer)
}

actual fun startupMark(label: String) {
    // 시스템 추적에는 늘(추적 중일 때만 기록됨), 로그는 켰을 때만: adb shell setprop log.tag.CivStartup DEBUG
    Trace.beginSection(("CivStartup: $label").take(120)); Trace.endSection()
    if (Log.isLoggable(TAG, Log.DEBUG)) {
        val sinceStart = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
        Log.d(TAG, "+${sinceStart}ms $label")
    }
}
