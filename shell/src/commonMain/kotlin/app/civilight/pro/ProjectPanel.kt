package app.civilight.pro

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Book
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalWebLink
import app.civilight.pro.core.ui.WebLinkInfo
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ro
import app.civilight.pro.feature.home.api.FavoritesKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.ProjectFavoritesKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.navigation.Destination
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/**
 * 프로젝트 패널(반대 색 띠, 시안 13 · 2부): 작품 이름 · 금 선 → 똑같이 나눈 둥근 네모 버튼 셋(서재로 · 프로젝트 설정 · 즐겨찾기)
 * → 찾기 막대 → 개요 · 원고 · 노드 · 위키 · 즐겨찾기 → 장 · 최근 위키 문서 → 아래 끝 「앱 설정」.
 * 커버에서는 ≡로 여는 덮개, 넓은 화면에서는 늘 보인다.
 * 강조(시안 10 「나」): 지금 항목 = 보라 막대 · 아이콘 + 옅은 면, 다른 아이콘 · 머리말 = 라일락,
 * 제목 밑 짧은 금 선 · 장 번호 · 켜진 즐겨찾기 = 금, 마지막으로 쓴 장 = 「쓰는 중」 구슬(발광 점 + 금 테).
 */
@Composable
fun ProjectPanel(key: ProjectKey, navigator: Navigator, onNavigated: () -> Unit) {
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val band = Cv.colors.band
    val onBand = Cv.colors.onBand
    val current = navigator.current
    val readOnly = remember(store) { store.readOnly }

    fun nav(block: () -> Unit) { block(); onNavigated() }

    Surface(color = band, contentColor = onBand, modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(vertical = 8.dp)) {
            // 작품 이름 + 금 머리카락 선.
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)) {
                Text(
                    meta?.title ?: "", style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.padding(top = 8.dp).width(48.dp).height(1.dp).background(Cv.colors.markOnBand))
            }
            // 둥근 네모 버튼 셋(글자 없이 아이콘, 이름은 읽어 주기로).
            val fav = meta?.favorite == true
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelSquare(Icons.Outlined.AutoStories, copy.library.ro(), Modifier.weight(1f)) { nav { navigator.toLibrary() } }
                PanelSquare(Icons.Outlined.Settings, "${copy.project} 설정", Modifier.weight(1f)) { nav { navigator.go(ProjectSettingsKey(key.projectId)) } }
                PanelSquare(
                    if (fav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    if (fav) "${copy.favoriteRemove} (지금 켜짐)" else copy.favoriteAdd,
                    Modifier.weight(1f),
                    tint = if (fav) Cv.colors.markOnBand else null,
                    enabled = !readOnly && meta?.archived == false,
                ) { scope.launch { app.projects.setFavorite(key.projectId, !fav) } }
            }
            // 찾기 막대: 누르면 개요의 찾기 칸으로.
            Row(
                Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, onBand.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { nav { navigator.switchTo(OverviewKey(key.projectId, focusSearch = true)) } }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = Cv.colors.subtleOnBand)
                Text("이 ${copy.project} 검색", style = MaterialTheme.typography.bodyLarge, color = Cv.colors.onBandVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val dests = listOf(
                Triple(Destination.Overview, Icons.Outlined.Dashboard, OverviewKey(key.projectId)),
                Triple(Destination.Manuscript, Icons.Outlined.EditNote, ManuscriptKey(key.projectId)),
                Triple(Destination.Nodes, Icons.Outlined.AccountTree, NodesKey(key.projectId)),
                Triple(Destination.Wiki, Icons.Outlined.Article, WikiKey(key.projectId)),
            )
            for ((d, icon, target) in dests) {
                PanelItem(icon, copy.label(d), selected = key.destination == d) { nav { navigator.switchTo(target) } }
            }
            val favCount = pages.count { it.favorite && !it.archived }
            PanelItem(Icons.Outlined.StarOutline, copy.favorites, selected = key.destination == Destination.Favorites, trail = if (favCount > 0) "$favCount" else null) {
                nav { navigator.switchTo(ProjectFavoritesKey(key.projectId)) }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                // 장 번호는 원고 목록과 같은 순서(index)로 센다.
                val live = chapters.filter { !it.archived }.sortedBy { it.index }
                if (live.isNotEmpty()) {
                    item { PanelLabel("장") }
                    itemsIndexed(live, key = { _, c -> "c" + c.id }) { i, c ->
                        val sel = (current as? ChapterKey)?.chapterId == c.id
                        PanelDoc(c.title, sel, number = "${i + 1}", writing = c.id == meta?.lastChapterId) {
                            nav { navigator.switchTo(ManuscriptKey(key.projectId)); navigator.go(ChapterKey(key.projectId, c.id)) }
                        }
                    }
                }
                val docs = pages.filter { !it.archived }.sortedByDescending { it.updatedAt }.take(12)
                if (docs.isNotEmpty()) {
                    item { PanelLabel("최근 ${copy.wiki} 문서") }
                    itemsIndexed(docs, key = { _, p -> "p" + p.id }) { _, p ->
                        val sel = (current as? PageKey)?.pageId == p.id
                        PanelDoc(p.title, sel) {
                            nav { navigator.switchTo(WikiKey(key.projectId)); navigator.go(PageKey(key.projectId, p.id)) }
                        }
                    }
                }
            }
            // 웹: 휴대폰에서 연 기밀 서고의 프로젝트 안이면 남은 시간 · 지금 잠그기(시안 9).
            val webLink = LocalWebLink.current
            if (webLink != null && webLink.vaultOpen) {
                val appSettings by app.settings.settings.collectAsState()
                if (key.projectId in appSettings.hiddenProjects) WebVaultSection(webLink, emptyList(), key.projectId) {}
            }
            // 프로젝트 설정과 헷갈리지 않게 「앱 설정」.
            PanelItem(Icons.Outlined.Tune, "앱 설정", selected = false) { nav { navigator.go(SettingsKey) } }
            if (LocalLibraryLanding.current) AccountCorner(navigator, onNavigated)
        }
    }
}

