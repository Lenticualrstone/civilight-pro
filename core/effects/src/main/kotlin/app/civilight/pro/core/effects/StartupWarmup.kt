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

/*
 * 앱 시작 예열 — 시작 장면(스플래시)이 중간에 멈추지 않게.
 *
 * 문제(0.4.x, 폴드8): 첫 화면(홈 무대)을 처음 구성하는 프레임에서
 *  ① 3D 무대 · 현상 액자 AGSL을 메인 스레드에서 컴파일(`RuntimeShader(src)`, 컴포지션 안의 remember)하고
 *  ② 그 셰이더로 처음 그릴 때 렌더 스레드가 GPU 프로그램을 만든다.
 * 연출 시계는 벽시계 기준이라 그동안 프레임이 안 나가면 장면이 멈춘 채로 있다가 끝으로 건너뛴다
 * (은 스플래시의 350ms 교차 페이드가 통째로 먹힘 → 끝 그림에서 멈춘 뒤 홈이 툭 나타남).
 *
 * 그래서: ① 컴파일은 백그라운드에서 일찍([beginEffectsWarmup], Application에서) 하고 한 개씩 맡겨 두어 첫 화면이 그대로 받아 쓰게,
 * ② 시작 장면이 움직이기 전의 빈 바탕 프레임(시스템 스플래시와 같은 바탕)에서 화면 밖 작은 층에 한 번 그려 GPU 프로그램을 미리 만든다([EffectsWarmup]).
 * 시작 장면은 [EffectsWarmup]의 onReady 뒤에 재생한다 — 장면의 모양 · 길이는 그대로, 기다림은 움직이기 전 빈 바탕에서.
 */

/** 예열을 기다리는 최대 시간(ms). 넘으면 시작 장면을 그냥 재생한다. */
const val WARMUP_MAX_MS = 1200L

/**
 * 프레임이 다시 고르게 나올 때까지 기다린다(최대 [maxWaitMs]). 무거운 화면을 처음 구성 · 그린 직후에 부르면,
 * 그 화면의 첫 프레임 · GPU 준비로 생긴 긴 틈이 지나간 뒤에 돌아온다 — 그 뒤에 시작하는 애니메이션은 처음부터 끝까지 보인다.
 * @return 기다린 시간(ms)
 */
suspend fun awaitSmoothFrames(maxWaitMs: Long = FrameSettle.MAX_WAIT_MS): Long {
    val settle = FrameSettle(maxWaitMs)
    while (!settle.settled) withFrameNanos { settle.onFrame(it / 1_000_000) }
    return settle.waitedMs
}

/**
 * [awaitSmoothFrames]의 판단(순수 코드 — 단위 테스트). 프레임 시각(ms)을 받아,
 * 이웃 프레임 사이 틈이 [GAP_OK_MS] 이하인 것이 [NEED]번 이어지면 고르다고 본다. 첫 프레임부터 [maxWaitMs]가 지나면 그냥 끝.
 */
class FrameSettle(private val maxWaitMs: Long = MAX_WAIT_MS) {
    private var first = -1L
    private var last = -1L
    private var run = 0
    var settled = false; private set
    /** 첫 프레임부터 마지막 프레임까지(ms). */
    val waitedMs: Long get() = if (first < 0) 0 else last - first

    fun onFrame(ms: Long) {
        if (settled) return
        if (first < 0) { first = ms; last = ms; return }
        val gap = ms - last
        last = ms
        run = if (gap in 0..GAP_OK_MS) run + 1 else 0
        if (run >= NEED || ms - first >= maxWaitMs) settled = true
    }

    companion object {
        /** 고른 프레임으로 칠 틈(ms) = 20fps. 셰이더 준비 · 첫 구성 같은 수백 ms 틈은 넘고, 무대가 자리 잡기 전의 느린 칸은 넘지 않게 넉넉히. */
        const val GAP_OK_MS = 50L
        /** 연달아 몇 번 고르면 끝으로 볼지. */
        const val NEED = 2
        /** 기다림 상한(ms). */
        const val MAX_WAIT_MS = 1500L
    }
}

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

/** 셰이더 컴파일 · 스플래시 아틀라스를 백그라운드에서 시작한다(여러 번 불러도 한 번). API 33 미만은 아무것도 안 함. */
fun beginEffectsWarmup() { Warm.begin() }

/**
 * 시작 장면 **아래**(같은 Box에서 장면보다 먼저)에 둔다. 예열 셰이더를 화면 밖 작은 층에 한 번 그려 GPU 프로그램을 만든 뒤
 * 그 프레임이 화면에 나가면 [onReady]를 한 번 부른다. 오래 걸리면 [WARMUP_MAX_MS]에 그냥 부른다(예열은 뒤에서 계속).
 */
@Composable
fun EffectsWarmup(onReady: () -> Unit, modifier: Modifier = Modifier) {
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

/** 시작 시간 표시: 시스템 추적(Perfetto) 구간 + 로그(`adb shell setprop log.tag.CivStartup DEBUG`일 때만). */
fun startupMark(label: String) {
    // 시스템 추적에는 늘(추적 중일 때만 기록됨), 로그는 켰을 때만: adb shell setprop log.tag.CivStartup DEBUG
    Trace.beginSection(("CivStartup: $label").take(120)); Trace.endSection()
    if (Log.isLoggable(TAG, Log.DEBUG)) {
        val sinceStart = SystemClock.uptimeMillis() - Process.getStartUptimeMillis()
        Log.d(TAG, "+${sinceStart}ms $label")
    }
}
