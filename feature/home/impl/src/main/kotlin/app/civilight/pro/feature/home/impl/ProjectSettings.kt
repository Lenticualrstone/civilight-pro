package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.home.api.ProjectFavoritesKey
import app.civilight.pro.feature.home.api.HourglassColorsKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.wiki.api.PageKey
import kotlinx.coroutines.launch

/*
 * 프로젝트 설정(시안 13 · 2부 ②): 서재 메뉴 · 개요에 흩어져 있던 것(이름 · 소개, 표지, 분류, 내보내기, 보관)을
 * 한 화면에 모으고 즐겨찾기 · 가리기 · 지우기를 더한다. 가리기는 먹 단추 확인(3부 ①), 지우기만 빨강.
 */
@Composable
internal fun ProjectSettingsContent(key: ProjectSettingsKey) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val readOnly = remember(store) { store.readOnly }
    val snackbar = remember { SnackbarHostState() }

    var renaming by remember { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf(false) }
    val saveCover = rememberCoverSaver(store)
    var categories by remember { mutableStateOf(false) }
    var hiding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val exportLauncher = rememberDocLauncher("settings-export") { uri, _ ->
        scope.launch {
            runCatching { app.projects.exportCvlt(key.projectId, uri) }
                .onSuccess { snackbar.showSnackbar(copy.say("파일로 내보냈어요", "파일로 내보냈다.")) }
                .onFailure { snackbar.showSnackbar(copy.say("내보내지 못했어요. 다른 곳에 저장해 보세요.", "내보내지 못했다. 다른 곳에 저장해 보자.")) }
        }
    }

    Scaffold(
        topBar = { CvTopBar(title = "${copy.project} 설정", navigation = ProjectNavButton(root = false)) },
        snackbarHost = { CvSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        val m = meta ?: return@Scaffold
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
            ) {
                // 머리: 선반 표지 · 이름 · 소개.
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    FramedCover(m, Modifier.size(72.dp, 96.dp), store)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp))
                        if (m.logline.isNotBlank()) Text(m.logline, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                SettingsDivider()
                SettingRow(Icons.Outlined.Edit, "이름 · 한 줄 소개", enabled = !readOnly) { renaming = true }
                SettingRow(Icons.Outlined.Image, "표지", "넓은 16:9 → 선반 3:4 이어서", enabled = !readOnly) { cover = true }
                // 표지 › 모래시계 색(탐정 시안 홈): 홈 모래시계 · 현상 액자의 네 칸. 오른쪽에 지금 견본.
                HourglassColorsRow(m) { nav.go(HourglassColorsKey(m.id)) }
                SettingRow(Icons.Outlined.Category, "분류", "추가 · 이름 · 아이콘", enabled = !readOnly) { categories = true }
                // 시안 19 8부 ③: 프로젝트마다 하나, 처음 꺼짐. 켜도 바뀌는 곳은 원고 프로필 테 · 입력란 화자 원 · 화자 목록 · 노드 점뿐.
                SwitchRow(
                    Icons.Outlined.Palette, "인물 대표색 보이기",
                    copy.say(
                        "${copy.manuscript} 프로필 테 · 화자 목록 · ${copy.nodes} 점에 문서의 대표색을 써요. 대표색은 인물 · 국가 · 세력 문서의 색상 시안지를 꾹 눌러 정해요.",
                        "${copy.manuscript} 프로필 테 · 화자 목록 · ${copy.nodes} 점에 문서의 대표색을 쓴다. 대표색은 인물 · 국가 · 세력 문서의 색상 시안지를 꾹 눌러 정한다.",
                    ),
                    checked = m.showAccent, enabled = !readOnly,
                ) { on -> scope.launch { store.updateMeta { it.copy(showAccent = on) } } }
                SettingRow(
                    if (m.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline, copy.favorites,
                    if (m.favorite) "켜짐 — 서재 책장 맨 앞" else "꺼짐", enabled = !readOnly && !m.archived,
                    iconTint = Cv.colors.mark, chevron = false,
                ) { scope.launch { app.projects.setFavorite(m.id, !m.favorite) } }
                SettingRow(Icons.Outlined.IosShare, "파일로 내보내기") {
                    exportLauncher.create(ProjectRepository.FILE_MIME, "${safeFileName(m.title)}.${ProjectRepository.FILE_EXTENSION}", m.id)
                }
                SettingRow(Icons.Outlined.Lock, copy.hide, "서재와 검색에서 숨기고 잠금") { hiding = true }
                if (!m.archived) SettingRow(Icons.Outlined.Archive, copy.archive, "서재 「${copy.archive}」 책장으로 옮기기", enabled = !readOnly) {
                    scope.launch { app.projects.setArchived(m.id, true); nav.toLibrary() }
                } else SettingRow(Icons.Outlined.Unarchive, "되돌리기", "${copy.archive}에서 진행 중으로", enabled = !readOnly) {
                    scope.launch { app.projects.setArchived(m.id, false); snackbar.showSnackbar(copy.say("진행 중으로 옮겼어요", "진행 중으로 옮겼다.")) }
                }
                SettingRow(Icons.Outlined.DeleteForever, "${copy.project} 삭제", danger = true) { deleting = true }
            }
        }
    }

    val m = meta ?: return
    if (renaming) RenameProjectDialog(
        meta = m,
        onDismiss = { renaming = false },
        onSave = { title, logline -> renaming = false; scope.launch { app.projects.rename(m.id, title, logline) } },
    )
    if (cover) PortraitEditorSheet(
        current = m.cover,
        fallbackName = m.title,
        store = store,
        use = PortraitUse.Cover,
        onDismiss = { cover = false },
        onSave = { p -> cover = false; saveCover(p) },
    )
    if (categories) CategoriesDialog(store, pages, onDismiss = { categories = false })
    if (hiding) ConfirmDialog(
        title = copy.say("이 ${copy.project.eulReul()} ${copy.hidden.ro()} 옮길까요?", "이 ${copy.project.eulReul()} ${copy.hidden.ro()} 옮길까?"),
        body = copy.say(
            "서재 · ${copy.favorites} · 검색에서 사라지고, 서재 패널의 「${copy.hidden}」에서 지문 · PIN으로만 열려요.\n" +
                "앱 안의 잠금일 뿐 파일이 암호화되진 않아요. 이미 내보낸 파일은 숨겨지지 않아요.",
            "서재 · ${copy.favorites} · 검색에서 자취를 감추고, 서재 패널의 「${copy.hidden}」에서 지문 · PIN으로만 열린다.\n" +
                "앱 안의 잠금일 뿐 파일 자체를 암호화하진 않는다. 이미 내보낸 파일은 숨겨지지 않는다.",
        ),
        confirmLabel = copy.hide,
        inkButton = true,
        lead = { ProjectChip(m) },
        onConfirm = { app.settings.setHidden(m.id, true); nav.toLibrary() },
        onDismiss = { hiding = false },
    )
    if (deleting) ConfirmDialog(
        title = copy.say("「${m.title}」${objParticle(m.title)} 삭제할까요?", "「${m.title}」${objParticle(m.title)} 완전히 지울까?"),
        body = copy.say(
            "${copy.project} 안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 영구 삭제돼요. 되돌릴 수 없어요.\n남겨 두려면 먼저 「파일로 내보내기」로 저장하세요.",
            "안의 ${copy.manuscript.gwaWa()} ${copy.wiki} 문서가 모두 사라지고, 다시 되돌릴 수 없다.\n남겨 두려면 먼저 「파일로 내보내기」로 저장해 두자.",
        ),
        confirmLabel = "영구 삭제",
        onConfirm = {
            val id = m.id
            nav.toLibrary()
            app.scope.launch {
                if (app.settings.settings.value.lastProjectId == id) app.settings.setLastProject(null)
                runCatching { app.projects.delete(id) }.onSuccess { app.settings.setHidden(id, false) }
            }
        },
        onDismiss = { deleting = false },
    )
}

