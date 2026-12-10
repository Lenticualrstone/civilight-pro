package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.ui.Fx
import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.effects.backdrop.BackdropMode
import app.civilight.pro.core.effects.backdrop.backdropBehind
import app.civilight.pro.core.effects.backdrop.backdropScrim
import app.civilight.pro.core.effects.backdrop.frostSource
import app.civilight.pro.core.effects.backdrop.frostedPanel
import app.civilight.pro.core.effects.backdrop.rememberFrostCapture
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.liquid.LinkMoment
import app.civilight.pro.core.effects.liquid.rememberLinkMoment
import app.civilight.pro.core.effects.melt.HomeStage
import app.civilight.pro.core.effects.melt.HomeStageView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.BackButton
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSegmented
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.BackdropMode as BackdropSetting
import app.civilight.pro.core.model.EffectQuality
import app.civilight.pro.core.model.FrameRates
import app.civilight.pro.core.model.FrostLevel
import app.civilight.pro.core.model.HomeLayout
import app.civilight.pro.core.model.HomeView
import app.civilight.pro.core.model.LinkWidth
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy

/**
 * 설정 › 화면 효과(탐정 시안 7판 확정 · 9판 「홈 보기」, `design/detective-motion/gen/apply6.py` `fx_sub`).
 * 줄 순서: 뒤 배경 처리(라디오 셋) · 서리유리 세기(캡슐바 — 서리유리일 때만 켜짐) · 연결 줄 두께 · 큰 연출 · 연출 품질 ·
 * 기울이면 따라 움직임 · 홈 배치 · 홈 보기. 고르는 즉시 저장(저장 버튼 없음 — 용어 · 말투와 같은 틀).
 * 위 미리보기는 마지막으로 고른 줄에 맞춰 바뀐다(EffectsPreview).
 */
@Composable
internal fun EffectsContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val settings by app.settings.settings.collectAsState()
    val copy = LocalAppCopy.current
    val s = app.settings
    var focus by rememberSaveable { mutableStateOf(PreviewFocus.Home) }

    Scaffold(
        topBar = { CvTopBar("화면 효과", navigation = { BackButton { nav.back() } }) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Column(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 640.dp)
                    .padding(bottom = 24.dp),
            ) {
                EffectsPreview(settings, copy, focus, Modifier.padding(horizontal = 16.dp).padding(top = 4.dp))

                // ── 뒤 배경 처리 ──
                SectionLabel("뒤 배경 처리 — 창 · 시트를 열 때")
                Column(Modifier.selectableGroup().padding(horizontal = 8.dp)) {
                    BackdropSetting.entries.forEach { m ->
                        val (title, sub, hint) = backdropText(m, copy)
                        RadioRow(title, sub, hint, settings.backdrop == m) { focus = PreviewFocus.Backdrop; s.setBackdrop(m) }
                    }
                }
                val frost = settings.backdrop == BackdropSetting.Frost
                SegRow(
                    title = "서리유리 세기",
                    sub = if (frost) "앞 면 너머로 뒤가 얼마나 비칠지" else copy.say("서리유리를 고르면 켜져요", "서리유리를 고르면 켜진다."),
                    options = listOf(FrostLevel.Strong to "강하게", FrostLevel.Medium to "적당히", FrostLevel.Weak to "약하게"),
                    current = settings.frostLevel,
                    enabled = frost,
                    onSelect = { focus = PreviewFocus.Backdrop; s.setFrostLevel(it) },
                )
                Hairline(Modifier.padding(top = 8.dp))

                // ── 연출 ──
                SectionLabel("연출")
                SegRow(
                    title = "연결 줄 두께",
                    sub = "${copy.nodes} · 사건 해결",
                    options = listOf(LinkWidth.Thin to "얇게", LinkWidth.Normal to "보통", LinkWidth.Thick to "굵게"),
                    current = settings.linkWidth,
                    onSelect = { focus = PreviewFocus.Link; s.setLinkWidth(it) },
                )
                SwitchRow("큰 연출", "봉인 · 모래시계 · 금 리본 · 액체 은", settings.bigEffects) { focus = PreviewFocus.Home; s.setBigEffects(it) }
                SegRow(
                    title = "연출 품질",
                    sub = "낮음 = 발열 · 배터리 절약",
                    options = listOf(EffectQuality.High to "높음", EffectQuality.Medium to "보통", EffectQuality.Low to "낮음"),
                    current = settings.effectQuality,
                    onSelect = { focus = PreviewFocus.Home; s.setEffectQuality(it) },
                )
                SwitchRow("자동 해상도 조절", "끊기거나 뜨거워지면 해상도를 낮춤 · 끄면 연출 품질 그대로", settings.autoScale) { focus = PreviewFocus.Home; s.setAutoScale(it) }
                SegRow(
                    title = "유리",
                    sub = "모래시계 유리 몸 · 위아래 판의 금속 광택은 그대로",
                    options = listOf(false to "빛 머금음", true to "맑게"),
                    current = settings.clearGlass,
                    onSelect = { focus = PreviewFocus.Home; s.setClearGlass(it) },
                )
                SegRow(
                    title = "평소 무대 주사율",
                    sub = "모래시계 · 현상 액자 · 금 리본 · 30 = 발열 · 배터리 절약",
                    options = FrameRates.STAGE.map { it to "$it" },
                    current = FrameRates.stage(settings.stageFps),
                    onSelect = { focus = PreviewFocus.Home; s.setStageFps(it) },
                )
                SegRow(
                    title = "전환 주사율",
                    sub = "열기 · 화면 전환 · 봉인 · 순간 효과가 도는 동안만",
                    options = FrameRates.TRANSITION.map { it to "$it" },
                    current = FrameRates.transition(settings.transitionFps),
                    onSelect = { s.setTransitionFps(it) },
                )
                SwitchRow("기울이면 따라 움직임", copy.say("모래시계가 기울기를 따라가요", "모래시계가 기울기를 따라간다."), settings.tiltFollow, s::setTiltFollow)
                Hairline(Modifier.padding(top = 8.dp))

                // ── 홈 ──
                SectionLabel(copy.home)
                SegRow(
                    title = "${copy.home} 배치",
                    sub = "무대를 끝까지 · 카드 안",
                    options = listOf(HomeLayout.FullScreen to "전체 화면", HomeLayout.Stage to "무대 안"),
                    current = settings.homeLayout,
                    onSelect = { focus = PreviewFocus.Home; s.setHomeLayout(it) },
                )
                SegRow(
                    title = "${copy.home} 보기",
                    sub = copy.say("넘기기 · 색은 어느 쪽이든 같아요", "넘기기 · 색은 어느 쪽이든 같다."),
                    options = listOf(HomeView.Hourglass to "모래시계", HomeView.Frame to "현상 액자"),
                    current = settings.homeView,
                    onSelect = { focus = PreviewFocus.Home; s.setHomeView(it) },
                )

                Text(
                    copy.say(
                        "시스템 「애니메이션 삭제」가 켜져 있으면 끝 그림만 보여요.",
                        "시스템 「애니메이션 삭제」가 켜져 있으면 끝 그림만 보인다.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
            }
        }
    }
}

