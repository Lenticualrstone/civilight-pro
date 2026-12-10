package app.civilight.pro.effectslab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.effects.EffectQuality
import app.civilight.pro.core.effects.EffectsDebug
import app.civilight.pro.core.effects.EffectsPacing
import app.civilight.pro.core.effects.LocalEffectsPacing
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassStage
import app.civilight.pro.core.effects.hourglass.rememberHourglassStageState
import java.io.File

/**
 * 디버그 빌드 전용 — core:effects 연출을 하나씩 재생해 보는 화면.
 * adb shell am start -n app.civilight.pro.debug/app.civilight.pro.effectslab.EffectsLabActivity [--es page hourglass] [--ei stageFps 30] [--ei transitionFps 60]
 */
class EffectsLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val probe = ShaderProbe.run()
        File(filesDir, "agsl-probe.txt").writeText(probe.joinToString("\n\n") { (n, e) -> "[$n] " + (e ?: "OK") })
        val compiled = app.civilight.pro.core.effects.compileAllEffectShaders()
        File(filesDir, "shader-compile.txt").writeText(compiled.joinToString("\n\n") { (n, e) -> "[$n] " + (e ?: "OK") })
        val start = intent.getStringExtra("page")
        intent.getStringExtra("quality")?.let { q -> LabState.quality.value = EffectQuality.entries.first { it.name.equals(q, true) } }
        if (intent.getBooleanExtra("fallback", false)) EffectsDebug.forceFallback.value = true
        if (intent.hasExtra("freeze")) EffectsDebug.freezeProgress.value = intent.getFloatExtra("freeze", 0f)
        if (intent.getBooleanExtra("noauto", false)) EffectsDebug.autoDowngrade.value = false
        if (intent.getBooleanExtra("breakshader", false)) EffectsDebug.forceShaderFailure.value = true
        LabState.pacing.value = EffectsPacing(intent.getIntExtra("stageFps", 60), intent.getIntExtra("transitionFps", 120))
        // 3D 무대 디버그(메인 앱 손잡이와 같은 이름): 디버그 색 · 시각 고정 · 밀도
        if (intent.hasExtra("civDbg")) EffectsDebug.shaderDebug.value = intent.getFloatExtra("civDbg", 0f)
        if (intent.hasExtra("civClock")) EffectsDebug.fixedClockMs.value = intent.getFloatExtra("civClock", -1f).takeIf { it >= 0f }?.toDouble()
        if (intent.hasExtra("civScale")) EffectsDebug.scaleOverride.value = intent.getFloatExtra("civScale", 0f).takeIf { it > 0f }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { CompositionLocalProvider(LocalEffectsPacing provides LabState.pacing.value) {
                var page by rememberSaveable { mutableStateOf(start) }
                BackHandler(page != null) { page = null }
                Box(Modifier.fillMaxSize().background(Color(0xFF111111))) {
                    when (page) {
                        null -> Index(probe) { page = it }
                        "hourglass" -> HourglassPage()
                        "ribbon" -> RibbonPage()
                        "card" -> CardPage()
                        "backdrop" -> BackdropPage()
                        "tilt" -> TiltPage()
                        "moments" -> MomentsPage()
                        "splash" -> SplashPage()
                        "transitions" -> TransitionsPage()
                        "seal" -> SealPage()
                        "melt" -> MeltPage()
                    }
                }
            } }
        }
    }
}

internal val LAB_PAGES = listOf(
    "hourglass" to "모래시계 무대(홈)",
    "card" to "현상 액자(홈)",
    "ribbon" to "금 리본(큰 연출)",
    "tilt" to "기기 기울기",
    "splash" to "스플래시(순간)",
    "moments" to "저장 · 사건 해결 · 연결 · 새 단서(순간)",
    "transitions" to "장 넘기기 물결 · 검은 태양 · 수은 막(전환)",
    "seal" to "밀랍 봉인(큰 연출)",
    "melt" to "홈 열기 녹음 · 녹아 다시 굳음",
    "backdrop" to "뒤 배경 처리",
)

/** 진행 멈춤 자리(원본 시안의 「한 단계씩」 자리 근처). */
private val FREEZE_STEPS = listOf(null, .1f, .18f, .3f, .36f, .43f, .5f, .6f, .75f, .9f, 1f)

internal object LabState {
    val quality = mutableStateOf(EffectQuality.High)
    val pacing = mutableStateOf(EffectsPacing())
}

private val STAGE_FPS = listOf(30, 60, 120)
private val TRANSITION_FPS = listOf(60, 120)