/**
 * 앱 패널(시안 13 · 1부 + 탐정 시안 홈 8절): 「Civilight」 · 금 선 → 홈 · 서재 · 즐겨찾기 · 조사 노트 → 구분선 → 가린 항목 → 아래 끝 설정.
 * 홈 · 서재 · 즐겨찾기 · 조사 노트 · 가린 항목은 같은 높이의 자리라서 늘 홈(맨 아래) 위에 하나만 쌓는다.
 * 펼친 화면의 홈에서는 늘 보이고, 그 밖에서는 ☰로 여는 덮개.
 */
@Composable
fun LibraryPanel(navigator: Navigator, onNavigated: () -> Unit, onNotice: (String) -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val projects by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val hidden = settings.hiddenProjects.toSet()
    val visible = projects.filter { it.id !in hidden }
    val activeCount = visible.count { !it.archived }
    val favCount = visible.count { it.favorite && !it.archived }
    val current = navigator.current
    val band = Cv.colors.band
    val onBand = Cv.colors.onBand

    fun nav(block: () -> Unit) { block(); onNavigated() }

    Surface(color = band, contentColor = onBand, modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(vertical = 8.dp)) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Civilight", style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp))
                Spacer(Modifier.padding(top = 4.dp).width(48.dp).height(1.dp).background(Cv.colors.markOnBand))
            }
            // 웹은 서재가 첫 화면이라 「홈」(모래시계 무대)을 두지 않는다.
            if (!LocalLibraryLanding.current) PanelItem(Icons.Outlined.HourglassEmpty, copy.home, selected = current == HomeKey) { nav { navigator.toHome() } }
            PanelItem(Icons.Outlined.AutoStories, copy.library, selected = current == LibraryKey, trail = "진행 중 $activeCount") { nav { navigator.toLibrary() } }
            PanelItem(Icons.Outlined.StarOutline, copy.favorites, selected = current == FavoritesKey, trail = if (favCount > 0) "$favCount" else null) {
                nav { navigator.toHome(); navigator.go(FavoritesKey) }
            }
            PanelItem(Icons.AutoMirrored.Outlined.LibraryBooks, copy.notes, selected = current == NotesKey) {
                nav { navigator.toHome(); navigator.go(NotesKey) }
            }
            val webLink = LocalWebLink.current
            if (webLink == null) {
                HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = onBand.copy(alpha = 0.12f))
                PanelItem(Icons.Outlined.Lock, copy.hidden, selected = current == HiddenKey) { nav { navigator.toHome(); navigator.go(HiddenKey) } }
                Spacer(Modifier.weight(1f))
            } else {
                // 웹(휴대폰과 연결): 기밀 서고는 평소 보이지 않고, 휴대폰에서 「웹에서도 열기」 했을 때만 이 자리에 열린다(시안 9).
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    if (webLink.vaultOpen) {
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = onBand.copy(alpha = 0.12f))
                        val vault = projects.filter { it.id in hidden }.map { it.id to it.title }
                        WebVaultSection(webLink, vault, null) { id ->
                            nav { app.settings.setLastProject(id); navigator.go(OverviewKey(id)) }
                        }
                    }
                }
            }
            PanelItem(Icons.Outlined.Settings, "설정", selected = current == SettingsKey) { nav { navigator.go(SettingsKey) } }
            if (LocalLibraryLanding.current) AccountCorner(navigator, onNavigated)
        }
    }
}

