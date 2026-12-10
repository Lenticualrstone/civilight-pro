package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.CoverSettingsKey
import app.civilight.pro.feature.home.api.HourglassColorsKey

/*
 * 프로젝트 설정 › 표지(탐정 시안 홈 `light_screens` s1): 위 막대 「표지 / 프로젝트 설정」,
 * 표지 사진 줄(바꾸기 · 자르기 · 다듬기) · 「아이콘 · 바탕색」(사진이 없을 때 표지) · 「모래시계 색」(지금 네 칸 견본) · 아래 안내.
 * 사진 · 아이콘은 같은 공용 표지 고르기(core:ui `PortraitEditorSheet`)를 각 갈래로 연다.
 * 사진을 바꾸면 「모래시계 색도 새 사진에 맞출까요?」(`rememberCoverSaver`).
 */
@Composable
internal fun CoverSettingsContent(key: CoverSettingsKey) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val readOnly = remember(store) { store.readOnly }
    var editing by rememberSaveable { mutableStateOf(false) }
    var iconFirst by rememberSaveable { mutableStateOf(false) }
    val saveCover = rememberCoverSaver(store)

    Scaffold(
        topBar = { CvTopBar(title = "표지", subtitle = "${copy.project} 설정", navigation = ProjectNavButton(root = false)) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        val m = meta ?: return@Scaffold
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                // 표지 사진: 큰 썸네일 + 「바꾸기 · 자르기 · 다듬기」.
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !readOnly, role = Role.Button) { iconFirst = false; editing = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FramedCover(m, Modifier.size(80.dp, 120.dp), store)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("표지 사진", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                        Text("바꾸기 · 자르기 · 다듬기", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = Cv.colors.hairline)
                CoverRow(Icons.Outlined.Palette, "아이콘 · 바탕색", "사진이 없을 때 표지", enabled = !readOnly) { iconFirst = true; editing = true }
                HorizontalDivider(color = Cv.colors.hairline)
                CoverRow(Icons.Outlined.HourglassEmpty, "모래시계 색", null, trailing = { QuarterCircle(m.hourglassSet(), 28.dp) }) {
                    nav.go(HourglassColorsKey(m.id))
                }
                HorizontalDivider(color = Cv.colors.hairline)
                Text(
                    copy.say(
                        "${copy.home} 모래시계 · 현상 액자의 색이에요. 표지 사진으로 만든 네 가지 중에서 골라요.",
                        "${copy.home} 모래시계 · 현상 액자의 색이다. 표지 사진으로 만든 네 가지 중에서 고른다.",
                    ),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
        if (editing) PortraitEditorSheet(
            current = m.cover,
            fallbackName = m.title,
            store = store,
            use = PortraitUse.Cover,
            onDismiss = { editing = false },
            onSave = { p -> editing = false; saveCover(p) },
            startWithIcon = iconFirst,
        )
    }
}

@Composable
private fun CoverRow(
    icon: ImageVector,
    title: String,
    sub: String?,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(36.dp).background(cs.surfaceContainerHigh, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (enabled) cs.onSurface else cs.onSurfaceVariant)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = if (enabled) cs.onSurface else cs.onSurfaceVariant)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        trailing?.invoke()
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
    }
}
