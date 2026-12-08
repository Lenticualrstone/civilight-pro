package app.civilight.pro.feature.home.impl

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.MenuButton
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.AuthResult
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalProjectChrome
import app.civilight.pro.core.ui.authenticateDevice
import kotlinx.coroutines.launch

/*
 * 서재 패널의 두 목록(시안 13 · 1부): 즐겨찾기한 프로젝트, 가린 항목.
 * 줄 모양은 시안 13 ④(표지 48×64 · 명조 제목 · 소개 · 고친 때)를 따른다.
 */

/** 서재 쪽 화면의 위 막대 왼쪽: ☰(서재 패널). */
@Composable
internal fun panelButton(): (@Composable () -> Unit)? {
    val chrome = LocalProjectChrome.current ?: return null
    return { MenuButton { chrome.openPanel() } }
}

/** 프로젝트 한 줄: 표지 · 제목 · 소개 · 고친 때 + 끝 칸. */
@Composable
internal fun ProjectRow(meta: ProjectMeta, onOpen: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "열기", onClick = onOpen)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FramedCover(meta, Modifier.size(48.dp, 64.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                meta.title,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (meta.logline.isNotBlank()) Text(
                meta.logline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            MetaText(formatWhen(meta.updatedAt))
        }
        trailing()
    }
    HorizontalDivider(color = Cv.colors.hairline)
}

// ─────────────────────────── 즐겨찾기한 프로젝트 ───────────────────────────
@Composable
internal fun FavoritesContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val hidden = settings.hiddenProjects.toSet()
    val list = all.filter { it.favorite && !it.archived && it.id !in hidden }.sortedByDescending { it.openedAt }

    Scaffold(
        topBar = { CvTopBar(title = "즐겨찾기", subtitle = if (list.isNotEmpty()) "즐겨찾기한 프로젝트 ${list.size}" else null, navigation = panelButton()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (list.isEmpty()) {
                EmptyState("즐겨찾기한 프로젝트가 없어요", "서재에서 표지 아래 ⋮ › 「즐겨찾기에 추가」를 누르면 여기에 모여요. 서재 책장에서도 맨 앞에 놓여요.")
                return@Box
            }
            LazyColumn(
                Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
            ) {
                items(list, key = { it.id }) { meta ->
                    ProjectRow(meta, onOpen = { openProject(app, nav, meta.id) }) {
                        IconButton(onClick = { scope.launch { app.projects.setFavorite(meta.id, false) } }) {
                            Icon(Icons.Filled.Star, contentDescription = "즐겨찾기 해제", tint = Cv.colors.mark)
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────── 가린 항목 ───────────────────────────
/**
 * 들어오면 기기 인증 창이 저절로 뜬다. 풀리면 가린 프로젝트 목록(⋮ › 열기 · 가리기 풀기 · 지우기).
 * 5분 동안 쓰지 않으면 다시 잠긴다(앱 껍데기가 지켜본다). 위 막대 자물쇠로 바로 잠근다.
 * 이 화면과 가린 프로젝트는 캡처 · 최근 앱 미리보기에 나오지 않는다(FLAG_SECURE, 앱 껍데기).
 */
@Composable
internal fun HiddenContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val session = LocalHiddenSession.current
    val activity = LocalActivity.current
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var unhiding by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }

    fun ask() {
        val a = activity ?: return
        if (asking) return
        asking = true
        problem = null
        authenticateDevice(a, "가린 항목 보기") { r ->
            asking = false
            when (r) {
                AuthResult.Success -> session.unlock()
                AuthResult.Cancelled -> Unit
                is AuthResult.Unavailable -> problem = r.message
            }
        }
    }
    // 들어오면 바로 인증 창(따로 누를 단추 없이).
    LaunchedEffect(Unit) { if (!session.unlocked) ask() }

    val hiddenIds = settings.hiddenProjects
    val list = all.filter { it.id in hiddenIds }.sortedByDescending { it.updatedAt }

    Scaffold(
        topBar = {
            CvTopBar(
                title = "가린 항목",
                navigation = panelButton(),
                actions = {
                    if (session.unlocked) IconButton(onClick = { session.lock() }) { Icon(Icons.Outlined.Lock, contentDescription = "지금 잠그기") }
                },
            )
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (!session.unlocked) {
                EmptyState(
                    title = "가린 항목이 잠겨 있어요",
                    body = problem ?: "지문 · 얼굴 또는 기기 PIN · 패턴으로 열어요.",
                    modifier = Modifier.align(Alignment.Center).widthIn(max = 520.dp),
                    action = {
                        Button(onClick = { ask() }, enabled = !asking, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.LockOpen, null, Modifier.size(18.dp))
                            Text("  열기")
                        }
                    },
                )
                return@Box
            }
            Column(Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter)) {
                // 알림: 잠금이 풀려 있음 · 5분 · 캡처 막힘.
                Row(
                    Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .background(Cv.colors.accentContainer, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = Cv.colors.accent)
                    Text(
                        "잠금이 풀려 있어요. 5분 동안 보거나 고치지 않으면 다시 잠겨요. 이 화면과 가린 프로젝트는 화면 캡처 · 최근 앱 미리보기에 나오지 않아요.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    )
                }
                if (list.isEmpty()) {
                    EmptyState("가린 프로젝트가 없어요", "프로젝트 설정 › 「가리기」로 서재와 검색에서 숨기고 잠글 수 있어요.")
                    return@Column
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
                ) {
                    items(list, key = { it.id }) { meta ->
                        var menu by remember { mutableStateOf(false) }
                        ProjectRow(meta, onOpen = { session.touch(); openProject(app, nav, meta.id) }) {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "「${meta.title}」 메뉴") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("열기") }, leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) },
                                        onClick = { menu = false; openProject(app, nav, meta.id) })
                                    DropdownMenuItem(text = { Text("가리기 풀기") }, leadingIcon = { Icon(Icons.Outlined.LockOpen, null) },
                                        onClick = { menu = false; unhiding = meta })
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("지우기", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = { menu = false; deleting = meta },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 풀기: 이미 지문 · PIN으로 연 목록 안이라 다시 묻지 않는다. 되돌릴 수 있는 일이라 먹 단추.
    unhiding?.let { meta ->
        ConfirmDialog(
            title = "가리기를 풀까요?",
            body = "서재 · 찾기에 다시 보이고, 지문 · PIN 없이 열려요.",
            confirmLabel = "가리기 풀기",
            inkButton = true,
            lead = { ProjectChip(meta) },
            onConfirm = {
                app.settings.setHidden(meta.id, false)
                scope.launch { snackbar.showSnackbar("「${meta.title}」${objParticle(meta.title)} 서재로 되돌렸어요") }
            },
            onDismiss = { unhiding = null },
        )
    }
    deleting?.let { meta ->
        ConfirmDialog(
            title = "「${meta.title}」${objParticle(meta.title)} 지울까요?",
            body = "프로젝트 안의 원고와 위키 문서가 모두 영구히 지워집니다. 되돌릴 수 없어요.",
            confirmLabel = "영구히 지우기",
            onConfirm = {
                scope.launch {
                    runCatching { app.projects.delete(meta.id) }
                        .onSuccess { app.settings.setHidden(meta.id, false); snackbar.showSnackbar("지웠어요") }
                        .onFailure { snackbar.showSnackbar("지우지 못했어요") }
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

/** 확인 창 안의 작은 표지 + 명조 이름. */
@Composable
internal fun ProjectChip(meta: ProjectMeta) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FramedCover(meta, Modifier.size(36.dp, 48.dp))
        Text(meta.title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold))
    }
}