/** 둥근 네모 아이콘 버튼(높이 40, 누르는 자리는 위아래 여백까지 48). */
@Composable
private fun PanelSquare(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val onBand = Cv.colors.onBand
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(onBand.copy(alpha = 0.04f))
            .border(1.dp, onBand.copy(alpha = 0.16f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = (tint ?: onBand).copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
private fun PanelItem(icon: ImageVector, label: String, selected: Boolean, trail: String? = null, dim: Boolean = false, onClick: () -> Unit) {
    // 지금 항목 = 왼쪽 3dp 보라 막대 + 띠 위 옅은 면 + 보라 아이콘. 글자는 띠 글자색 그대로.
    val c = Cv.colors
    val bar = c.accentOnBand
    Row(
        Modifier
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.bandSelection else Color.Transparent)
            .then(
                if (selected) Modifier.drawBehind {
                    val w = 3.dp.toPx()
                    val inset = 10.dp.toPx()
                    drawRoundRect(bar, topLeft = Offset(0f, inset), size = Size(w, size.height - inset * 2), cornerRadius = CornerRadius(w))
                } else Modifier,
            )
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = (if (selected) c.accentOnBand else c.subtleOnBand).copy(alpha = if (dim) 0.55f else 1f), modifier = Modifier.size(22.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = c.onBand.copy(alpha = if (dim) 0.55f else 1f),
            modifier = Modifier.weight(1f),
        )
        if (trail != null) Text(trail, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.onBandVariant)
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Cv.colors.subtleOnBand, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp))
}

/**
 * 문서 행. [number]가 있으면 앞에 명조 금 번호(장), [writing]이면 끝에 「쓰는 중」 구슬.
 * 제목이 이미 「N장」으로 시작하면 번호를 겹쳐 쓰지 않고 제목의 「N장」을 금 명조로 칠한다(번호 칸은 비워 줄을 맞춘다).
 */
@Composable
private fun PanelDoc(title: String, selected: Boolean, number: String? = null, writing: Boolean = false, onClick: () -> Unit) {
    val c = Cv.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val prefix = number?.let { "${it}장" }?.takeIf { title.trimStart().startsWith(it) }
        val gold = SpanStyle(fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, color = c.markOnBand)
        val shown = if (prefix == null) AnnotatedString(title) else buildAnnotatedString {
            val t = title.trimStart()
            withStyle(gold) { append(prefix) }
            append(t.substring(prefix.length))
        }
        if (number != null) Text(
            if (prefix == null) number else "",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold),
            color = c.markOnBand,
            maxLines = 1,
            modifier = Modifier.width(26.dp),
        )
        Text(
            shown,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) c.onBand else c.onBandVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (writing) {
            Spacer(Modifier.width(8.dp))
            // 「쓰는 중」 구슬: 평면 점(빛 번짐 · 움직임 없음). 뜻은 글로 읽히게 따로 붙인다.
            Spacer(
                Modifier
                    .size(12.dp)
                    .border(1.5.dp, c.markOnBand, CircleShape)
                    .padding(1.5.dp)
                    .background(c.glow, CircleShape)
                    .semantics { contentDescription = "쓰는 중" },
            )
        }
    }
}

/**
 * 웹 · 휴대폰에서 연 기밀 서고(시안 9): 금 머리 「기밀 서고 · 열림  4:12」 → 가린 프로젝트들 → 캡처 안내 → 「지금 잠그기」.
 * 남은 시간은 웹 연결 쪽 5분 잠금([WebLinkInfo.vaultLeftMs]). [projects]가 비면 프로젝트 줄 없이(프로젝트 안).
 */
@Composable
private fun WebVaultSection(link: WebLinkInfo, projects: List<Pair<String, String>>, currentProjectId: String?, onOpen: (String) -> Unit) {
    val c = Cv.colors
    var left by remember { mutableLongStateOf(link.vaultLeftMs) }
    LaunchedEffect(link) { while (true) { left = link.vaultLeftMs; delay(1_000) } }
    val sec = (left + 999) / 1000
    val clock = "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    val spoken = if (sec >= 60) "${sec / 60}분 ${sec % 60}초" else "${sec}초"
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 6.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "기밀 서고 열림, $spoken 뒤 잠김" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.LockOpen, null, Modifier.size(16.dp), tint = c.markOnBand)
        Text("기밀 서고 · 열림", style = MaterialTheme.typography.labelMedium, color = c.markOnBand, modifier = Modifier.weight(1f))
        Text(clock, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = c.markOnBand)
    }
    for ((id, title) in projects) {
        PanelItem(Icons.Outlined.Book, title, selected = id == currentProjectId) { onOpen(id) }
    }
    Text(
        "웹에서는 화면 캡처를 막지 못해요. $spoken 동안 쓰지 않으면 다시 잠겨요.",
        style = MaterialTheme.typography.bodySmall,
        color = c.subtleOnBand,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .fillMaxWidth()
            .border(1.dp, c.onBand.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, c.onBand.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .clickable(role = Role.Button) { link.lockVault() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = c.onBand)
        Text("지금 잠그기", style = MaterialTheme.typography.labelLarge, color = c.onBand)
    }
}