@Composable
private fun Index(probe: List<Pair<String, String?>>, open: (String) -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("연출 확인(디버그)", color = Color.White, fontSize = 20.sp)
        LAB_PAGES.forEach { (k, n) ->
            Text(n, color = Color.White, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { open(k) }.padding(vertical = 14.dp))
        }
        Text("AGSL 제약 시험", color = Color(0xFFAAAAAA), fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp))
        probe.forEach { (n, e) -> Text("$n: ${e ?: "OK"}", color = if (e == null) Color(0xFFCCCCCC) else Color(0xFFFF8080), fontSize = 11.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Controls(extra: @Composable () -> Unit = {}) {
    var q by LabState.quality
    var fb by EffectsDebug.forceFallback
    var auto by EffectsDebug.autoDowngrade
    var broken by EffectsDebug.forceShaderFailure
    Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(8.dp)) {
        FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            EffectQuality.entries.forEach { e -> Chip((if (e == q) "● " else "") + e.name) { q = e } }
            Chip(if (fb) "대체 그림 켜짐" else "대체 그림") { fb = !fb }
            Chip(if (auto) "자동 내리기 끄기" else "자동 내리기 꺼짐") { auto = !auto }
            Chip(if (broken) "셰이더 일부러 실패 켜짐" else "셰이더 일부러 실패") { broken = !broken; EffectsDebug.compileResults.clear() }
            var pc by LabState.pacing
            Chip("평소 ${pc.stageFps}fps") { pc = pc.copy(stageFps = STAGE_FPS[(STAGE_FPS.indexOf(pc.stageFps) + 1) % STAGE_FPS.size]) }
            Chip("전환 ${pc.transitionFps}fps") { pc = pc.copy(transitionFps = TRANSITION_FPS[(TRANSITION_FPS.indexOf(pc.transitionFps) + 1) % TRANSITION_FPS.size]) }
            var fz by EffectsDebug.freezeProgress
            Chip(fz?.let { "진행 멈춤 %.2f".format(it) } ?: "진행 멈춤") { fz = FREEZE_STEPS[(FREEZE_STEPS.indexOf(fz) + 1) % FREEZE_STEPS.size] }
            extra()
        }
        EffectsDebug.compileResults.forEach { (n, e) -> Text("$n: ${e ?: "컴파일 OK"} ${EffectsDebug.compileMs[n]?.let { "(${it}ms)" } ?: ""}", color = if (e == null) Color(0xFF9FE0A0) else Color(0xFFFF8080), fontSize = 10.sp) }
        EffectsDebug.stagePixels.forEach { (n, s) -> Text("$n: $s", color = Color(0xFFAAAAAA), fontSize = 10.sp) }
        EffectsDebug.frameMedian.forEach { (n, s) -> Text("$n 자동 내리기: $s", color = Color(0xFFE0C080), fontSize = 10.sp) }
        // 지금 칸(단계 · 밀도 · 그리는 횟수) · 나눠 쓰는 칸 · 목표 주사율 · 열 여유
        val pace = LabState.pacing.value
        EffectsDebug.stageTier.forEach { (n, s) -> Text("$n 칸: $s", color = Color(0xFFA0D0F0), fontSize = 10.sp) }
        Text(
            "목표 주사율 평소 ${pace.stageFps} · 전환 ${pace.transitionFps} · 나눠 쓰는 칸 ${EffectsDebug.sharedTier.value.ifEmpty { "아직 없음" }}",
            color = Color(0xFFA0D0F0), fontSize = 10.sp,
        )
        Text(EffectsDebug.thermal.value.ifEmpty { "열 여유: 아직 안 읽음(API 30+ · 무대가 도는 동안 10초마다)" }, color = Color(0xFFA0D0F0), fontSize = 10.sp)
    }
}

@Composable
internal fun Chip(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text(label, fontSize = 12.sp) }
}

private val PRESETS = listOf(
    HourglassColors.Default,
    HourglassColors(Color(0xFF8E7BB8), Color(0xFFB9A8E0), Color(0xFF9C7CF0), Color(0xFFB59CFF)),
    HourglassColors(Color(0xFFB9A06A), Color(0xFFE3D2A8), Color(0xFFF2C46A), Color(0xFFFFD27A)),
    HourglassColors(Color(0xFF4A5A8C), Color(0xFF8FA6D8), Color(0xFF5B8CF0), Color(0xFFFFB46A)),
)

@Composable
private fun HourglassPage() {
    var lit by rememberSaveable { mutableStateOf(true) }
    var rm by rememberSaveable { mutableStateOf(false) }
    var ci by rememberSaveable { mutableStateOf(0) }
    val st = rememberHourglassStageState()
    Box(Modifier.fillMaxSize()) {
        HourglassStage(Modifier.fillMaxSize().clickable { st.nudge() }, colors = PRESETS[ci], quality = LabState.quality.value, lit = lit, reducedMotion = rm, state = st)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip(if (lit) "빛 켜짐" else "빛 꺼짐(끝 칸)") { lit = !lit }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
                Chip("색 ${ci + 1}/${PRESETS.size}") { ci = (ci + 1) % PRESETS.size }
                Chip("누름 반응") { st.nudge() }
            }
        }
    }
}
