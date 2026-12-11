package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.LocalWebLink
import app.civilight.pro.core.ui.rememberFx
import app.civilight.pro.core.effects.liquid.LiquidTransition
import app.civilight.pro.core.effects.liquid.LiquidTransitionKind
import app.civilight.pro.core.effects.liquid.LiquidTransitionState
import app.civilight.pro.core.effects.seal.WaxSeal
import app.civilight.pro.core.effects.seal.WaxSealState
import app.civilight.pro.core.effects.seal.rememberWaxSealState
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay
import app.civilight.pro.core.ui.CvDropdownMenu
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
import app.civilight.pro.core.ui.rememberDeviceAuth
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalProjectChrome
import kotlinx.coroutines.launch

/*
 * 서재 패널의 두 목록(시안 13 · 1부): 즐겨찾기한 프로젝트, 가린 항목.
 * 줄 모양은 시안 13 ④(표지 48×64 · 명조 제목 · 소개 · 고친 때)를 따른다.
 */

/** 서재 쪽 화면의 위 막대 왼쪽: ☰(서재 패널). */
@Composable
internal fun panelButton(): (@Composable () -> Unit)? {
    val chrome = LocalProjectChrome.current ?: return null
    if (chrome.panelPermanent) return null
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
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    // 차례는 홈 순서(홈 정리)와 같다.
    val list = homeProjects(all, settings)
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = { CvTopBar(title = copy.favorites, subtitle = if (list.isNotEmpty()) "${copy.favorites}한 ${copy.project} ${list.size}" else null, navigation = panelButton()) },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (list.isEmpty()) {
                val add = "「${copy.favoriteAdd}」".eulReul()
                EmptyState(
                    copy.say("${copy.favorites}한 ${copy.project.iGa()} 없어요", "${copy.favorites}한 ${copy.project.iGa()} 없군."),
                    copy.say(
                        "서재에서 표지 아래 ⋮ › $add 누르면 여기에 모여요. 서재 책장에서도 맨 앞에 놓여요.",
                        "서재에서 표지 아래 ⋮ › $add 누르면 여기에 모인다. 서재 책장에서도 맨 앞에 놓인다.",
                    ),
                )
                return@Box
            }
            LazyColumn(
                Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
            ) {
                items(list, key = { it.id }) { meta ->
                    ProjectRow(meta, onOpen = { openProject(app, nav, meta.id) }) {
                        IconButton(onClick = { scope.launch { if (!app.projects.setFavorite(meta.id, false)) snackbar.showSnackbar(copy.readOnlyFavorite()) } }) {
                            Icon(Icons.Filled.Star, contentDescription = copy.favoriteRemove, tint = Cv.colors.mark)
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
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val session = LocalHiddenSession.current
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var unhiding by remember { mutableStateOf<ProjectMeta?>(null) }
    var deleting by remember { mutableStateOf<ProjectMeta?>(null) }

    val deviceAuth = rememberDeviceAuth()
    fun ask() {
        if (asking) return
        asking = true
        problem = null
        // 화면 잠금이 없는 기기: 안내를 여기서 말투에 맞춰 쓴다(core의 같은 안내 대신).
        if (!deviceAuth.secure) {
            asking = false
            problem = copy.say(
                "기기에 화면 잠금(PIN · 패턴 · 지문)이 없어요. 기기 설정에서 잠금을 켜야 ${copy.hidden.eulReul()} 열 수 있어요.",
                "기기에 화면 잠금(PIN · 패턴 · 지문)이 걸려 있지 않군. 기기 설정에서 잠금을 먼저 켜야 ${copy.hidden.eulReul()} 열 수 있다.",
            )
            return
        }
        deviceAuth.authenticate("${copy.hidden} 보기") { r ->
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

    // 보이는 쪽(서고 안 · 밖)은 연출 순서에 맞춰 따로 둔다 — 잠금 자체(session)는 인증 즉시 풀리고 즉시 잠긴다.
    val fx = rememberFx()
    var inside by remember { mutableStateOf(session.unlocked) }
    val seal = rememberWaxSealState(locked = !session.unlocked)
    val door = remember(fx.live) { LiquidTransitionState(showingIncoming = inside) }
    LaunchedEffect(session.unlocked, fx.live) {
        val unlocked = session.unlocked
        if (unlocked == inside) return@LaunchedEffect
        if (unlocked) {
            if (fx.bigEffects) { seal.unlock(); if (fx.live) delay(WaxSealState.UNLOCK_MS.toLong()) }
            if (fx.live) door.forward()
            inside = true
        } else {
            if (fx.live) { door.back(); delay(LiquidTransitionKind.BlackSun.backMs + 40L) }
            inside = false
            if (fx.bigEffects) seal.lock()
        }
    }

    // 잠기면(5분 · 자물쇠) 목록에서 연 확인 창도 바로 닫는다(잠긴 서고 위에 풀기 · 지우기 창이 남지 않게).
    LaunchedEffect(session.unlocked) { if (!session.unlocked) { unhiding = null; deleting = null } }

    val hiddenIds = settings.hiddenProjects
    val list = all.filter { it.id in hiddenIds }.sortedByDescending { it.updatedAt }

    Scaffold(
        topBar = {
            CvTopBar(
                title = copy.hidden,
                navigation = panelButton(),
                actions = {
                    if (session.unlocked) IconButton(onClick = { session.lock() }) { Icon(Icons.Outlined.Lock, contentDescription = "지금 잠그기") }
                },
            )
        },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        // 잠긴 서고: 진홍 밀랍 봉인(큰 연출) + 안내. 풀리면 봉인이 갈라지고(1100ms) 검은 태양(900ms)으로 서고 안에 들어간다.
        // 다시 잠기면 문이 닫히고(검은 태양 거꾸로 650ms) 봉인을 다시 붓는다(1500ms, 시안 PLAN 5 「기밀 서고 잠금 · 풀기」).
        // 큰 연출을 끄면 봉인 없이 지금처럼, 동작 줄이기면 끝 그림으로 바로.
        val lockedView: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
              Column(Modifier.align(Alignment.Center).widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (fx.bigEffects) WaxSeal(
                    modifier = Modifier.size(176.dp).clearAndSetSemantics { },
                    state = seal,
                    paper = MaterialTheme.colorScheme.background,
                    quality = fx.quality,
                    reducedMotion = fx.reduced,
                )
                EmptyState(
                    title = copy.say("${copy.hidden.iGa()} 잠겨 있어요", "${copy.hidden.iGa()} 잠겨 있다."),
                    body = problem ?: copy.say("지문 · 얼굴 인증이나 기기 PIN · 패턴으로 잠금을 풀어요.", "지문 · 얼굴이나 기기 PIN · 패턴으로 봉인을 풀자."),
                    action = {
                        Button(onClick = { ask() }, enabled = !asking && !session.unlocked, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Outlined.LockOpen, null, Modifier.size(18.dp))
                            Text("  열기")
                        }
                    },
                )
              }
            }
        }
        val listView: @Composable () -> Unit = {
          // 잠기는 즉시 목록 대신 빈 종이 — 문이 닫히는(검은 태양 거꾸로) 동안 가린 목록이 보이거나 눌리거나 읽히지 않게.
          if (!session.unlocked) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clearAndSetSemantics { })
          else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
                        if (deviceAuth.blocksCapture) copy.say(
                            "잠금이 풀려 있어요. 5분 동안 보거나 편집하지 않으면 다시 잠겨요. 이 화면과 ${copy.hiddenProject.eunNeun()} 화면 캡처 · 최근 앱 미리보기에 나오지 않아요.",
                            "봉인이 풀려 있다. 5분간 손대지 않으면 다시 잠긴다. 이 화면과 ${copy.hiddenProject.eunNeun()} 화면 캡처 · 최근 앱 미리보기에 나오지 않는다.",
                        ) else copy.say(
                            "휴대폰에서 연 잠금이에요. 5분 동안 쓰지 않거나, 휴대폰에서 잠그거나, 연결이 끊기면 다시 잠겨요. 웹에서는 화면 캡처를 막지 못해요.",
                            "휴대폰에서 푼 봉인이다. 5분간 손대지 않거나, 휴대폰에서 잠그거나, 연결이 끊기면 다시 잠긴다. 웹에서는 화면 캡처를 막지 못한다.",
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    )
                }
                if (list.isEmpty()) {
                    val hideLabel = "「${copy.hide}」".ro()
                    EmptyState(
                        copy.say("${copy.hiddenProject.iGa()} 없어요", "${copy.hiddenProject.iGa()} 없군."),
                        copy.say(
                            "${copy.project} 설정 › $hideLabel 서재와 검색에서 숨기고 잠글 수 있어요.",
                            "${copy.project} 설정 › $hideLabel 서재와 검색에서 숨기고 잠글 수 있다.",
                        ),
                    )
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
                                CvDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("열기") }, leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) },
                                        onClick = { menu = false; openProject(app, nav, meta.id) })
                                    // 웹(휴대폰과 연결)에서는 가림 풀기를 휴대폰에서만(웹 설정은 휴대폰에 닿지 않음).
                                    if (LocalWebLink.current == null) DropdownMenuItem(text = { Text(copy.unhide) }, leadingIcon = { Icon(Icons.Outlined.LockOpen, null) },
                                        onClick = { menu = false; unhiding = meta })
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("삭제", color = MaterialTheme.colorScheme.error) },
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
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (fx.live) LiquidTransition(
                state = door,
                kind = LiquidTransitionKind.BlackSun,
                modifier = Modifier.fillMaxSize(),
                dark = fx.dark,
                quality = fx.quality,
                reducedMotion = false,
                outgoing = lockedView,
                incoming = listView,
            ) else if (inside) listView() else lockedView()
        }
    }

    // 풀기: 이미 지문 · PIN으로 연 목록 안이라 다시 묻지 않는다. 되돌릴 수 있는 일이라 먹 단추.
    unhiding?.let { meta ->
        ConfirmDialog(
            title = copy.say("${copy.unhide.eulReul()} 할까요?", "${copy.unhide.eulReul()} 할까?"),
            body = copy.say("서재 · 검색에 다시 나타나고 지문 · PIN 없이 열려요.", "다시 서재 · 검색에 드러나고 잠금 없이 바로 열린다."),
            confirmLabel = copy.unhide,
            inkButton = true,
            lead = { ProjectChip(meta) },
            onConfirm = {
                app.settings.setHidden(meta.id, false)
                scope.launch { snackbar.showSnackbar(copy.say("「${meta.title}」${objParticle(meta.title)} 서재로 되돌렸어요", "「${meta.title}」${objParticle(meta.title)} 서재로 되돌려 놓았다.")) }
            },
            onDismiss = { unhiding = null },
        )
    }
    deleting?.let { meta ->
        ConfirmDialog(
            title = copy.say("「${meta.title}」${objParticle(meta.title)} 삭제할까요?", "「${meta.title}」${objParticle(meta.title)} 완전히 지울까?"),
            body = copy.say(
                "${copy.project} 안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 영구 삭제돼요. 되돌릴 수 없어요.",
                "안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 사라지고, 다시 되돌릴 수 없다.",
            ),
            confirmLabel = "영구 삭제",
            onConfirm = {
                scope.launch {
                    runCatching { app.projects.delete(meta.id) }
                        .onSuccess { app.settings.setHidden(meta.id, false); snackbar.showSnackbar(copy.say("삭제했어요", "지웠다.")) }
                        .onFailure { snackbar.showSnackbar(copy.say("삭제하지 못했어요", "지우지 못했다.")) }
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
