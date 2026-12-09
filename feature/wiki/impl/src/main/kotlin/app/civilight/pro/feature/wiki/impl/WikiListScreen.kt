package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.designsystem.Cv
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.CvCard
import app.civilight.pro.core.designsystem.CvFab
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.EmptyState
import app.civilight.pro.core.designsystem.SaveStatus
import app.civilight.pro.core.designsystem.SearchField
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.ProjectNavButton
import app.civilight.pro.core.ui.eunNeun
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 카드 한 장의 최소 너비. 이 너비로 열 수를 정한다(커버 1–2열, 넓은 칸 3–4열). */
private val CardMinWidth = 168.dp

@Composable
internal fun WikiListScreen(key: WikiKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val meta by store.meta.collectAsState()
    val allPages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val save by store.saveState.collectAsState()
    val categories = meta?.categories ?: Category.Defaults

    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable(key.categoryId) { mutableStateOf(key.categoryId) }
    var creating by rememberSaveable { mutableStateOf(false) }
    // 고른 분류가 없어졌으면(지운 분류) 전체로.
    val chip = selected?.takeIf { id -> categories.any { it.id == id } }

    val live = remember(allPages) { allPages.filter { !it.archived } }
    val byId = remember(allPages) { allPages.associateBy { it.id } }
    val counts = remember(live) { live.groupingBy { it.kind }.eachCount() }
    val shown = remember(live, chip, query) {
        live.asSequence()
            .filter { chip == null || it.kind == chip }
            .filter { it.matches(query) }
            .sortedByDescending { it.updatedAt }
            // 즐겨찾기한 문서가 맨 앞(시안 12).
            .sortedByDescending { it.favorite }
            .toList()
    }

    Scaffold(
        topBar = {
            CvTopBar(
                title = copy.wiki,
                navigation = ProjectNavButton(root = true),
                actions = { SaveStatus(save.name) },
            )
        },
        floatingActionButton = {
            if (!store.readOnly) CvFab(
                onClick = { creating = true },
                label = chip?.let { "새 ${categories.nameOf(it)} 문서" } ?: "새 문서",
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner)) {
            val cols = (maxWidth / CardMinWidth).toInt().coerceIn(1, 4)
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp + navBottom),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "search", contentType = "search") {
                    SearchField(query, { query = it }, "이름 · 본문 검색")
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "chips", contentType = "chips") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = chip == null, onClick = { selected = null }, label = { Text("전체 ${live.size}") },
                                colors = subtleChipColors(), border = subtleChipBorder(chip == null),
                            )
                        }
                        items(categories, key = { it.id }) { c ->
                            FilterChip(
                                selected = chip == c.id,
                                onClick = { selected = if (chip == c.id) null else c.id },
                                label = { Text("${c.name} ${counts[c.id] ?: 0}") },
                                leadingIcon = { Icon(CvIcons.category(c.icon), null, Modifier.size(18.dp)) },
                                colors = subtleChipColors(), border = subtleChipBorder(chip == c.id),
                            )
                        }
                    }
                }
                if (loaded && shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty", contentType = "empty") {
                        val catName = chip?.let { categories.nameOf(it) }
                        val readOnlyNote = copy.say("이 ${copy.project.eunNeun()} 읽기 전용이에요.", "이 ${copy.project.eunNeun()} 읽기 전용이다.")
                        when {
                            query.isNotBlank() -> EmptyState(
                                copy.say("「${query.trim()}」에 맞는 문서가 없어요", "「${query.trim()}」에 걸리는 문서가 없군."),
                                if (chip != null) copy.say("다른 단어로 검색하거나 분류를 「전체」로 바꿔 보세요.", "다른 단어로 다시 찾거나 분류를 「전체」로 돌려 보자.")
                                else copy.say("다른 단어로 검색해 보세요. 제목 · 한 줄 설명 · 본문을 함께 검색해요.", "다른 단어로 다시 찾아보자. 제목 · 한 줄 설명 · 본문까지 함께 살핀다."),
                            )
                            live.isEmpty() -> EmptyState(
                                copy.say("아직 ${copy.wiki} 문서가 없어요", "${copy.wiki}에 아직 문서가 없군."),
                                if (store.readOnly) readOnlyNote
                                else copy.say(
                                    "오른쪽 아래 + 를 눌러 첫 문서를 만들어 보세요. 인물 · 국가 · 세력 · 장소 · 용어 · 사건으로 나눠 정리할 수 있어요.",
                                    "오른쪽 아래 + 로 첫 문서를 만들어 보자. 인물 · 국가 · 세력 · 장소 · 용어 · 사건으로 나눠 정리할 수 있다.",
                                ),
                            )
                            else -> EmptyState(
                                copy.say("아직 $catName 문서가 없어요", "$catName 문서는 아직 없군."),
                                if (store.readOnly) readOnlyNote else copy.say("오른쪽 아래 + 를 누르면 $catName 문서를 바로 만들어요.", "오른쪽 아래 + 로 $catName 문서를 바로 만들자."),
                            )
                        }
                    }
                }
                items(shown, key = { it.id }, contentType = { "card" }) { p ->
                    WikiCard(
                        page = p,
                        icon = categories.iconOf(p.kind),
                        kindName = categories.nameOf(p.kind),
                        affiliation = p.affiliation?.let { byId[it] }?.title,
                        store = store,
                        onClick = { nav.go(PageKey(key.projectId, p.id)) },
                    )
                }
            }
        }
    }

    if (creating) {
        app.civilight.pro.core.ui.NewDocSheet(
            store = store,
            fixedKind = chip,
            allowChapter = false,
            onDismiss = { creating = false },
            onCreated = { _, id ->
                creating = false
                nav.go(PageKey(key.projectId, id))
            },
        )
    }
}

/** 위키 카드: 분류 아이콘 · 제목(명조) · 한 줄 설명 · 소속. 높이를 맞추려고 줄 수를 고정한다. */
@Composable
private fun WikiCard(page: WikiPage, icon: String, kindName: String, affiliation: String?, store: app.civilight.pro.core.data.ProjectStore, onClick: () -> Unit) {
    CvCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 프로필이 있으면 그것(원), 없으면 분류 아이콘.
                val portrait = page.portrait
                if (portrait != null) app.civilight.pro.core.ui.PortraitView(portrait, page.title, store, size = 32.dp)
                else CategoryBadge(icon, 32.dp)
                Spacer(Modifier.size(8.dp))
                Text(kindName, style = MaterialTheme.typography.labelMedium, color = Cv.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    page.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 23.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (page.favorite) Icon(
                    androidx.compose.material.icons.Icons.Filled.Star, LocalAppCopy.current.favorites,
                    Modifier.padding(start = 4.dp).size(15.dp), tint = Cv.colors.mark,
                )
            }
            Text(
                page.subtitle.ifBlank { " " },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(20.dp)) {
                if (affiliation != null) {
                    Icon(CvIcons.category("shield"), null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(4.dp))
                    Text(affiliation, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
