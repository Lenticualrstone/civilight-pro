package app.civilight.pro

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.background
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
 * 사이드 패널(반대 색 띠): 서재로 · 찾기 · 목적지 4개 · 문서 목록(장 · 위키) · 설정.
 * 커버에서는 ≡로 여는 덮개, 넓은 화면에서는 늘 보인다.
 * 강조(시안 10 「나」): 지금 항목 = 보라 막대 · 아이콘 + 옅은 면, 다른 아이콘 · 머리말 = 라일락,
 * 제목 밑 짧은 금 선 · 장 번호 = 금, 마지막으로 쓴 장 = 「쓰는 중」 구슬(발광 점 + 금 테).
 */
@Composable
fun ProjectPanel(key: ProjectKey, navigator: Navigator, onNavigated: () -> Unit) {
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val band = Cv.colors.band
    val onBand = Cv.colors.onBand
    val current = navigator.current

    fun nav(block: () -> Unit) { block(); onNavigated() }

    Surface(color = band, contentColor = onBand, modifier = Modifier.fillMaxHeight()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(vertical = 8.dp)) {
            // 서재로 + 프로젝트 이름
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { nav { navigator.toLibrary() } }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "서재로", tint = Cv.colors.subtleOnBand, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("서재", style = MaterialTheme.typography.labelMedium, color = Cv.colors.subtleOnBand)
                    Text(
                        meta?.title ?: "", style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    // 제목 밑 짧은 금 머리카락 선(장식).
                    Spacer(Modifier.padding(top = 6.dp).width(48.dp).height(1.dp).background(Cv.colors.markOnBand))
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
                    item { PanelLabel("최근 위키 문서") }
                    itemsIndexed(docs, key = { _, p -> "p" + p.id }) { _, p ->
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
        Icon(icon, null, tint = if (selected) c.accentOnBand else c.subtleOnBand, modifier = Modifier.size(22.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = c.onBand,
        )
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