/** 설정 첫 화면 「화면 효과」 줄의 지금 값 한 줄(예: 「어둡게만 · 큰 연출 켬」). */
internal fun effectsSummary(s: AppSettings, copy: AppCopy): String {
    val back = backdropText(s.backdrop, copy).first
    return "$back · 큰 연출 ${if (s.bigEffects) "켬" else "끔"}"
}

private fun backdropText(m: BackdropSetting, copy: AppCopy): Triple<String, String, String> = when (m) {
    BackdropSetting.Dim -> Triple("어둡게만", copy.say("흐림 없이 뒤 화면을 어둡게 해요", "흐림 없이 뒤 화면을 어둡게."), copy.say("처음 값 · 가장 가벼워요", "처음 값 · 가장 가볍다."))
    BackdropSetting.Blur -> Triple("배경 블러", copy.say("뒤 화면만 흐리게, 앞 면은 종이 그대로", "뒤 화면만 흐리게, 앞 면은 종이 그대로."), copy.say("글자가 늘 또렷해요", "글자가 늘 또렷하다."))
    BackdropSetting.Frost -> Triple("서리유리", copy.say("앞 면 너머로 뒤가 비쳐요", "앞 면 너머로 뒤가 비친다."), copy.say("세기는 아래에서 · GPU를 더 써요", "세기는 아래에서 · GPU를 더 쓴다."))
}

/** 라디오 한 줄(용어 · 말투 화면의 고르기 줄과 같은 모양). */
@Composable
private fun RadioRow(title: String, sub: String, hint: String, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Cv.colors.accentContainer else MaterialTheme.colorScheme.surface)
            .then(if (selected) Modifier.border(2.dp, Cv.colors.accent, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(top = 2.dp).padding(horizontal = 4.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
        }
    }
}

/** 제목 · 보조 글 + 그 아래 캡슐바(좁은 커버 화면에서도 칸 이름이 잘리지 않게 한 줄 전체). */
@Composable
private fun <T> SegRow(
    title: String,
    sub: String,
    options: List<Pair<T, String>>,
    current: T,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CvSegmented(
            options.map { it.second },
            options.indexOfFirst { it.first == current },
            { onSelect(options[it].first) },
            Modifier.fillMaxWidth(),
            itemHeight = 42.dp,
            enabled = enabled,
            label = title,
        )
    }
}

/** 제목 · 보조 글 + 스위치. 줄 전체를 눌러도 바뀐다. */
@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** 위 미리보기가 보여 줄 것(마지막으로 고른 줄). 시안 fx_sub: 뒤 배경 · 서리유리 세기 → 「서재 위 확인 창」, 연결 줄 두께 → 「추리 보드 연결」. */
internal enum class PreviewFocus { Home, Backdrop, Link }