/** 「모래시계 색」 줄: 표지 바로 아래, 지금 네 칸 견본(원 4분할)을 오른쪽에. */
@Composable
private fun HourglassColorsRow(meta: app.civilight.pro.core.model.ProjectMeta, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 54.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("모래시계 색", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
            Text("${LocalAppCopy.current.home} 모래시계 · 현상 액자 — 표지 사진으로 만든 조합", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        QuarterCircle(meta.hourglassSet(), 28.dp)
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
    }
    SettingsDivider()
}

@Composable
private fun SettingsDivider() = androidx.compose.material3.HorizontalDivider(color = Cv.colors.hairline)

/** 설정 한 줄: 네모 아이콘 · 이름 · 설명 · ›. [danger]면 빨강(지우기만). */
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    sub: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    iconTint: androidx.compose.ui.graphics.Color? = null,
    chevron: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val color = if (danger) cs.error else cs.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(36.dp).background(cs.surfaceContainerHigh, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(18.dp), tint = if (!enabled) cs.onSurfaceVariant else iconTint ?: color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = if (enabled) color else cs.onSurfaceVariant)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        if (chevron) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
    }
    SettingsDivider()
}

/** 켜고 끄는 설정 한 줄: 네모 아이콘 · 이름 · 설명 · 스위치. 줄 전체를 눌러도 바뀐다. */
@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    sub: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(36.dp).background(cs.surfaceContainerHigh, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(18.dp), tint = if (enabled) cs.onSurface else cs.onSurfaceVariant) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = if (enabled) cs.onSurface else cs.onSurfaceVariant)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
    SettingsDivider()
}

