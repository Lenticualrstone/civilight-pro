package app.civilight.pro.feature.settings.impl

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
import app.civilight.pro.core.model.BackdropMode
import app.civilight.pro.core.model.EffectQuality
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
 * 위 미리보기는 아직 정지 자리표시 — 효과 모듈(core:effects)이 생기면 고르는 대로 움직이는 미리보기로 바꾼다.
 */
@Composable
internal fun EffectsContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val settings by app.settings.settings.collectAsState()
    val copy = LocalAppCopy.current
    val s = app.settings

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
                EffectsPreview(settings, copy, Modifier.padding(horizontal = 16.dp).padding(top = 4.dp))

                // ── 뒤 배경 처리 ──
                SectionLabel("뒤 배경 처리 — 창 · 시트를 열 때")
                Column(Modifier.selectableGroup().padding(horizontal = 8.dp)) {
                    BackdropMode.entries.forEach { m ->
                        val (title, sub, hint) = backdropText(m, copy)
                        RadioRow(title, sub, hint, settings.backdrop == m) { s.setBackdrop(m) }
                    }
                }
                val frost = settings.backdrop == BackdropMode.Frost
                SegRow(
                    title = "서리유리 세기",
                    sub = if (frost) "앞 면 너머로 뒤가 얼마나 비칠지" else copy.say("서리유리를 고르면 켜져요", "서리유리를 고르면 켜진다."),
                    options = listOf(FrostLevel.Strong to "강하게", FrostLevel.Medium to "적당히", FrostLevel.Weak to "약하게"),
                    current = settings.frostLevel,
                    enabled = frost,
                    onSelect = s::setFrostLevel,
                )
                Hairline(Modifier.padding(top = 8.dp))

                // ── 연출 ──
                SectionLabel("연출")
                SegRow(
                    title = "연결 줄 두께",
                    sub = "${copy.nodes} · 사건 해결",
                    options = listOf(LinkWidth.Thin to "얇게", LinkWidth.Normal to "보통", LinkWidth.Thick to "굵게"),
                    current = settings.linkWidth,
                    onSelect = s::setLinkWidth,
                )
                SwitchRow("큰 연출", "봉인 · 모래시계 · 금 리본 · 액체 은", settings.bigEffects, s::setBigEffects)
                SegRow(
                    title = "연출 품질",
                    sub = "낮음 = 발열 · 배터리 절약",
                    options = listOf(EffectQuality.High to "높음", EffectQuality.Medium to "보통", EffectQuality.Low to "낮음"),
                    current = settings.effectQuality,
                    onSelect = s::setEffectQuality,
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
                    onSelect = s::setHomeLayout,
                )
                SegRow(
                    title = "${copy.home} 보기",
                    sub = copy.say("넘기기 · 색은 어느 쪽이든 같아요", "넘기기 · 색은 어느 쪽이든 같다."),
                    options = listOf(HomeView.Hourglass to "모래시계", HomeView.Frame to "현상 액자"),
                    current = settings.homeView,
                    onSelect = s::setHomeView,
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

private fun backdropText(m: BackdropMode, copy: AppCopy): Triple<String, String, String> = when (m) {
    BackdropMode.Dim -> Triple("어둡게만", copy.say("흐림 없이 뒤 화면을 어둡게 해요", "흐림 없이 뒤 화면을 어둡게."), copy.say("처음 값 · 가장 가벼워요", "처음 값 · 가장 가볍다."))
    BackdropMode.Blur -> Triple("배경 블러", copy.say("뒤 화면만 흐리게, 앞 면은 종이 그대로", "뒤 화면만 흐리게, 앞 면은 종이 그대로."), copy.say("글자가 늘 또렷해요", "글자가 늘 또렷하다."))
    BackdropMode.Frost -> Triple("서리유리", copy.say("앞 면 너머로 뒤가 비쳐요", "앞 면 너머로 뒤가 비친다."), copy.say("세기는 아래에서 · GPU를 더 써요", "세기는 아래에서 · GPU를 더 쓴다."))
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

/**
 * 위 미리보기 — 지금은 정지 자리표시(모래시계 윤곽 + 지금 값 한 줄).
 * 효과 모듈이 붙으면 창 위 블러 · 서리유리 세기 · 연결 두께 · 홈 배치가 고르는 대로 바뀌는 그림으로 바꾼다.
 */
@Composable
private fun EffectsPreview(settings: AppSettings, copy: AppCopy, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Cv.colors.hairline),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.height(96.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // 모래시계 윤곽(시안 FB 경로를 줄인 것). 장식이라 화면 읽기에서 뺀다.
                Canvas(Modifier.fillMaxHeight().aspectRatio(0.6f)) {
                    val w = size.width; val h = size.height
                    fun p(x: Float, y: Float) = Offset(w * (x + 60f) / 120f, h * (y + 100f) / 200f)
                    val pts = listOf(-50f to -90f, 50f to -90f, 45f to -56f, 5f to -6f, 5f to 6f, 45f to 56f, 50f to 90f,
                        -50f to 90f, -45f to 56f, -5f to 6f, -5f to -6f, -45f to -56f)
                    val path = Path().apply {
                        pts.forEachIndexed { i, (x, y) -> val o = p(x, y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
                        close()
                    }
                    drawPath(path, line, style = Stroke(width = 1.5.dp.toPx()))
                }
            }
            val home = if (settings.homeView == HomeView.Frame) "현상 액자" else "모래시계"
            Text(
                "미리보기 · ${effectsSummary(settings, copy)} · ${copy.home} $home",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
