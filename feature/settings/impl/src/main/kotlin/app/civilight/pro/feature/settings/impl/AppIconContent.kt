package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.ui.CvAlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.brand.AppIconImage
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.designsystem.BackButton
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.WidthAware

/**
 * 설정 › 앱 아이콘. 참고안(research/app-icon-picker.md): 별도 화면 격자 · 원 마스크 · 아래 이름 · 바깥 테(Signal · DuckDuckGo),
 * 누르면 확인 대화상자(Signal · DuckDuckGo · Firefox). 기본 아이콘은 첫 칸, 배지 없음.
 * 커버(좁은 화면) 3열, 펼친 화면 4열(8개 = 두 줄).
 */
@Composable
internal fun AppIconContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val copy = LocalAppCopy.current
    val settings by app.settings.settings.collectAsState()
    val current = AppIcons.byId(settings.appIcon)

    // 화면을 열 때 PackageManager에 켜진 별칭과 설정값을 맞춘다(PackageManager를 믿는다).
    LaunchedEffect(Unit) { AppIconSwitcher.reconcile(ctx, app.settings) }

    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    var failedId by rememberSaveable { mutableStateOf<String?>(null) }

    fun apply(target: AppIcon) {
        val previous = AppIcons.byId(app.settings.settings.value.appIcon)
        if (previous.id == target.id) return
        val ok = AppIconSwitcher.switch(ctx, app.settings, previous, target)
        if (!ok) failedId = target.id
    }

    Scaffold(
        topBar = { CvTopBar("앱 아이콘", navigation = { BackButton { nav.back() } }) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        WidthAware(Modifier.padding(inner).fillMaxSize()) { wide ->
            val columns = if (wide) 4 else 3
            val navInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues()
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxSize()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 12.dp,
                    bottom = 24.dp + navInsets.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    // 격자 위 안내 한 줄(시안 appicon.py NOTE).
                    Text(
                        copy.say(
                            "홈 화면 아이콘과 앱 시작 화면이 함께 바뀌어요. 알림 아이콘은 그대로예요.",
                            "홈 화면 아이콘과 시작 화면이 함께 바뀐다. 알림 아이콘은 그대로다.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                    )
                }
                items(AppIcons.All, key = { it.id }) { icon ->
                    IconCell(
                        icon = icon,
                        selected = icon.id == current.id,
                        onClick = { if (icon.id != current.id) pendingId = icon.id },
                    )
                }
            }
        }
    }

    pendingId?.let { id ->
        val target = AppIcons.byId(id)
        ConfirmIconDialog(
            icon = target,
            onConfirm = { pendingId = null; apply(target) },
            onDismiss = { pendingId = null },
        )
    }

    failedId?.let { id ->
        val target = AppIcons.byId(id)
        CvAlertDialog(
            onDismissRequest = { failedId = null },
            title = { Text(copy.say("아이콘을 변경하지 못했어요", "아이콘을 바꾸지 못했다.")) },
            text = { Text(copy.say("이전 아이콘으로 되돌렸어요. 잠시 뒤 다시 시도해 주세요.", "이전 아이콘으로 되돌려 두었다. 잠시 뒤 다시 해 보자.")) },
            confirmButton = { TextButton(onClick = { failedId = null; apply(target) }) { Text("다시 시도") } },
            dismissButton = { TextButton(onClick = { failedId = null }) { Text("닫기") } },
        )
    }
}

/** 격자 한 칸: 아이콘(원) + 아래 이름. 고른 것 = 바이올렛 바깥 테 + 체크, 이름 굵게. */
@Composable
private fun IconCell(icon: AppIcon, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val description = if (selected) "${icon.label} · 지금 아이콘" else icon.label
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(top = 8.dp, bottom = 6.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(76.dp)
                    .then(if (selected) Modifier.border(3.dp, cs.primary, CircleShape) else Modifier)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIconImage(icon.id, Modifier.size(64.dp))
            }
            if (selected) Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(cs.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(14.dp)) }
        }
        Text(
            icon.label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) cs.onSurface else cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 바꾸기 전 확인: 미리보기 · 이름 · 앱이 닫힐 수 있음 · 런처에 따라 바로가기가 사라질 수 있음. */
@Composable
private fun ConfirmIconDialog(icon: AppIcon, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val copy = LocalAppCopy.current
    CvAlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIconImage(icon.id, Modifier.size(76.dp)) },
        title = { Text(copy.say("${"「${icon.label}」".ro()} 변경할까요?", "${"「${icon.label}」".ro()} 바꿀까?"), textAlign = TextAlign.Center) },
        text = {
            Text(
                copy.say(
                    "홈 화면의 앱 아이콘과 시작 화면이 바뀌어요. 변경하면 앱이 닫힐 수 있어요 — 다시 열면 새 아이콘으로 시작해요. " +
                        "런처에 따라 홈 화면 바로가기가 사라지거나, 새 아이콘이 몇 초 뒤에 보일 수 있어요.",
                    "홈 화면의 앱 아이콘과 시작 화면이 바뀐다. 바꾸면 앱이 닫힐 수 있다 — 다시 열면 새 아이콘으로 시작한다. " +
                        "런처에 따라 홈 화면 바로가기가 사라지거나, 새 아이콘이 몇 초 늦게 보일 수 있다.",
                ),
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("변경") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
