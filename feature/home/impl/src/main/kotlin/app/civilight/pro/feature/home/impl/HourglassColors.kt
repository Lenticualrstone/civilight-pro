package app.civilight.pro.feature.home.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.effects.hourglass.HourglassLayout
import app.civilight.pro.core.effects.hourglass.HourglassStage
import app.civilight.pro.core.effects.hourglass.rememberHourglassStageState
import app.civilight.pro.core.effects.input.rememberDeviceTilt
import app.civilight.pro.core.effects.rememberReducedMotion
import app.civilight.pro.core.model.HourglassPresets
import app.civilight.pro.core.model.HourglassSet
import app.civilight.pro.core.ui.ColorChipGroup
import app.civilight.pro.core.ui.ColorPicker
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberColorPickerState
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.HourglassColorsKey
import kotlinx.coroutines.launch
import app.civilight.pro.core.model.HourglassColors as HourglassSetting

/*
 * 모래시계 색(프로젝트 설정 › 표지 › 모래시계 색, 탐정 시안 홈 3 · 6절 · home.py `light_screens`).
 * 위 = 작은 실시간 모래시계, 그 아래 프리셋 견본 넷(이름 없는 원 4분할 — 시계 · 유리 · 액체 · 광원, One UI 색상 팔레트처럼),
 * 그 아래 네 줄(이름 · 지금 색 칩 · 바꾼 줄만 「직접」). 줄을 누르면 같은 화면에서 그 칸의 색 고르기(공용 부품, 밝기 하한 35%).
 * 고치는 칸은 미리보기 · 칩에서 숨 쉬듯 은은하게 밝아진다(1.25초 주기). 직접 바꾼 칸이 있으면 고른 견본에 「바뀜」 점, 맨 아래 「프리셋으로 되돌리기」.
 * 견본을 고르면 네 칸이 그 조합으로 채워진다(직접 바꾼 칸은 비움).
 */

private class Slot(val name: String, val desc: String)

private val Slots = listOf(
    Slot("시계 색상", "금속 — 육각 테 · 위아래 판"),
    Slot("유리 색상", "유리 몸 · 가장자리 빛"),
    Slot("액체 색상", "흐르는 모래 · 액체"),
    Slot("광원 색상", "빛줄기 · 고리 · 번짐"),
)

private val PresetNames = listOf("한 빛", "여러 빛", "짙은 유리", "짙은 시계")

private fun HourglassSetting.slot(i: Int): Long? = when (i) { 0 -> metal; 1 -> glass; 2 -> liquid; else -> light }
private fun HourglassSetting.withSlot(i: Int, v: Long?): HourglassSetting = when (i) {
    0 -> copy(metal = v); 1 -> copy(glass = v); 2 -> copy(liquid = v); else -> copy(light = v)
}
private fun HourglassSet.with(i: Int, v: Long): HourglassSet = when (i) {
    0 -> copy(metal = v); 1 -> copy(glass = v); 2 -> copy(liquid = v); else -> copy(light = v)
}