/**
 * 위 미리보기 — 고른 값대로 바뀐다(탐정 시안 7판 fx_sub).
 * - 홈 · 큰 연출 · 연출 품질: 작은 홈 무대(HomeStage). 홈 보기를 바꾸면 「녹아 다시 굳음」.
 * - 뒤 배경 처리 · 서리유리 세기: 작은 서재 위에 확인 창(어둡게만 · 블러 · 서리유리를 실제 부품으로).
 * - 연결 줄 두께: 두 노드를 잇는 연결 성공 순간 효과를 그 두께로 다시 재생.
 * 큰 연출이 꺼져 있거나 동작 줄이기면 끝 그림(움직이지 않음).
 */
@Composable
private fun EffectsPreview(settings: AppSettings, copy: AppCopy, focus: PreviewFocus, modifier: Modifier = Modifier) {
    val fx = rememberFx()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Cv.colors.hairline),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.height(176.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                when (focus) {
                    PreviewFocus.Home -> HomeStage(
                        view = if (settings.homeView == HomeView.Frame) HomeStageView.Frame else HomeStageView.Hourglass,
                        modifier = Modifier.fillMaxSize(),
                        quality = fx.quality,
                        reducedMotion = !fx.live,
                        layout = HourglassLayout(pixelBudget = 600_000f),
                    )
                    PreviewFocus.Backdrop -> BackdropPreview(fx)
                    PreviewFocus.Link -> LinkPreview(fx)
                }
            }
            val home = if (settings.homeView == HomeView.Frame) "현상 액자" else "모래시계"
            val what = when (focus) {
                PreviewFocus.Home -> "${copy.home} $home"
                PreviewFocus.Backdrop -> "서재 위 확인 창"
                PreviewFocus.Link -> "${copy.nodes} 연결"
            }
            Text(
                "미리보기 · $what · ${effectsSummary(settings, copy)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 작은 서재(표지 · 줄) 위에 확인 창 — 뒤 배경 처리를 실제 부품(core:effects backdrop)으로. */
@Composable
private fun BackdropPreview(fx: Fx) {
    val capture = rememberFrostCapture()
    val mode = fx.backdrop
    val cs = MaterialTheme.colorScheme
    val line = cs.onSurfaceVariant
    val cover = Cv.colors.accent
    val mark = Cv.colors.mark
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .then(if (mode == BackdropMode.Frosted) Modifier.frostSource(capture) else Modifier)
                .backdropBehind(mode, 1f),
        ) {
            drawRect(cs.background)
            val u = size.width / 12f
            for (i in 0 until 3) {
                val x = u * (0.6f + i * 3.9f)
                drawRoundRect(if (i == 1) mark else cover, topLeft = Offset(x, u * 0.5f), size = androidx.compose.ui.geometry.Size(u * 3.2f, u * 4.2f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * 0.3f))
            }
            for (i in 0 until 3) {
                val y = u * 5.4f + i * u * 1.1f
                drawRoundRect(line.copy(alpha = 0.5f), topLeft = Offset(u * 0.6f, y), size = androidx.compose.ui.geometry.Size(u * (9f - i * 2f), u * 0.35f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(u))
            }
        }
        Box(Modifier.matchParentSize().backdropScrim(mode, 1f))
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.62f)
                .clip(shape)
                .frostedPanel(mode, fx.frost, cs.surfaceContainerHigh, capture)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("확인 창", style = MaterialTheme.typography.titleSmall)
            Text("뒤 화면이 이렇게 보여요", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
    }
}

/** 두 노드 사이 연결 성공 — 고른 두께로 재생하고, 끝나면 쉬는 선(그 두께)을 둔다. 누르면 다시. */
@Composable
private fun LinkPreview(fx: Fx) {
    val moment = rememberLinkMoment()
    val cs = MaterialTheme.colorScheme
    val edge = Cv.colors.subtle
    val node = cs.surface
    val border = Cv.colors.hairline
    LaunchedEffect(fx.link, fx.live) { if (fx.live) moment.play() }
    BoxWithConstraints(Modifier.fillMaxSize().background(cs.background).pointerInput(fx.live) { detectTapGestures { if (fx.live) moment.play() } }) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val d = LocalDensity.current.density
        val nw = 84f * d; val nh = 44f * d
        val a = Offset(w * 0.2f + nw / 2, h / 2); val b = Offset(w * 0.8f - nw / 2, h / 2)
        Canvas(Modifier.fillMaxSize()) {
            if (!fx.live || moment.done) drawLine(edge, a, b, strokeWidth = 1.5f * d * fx.edgeScale, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            for (cx in listOf(w * 0.2f, w * 0.8f)) {
                val tl = Offset(cx - nw / 2, h / 2 - nh / 2)
                drawRoundRect(node, tl, androidx.compose.ui.geometry.Size(nw, nh), androidx.compose.ui.geometry.CornerRadius(10f * d))
                drawRoundRect(border, tl, androidx.compose.ui.geometry.Size(nw, nh), androidx.compose.ui.geometry.CornerRadius(10f * d), style = Stroke(1f * d))
            }
        }
        if (fx.live && moment.playing) LinkMoment(
            from = a, to = b, modifier = Modifier.fillMaxSize(), state = moment, thickness = fx.link,
            dark = fx.dark, quality = fx.quality, reducedMotion = fx.reduced,
        )
    }
}