/** 분류: 눌러 이름 · 아이콘 고치기(비어 있는 사용자 분류는 지우기), 끝에 「분류 추가」. */
@Composable
private fun CategoriesDialog(store: app.civilight.pro.core.data.ProjectStore, pages: List<WikiPage>, onDismiss: () -> Unit) {
    val meta by store.meta.collectAsState()
    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("분류") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                meta?.categories.orEmpty().forEach { c ->
                    val n = pages.count { it.kind == c.id && !it.archived }
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { editing = c }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(CvIcons.category(c.icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(c.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { adding = true }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
                    Text("분류 추가")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
    if (adding) CategoryDialog(
        initial = null, canDelete = false,
        onDismiss = { adding = false },
        onSave = { name, icon -> adding = false; store.addCategory(name, icon) },
        onDelete = {},
    )
    editing?.let { c ->
        val used = pages.any { it.kind == c.id }
        CategoryDialog(
            initial = c,
            canDelete = !used && !c.builtin,
            onDismiss = { editing = null },
            onSave = { name, icon -> editing = null; store.updateCategory(c.copy(name = name.trim(), icon = icon)) },
            onDelete = { editing = null; store.removeCategory(c.id) },
        )
    }
}

// ─────────────────────────── 프로젝트 즐겨찾기(분류별) ───────────────────────────
/** 프로젝트 패널 › 즐겨찾기: 별을 붙인 위키 문서를 분류별로(시안 12 · 2부 ④). */
@Composable
internal fun ProjectFavoritesContent(key: ProjectFavoritesKey) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val pages by store.pages.collectAsState()
    val cats = meta?.categories.orEmpty()
    val favs = pages.filter { it.favorite && !it.archived }
    val groups = cats.mapNotNull { c -> favs.filter { it.kind == c.id }.sortedWith(compareBy(koreanCollator()) { it.title }).takeIf { it.isNotEmpty() }?.let { c to it } }

    Scaffold(
        topBar = { CvTopBar(title = copy.favorites, navigation = ProjectNavButton(root = true)) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(Modifier.padding(inner).fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (favs.isEmpty()) {
                EmptyState(
                    copy.say("${copy.favorites}한 문서가 없어요", "${copy.favorites}한 문서가 없군."),
                    copy.say(
                        "${copy.wiki} 문서 상단 바의 별을 누르면 여기에 분류별로 모여요. 분류 목록에서도 맨 앞에 놓여요.",
                        "${copy.wiki} 문서 상단 바의 별을 누르면 여기에 분류별로 모인다. 분류 목록에서도 맨 앞에 놓인다.",
                    ),
                )
                return@Box
            }
            LazyColumn(
                Modifier.fillMaxSize().widthIn(max = 720.dp).align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
            ) {
                item { MetaText("이 ${copy.project}에서 ${copy.favorites}한 문서 ${favs.size} · 분류별로", Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp)) }
                groups.forEach { (c, list) ->
                    item(key = "h-${c.id}") {
                        Text(
                            c.name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Cv.colors.accent,
                            modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { nav.go(PageKey(key.projectId, p.id)) }
                                .heightIn(min = 60.dp)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            PageThumb(p, c, store, size = 36.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(p.title, style = MaterialTheme.typography.titleSmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp))
                                if (p.subtitle.isNotBlank()) Text(p.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Filled.Star, contentDescription = copy.favorites, Modifier.size(18.dp), tint = Cv.colors.mark)
                        }
                        SettingsDivider()
                    }
                }
            }
        }
    }
}