@Composable
internal fun HourglassColorsContent(key: HourglassColorsKey) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val readOnly = remember(store) { store.readOnly }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var live by remember { mutableStateOf<Long?>(null) }
    val close = { editing = null; live = null }
    BackHandler(enabled = editing != null) { close() }

    Scaffold(
        topBar = { CvTopBar(title = "모래시계 색", subtitle = meta?.title, navigation = ProjectNavButton(root = false)) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        val m = meta ?: return@Scaffold
        val h = m.hourglass ?: HourglassSetting()
        val cover = coverColor(m.cover?.color)
        val presets = remember(h.photo, cover) { HourglassPresets.presets(h.photo, cover) }
        val resolved = HourglassPresets.resolve(h, cover)
        val chosen = h.preset.takeIf { presets.getOrNull(it) != null } ?: HourglassPresets.ONE_LIGHT
        fun save(change: (HourglassSetting) -> HourglassSetting) {
            scope.launch { store.updateMeta { it.copy(hourglass = change(it.hourglass ?: HourglassSetting())) } }
        }

        // 고치는 칸: 숨 쉬듯 은은하게 밝아짐(1.25초 주기, 동작 줄이기면 멈춤).
        val reduced = Cv.reducedMotion || rememberReducedMotion()
        val breath = if (editing != null && !reduced) {
            rememberInfiniteTransition(label = "숨").animateFloat(0f, 1f, infiniteRepeatable(tween(625, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "숨").value
        } else 0f
        val shown = editing?.let { i -> live?.let { resolved.with(i, it) } } ?: resolved
        val stageColors = shown.toStage().let { c ->
            val i = editing ?: return@let c
            val k = 0.22f * breath
            when (i) {
                0 -> c.copy(clock = lerp(c.clock, Color.White, k))
                1 -> c.copy(glass = lerp(c.glass, Color.White, k))
                2 -> c.copy(liquid = lerp(c.liquid, Color.White, k))
                else -> c.copy(light = lerp(c.light, Color.White, k))
            }
        }

        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 작은 실시간 모래시계(늘 먹 위).
                val tilt by rememberDeviceTilt(settings.tiltFollow && !reduced && settings.bigEffects)
                Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0A0A0C))) {
                    HourglassStage(
                        Modifier.fillMaxSize(), stageColors, tilt, settings.effectQuality.toStage(), 1f,
                        reduced || !settings.bigEffects, rememberHourglassStageState(), HourglassLayout(pixelBudget = 60_000f),
                    )
                }

                val i = editing
                if (i != null) {
                    val photoChips = listOfNotNull(h.photo?.source, h.photo?.darkVibrant, h.photo?.muted, h.photo?.vibrant, h.photo?.lightVibrant).distinct()
                    val state = rememberColorPickerState(resolved.all[i], HourglassPresets.MIN_VALUE)
                    ColorPicker(
                        state = state,
                        mode = settings.colorPickerMode,
                        onModeChange = app.settings::setColorPickerMode,
                        onCancel = close,
                        onDone = { c -> save { it.withSlot(i, c) }; close() },
                        title = Slots[i].name,
                        revertLabel = "자동으로",
                        onRevert = { save { it.withSlot(i, null) }; close() },
                        chipGroups = if (photoChips.isEmpty()) emptyList() else listOf(ColorChipGroup("사진에서 뽑은 색", photoChips)),
                        onChange = { live = it },
                    )
                    return@Column
                }

                // 프리셋 견본 넷.
                Row(Modifier.fillMaxWidth().semantics { contentDescription = "프리셋" }, horizontalArrangement = Arrangement.SpaceEvenly) {
                    presets.forEachIndexed { k, set ->
                        PresetSwatch(
                            set = set ?: presets[0]!!,
                            selected = k == chosen,
                            changed = k == chosen && h.customized,
                            enabled = set != null && !readOnly,
                            label = "색 조합 ${k + 1}, ${PresetNames[k]}" + if (set == null) ", 사진이 있어야 해요" else "",
                        ) { save { it.copy(preset = k).clearCustom() } }
                    }
                }
                if (presets[HourglassPresets.MANY_LIGHTS] == null) Text(
                    copy.say("두 번째 조합은 표지 사진이 있어야 해요.", "두 번째 조합은 표지 사진이 있어야 한다."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column {
                    Slots.forEachIndexed { k, s ->
                        val custom = h.slot(k) != null
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !readOnly, role = Role.Button) { editing = k }
                                .heightIn(min = 60.dp)
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .semantics(mergeDescendants = true) { if (custom) stateDescription = "직접 고른 색" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(s.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                                Text(s.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (custom) Text(
                                "직접", style = MaterialTheme.typography.labelSmall, color = Cv.colors.accent,
                                modifier = Modifier.border(1.dp, Cv.colors.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Box(Modifier.size(30.dp).clip(CircleShape).background(Color(resolved.all[k].toInt())).border(1.dp, Cv.colors.hairline, CircleShape))
                            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (k < Slots.lastIndex) HorizontalDivider(color = Cv.colors.hairline)
                    }
                }
                if (h.customized) TextButton(onClick = { save { it.clearCustom() } }, enabled = !readOnly, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Restore, null, Modifier.size(16.dp))
                    Text("프리셋으로 되돌리기", modifier = Modifier.padding(start = 6.dp))
                }
                Text(
                    copy.say(
                        "홈 모래시계 · 현상 액자의 색이에요. 표지 사진으로 만든 네 가지 중에서 고르고, 칸마다 직접 바꿀 수 있어요.",
                        "홈 모래시계 · 현상 액자의 색이다. 표지 사진으로 만든 네 가지 중에서 고르고, 칸마다 직접 바꿀 수 있다.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 프리셋 견본: 원 하나를 넷으로(왼쪽 위 시계 · 오른쪽 위 유리 · 왼쪽 아래 액체 · 오른쪽 아래 광원). 고른 것 = 먹 고리, 「바뀜」 = 작은 점. */
@Composable
private fun PresetSwatch(set: HourglassSet, selected: Boolean, changed: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(60.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
                if (changed) stateDescription = "바뀜"
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(58.dp).border(2.dp, ring, CircleShape))
        QuarterCircle(set, 46.dp, Modifier.clearAndSetSemantics { }, alpha = if (enabled) 1f else 0.35f)
        if (changed) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(10.dp).clip(CircleShape).background(Cv.colors.accent).border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape))
    }
}

/** 원 4분할 견본(프로젝트 설정 줄의 작은 견본도 이것). */
@Composable
internal fun QuarterCircle(set: HourglassSet, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val edge = Cv.colors.hairline
    Canvas(modifier.size(size)) {
        val d = this.size.minDimension
        val tl = Offset.Zero
        val sz = Size(d, d)
        listOf(set.metal to 180f, set.glass to 270f, set.light to 0f, set.liquid to 90f).forEach { (c, start) ->
            drawArc(Color(c.toInt()), start, 90f, useCenter = true, topLeft = tl, size = sz, alpha = alpha)
        }
        drawCircle(edge, radius = d / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}
