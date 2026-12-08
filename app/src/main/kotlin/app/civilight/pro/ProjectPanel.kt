package app.civilight.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
 * 사이드 패널(반대 색 띠): 서재로 · 찾기 · 목적지 4개 · 문서 목록(장 · 위키) · 설정.
 * 커버에서는 ≡로 여는 덮개, 넓은 화면에서는 늘 보인다.
 */
@Composable
fun ProjectPanel(key: ProjectKey, navigator: Navigator, onNavigated: () -> Unit) {
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val band = Cv.colors.band
    val onBand = Cv.colors.onBand
    val onBand2 = Cv.colors.onBandVariant
    val current = navigator.current

    fun nav(block: () -> Unit) { block(); onNavigated() }

    Surface(color = band, contentColor = onBand, modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(vertical = 8.dp)) {
            // 서재로 + 프로젝트 이름
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { nav { navigator.toLibrary() } }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "서재로", tint = onBand2, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("서재", style = MaterialTheme.typography.labelMedium, color = onBand2)
                    Text(
                        meta?.title ?: "", style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PanelItem(Icons.Outlined.Search, "찾기", selected = false) {
                nav { navigator.switchTo(OverviewKey(key.projectId, focusSearch = true)) }
            }
            Spacer(Modifier.padding(4.dp))
            val dests = listOf(
                Triple(Destination.Overview, Icons.Outlined.Dashboard, OverviewKey(key.projectId)),
                Triple(Destination.Manuscript, Icons.Outlined.EditNote, ManuscriptKey(key.projectId)),
                Triple(Destination.Nodes, Icons.Outlined.AccountTree, NodesKey(key.projectId)),
                Triple(Destination.Wiki, Icons.Outlined.Article, WikiKey(key.projectId)),
            )
            for ((d, icon, target) in dests) {
                PanelItem(icon, d.label, selected = key.destination == d) { nav { navigator.switchTo(target) } }
            }

            LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
                val live = chapters.filter { !it.archived }
                if (live.isNotEmpty()) {
                    item { PanelLabel("장") }
                    items(live, key = { "c" + it.id }) { c ->
                        val sel = (current as? ChapterKey)?.chapterId == c.id
                        PanelDoc(c.title, sel) {
                            nav { navigator.switchTo(ManuscriptKey(key.projectId)); navigator.go(ChapterKey(key.projectId, c.id)) }
                        }
                    }
                }
                val docs = pages.filter { !it.archived }.sortedByDescending { it.updatedAt }.take(12)
                if (docs.isNotEmpty()) {
                    item { PanelLabel("최근 위키 문서") }
                    items(docs, key = { "p" + it.id }) { p ->
                        val sel = (current as? PageKey)?.pageId == p.id
                        PanelDoc(p.title, sel) {
                            nav { navigator.switchTo(WikiKey(key.projectId)); navigator.go(PageKey(key.projectId, p.id)) }
                        }
                    }
                }
            }
            PanelItem(Icons.Outlined.Settings, "설정", selected = false) { nav { navigator.go(SettingsKey) } }
        }
    }
}

@Composable
private fun PanelItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    // 선택 = 띠 안에서 한 번 더 뒤집은 알약(invSel).
    val bg = if (selected) Cv.colors.onBand else Color.Transparent
    val fg = if (selected) Cv.colors.band else Cv.colors.onBand
    Row(
        Modifier
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = fg)
    }
}

@Composable
private fun PanelLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Cv.colors.onBandVariant, modifier = Modifier.padding(start = 24.dp, top = 14.dp, bottom = 4.dp))
}

@Composable
private fun PanelDoc(title: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.bodyMedium,
        color = if (selected) Cv.colors.onBand else Cv.colors.onBandVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    )
}
