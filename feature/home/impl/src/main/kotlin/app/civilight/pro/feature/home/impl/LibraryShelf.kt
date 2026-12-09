package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.SansFamily
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.ro
import app.civilight.pro.core.ui.PortraitView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// 서재 「가 · 표지 책장」(시안 11, design/features/gen/home.py의 a_phone · a_wide2)의 조각.
// 색은 모두 역할(Cv.colors · colorScheme)에서. 먹(primary)이 주 동작, 금(mark)은 표식 · 액자, 은(meta)은 시각 · 분량.

// ─────────────────────────── 머리 ───────────────────────────
/** 작은 자간 넓은 세리프 글자표 「CIVILIGHT」(금). */
@Composable
internal fun Wordmark(modifier: Modifier = Modifier) {
    Text(
        "CIVILIGHT",
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 3.sp,
        ),
        color = Cv.colors.mark,
    )
}

/** 파일 열기 아이콘 단추(48dp). 설정은 서재 패널로 옮겼다(시안 13). */
@Composable
internal fun LibraryTools(onOpenFile: () -> Unit) {
    IconButton(onClick = onOpenFile) { Icon(Icons.Outlined.FileOpen, contentDescription = "파일 열기") }
}

/** 큰 제목 「서재」 + 「진행 중 N · 보관 M」. */
@Composable
internal fun LibraryTitle(activeCount: Int, archivedCount: Int, modifier: Modifier = Modifier) {
    val copy = LocalAppCopy.current
    Column(modifier) {
        Text(
            "서재",
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
            modifier = Modifier.semantics { heading() },
        )
        if (activeCount + archivedCount > 0) MetaText("진행 중 $activeCount · ${copy.archive} $archivedCount")
    }
}

@Composable
internal fun MetaText(text: String, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = Cv.colors.meta, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** 구역 머리: 왼쪽 제목, 오른쪽 「보관 N ›」 같은 동작(48dp 높이). */
@Composable
internal fun ShelfSectionHead(title: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
            modifier = Modifier.semantics { heading() },
        )
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onAction)
                .heightIn(min = 48.dp)
                .padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(actionLabel, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ─────────────────────────── 표식 · 표지 ───────────────────────────
/** 「쓰는 중」 구슬: 9dp 발광 점 + 1.5dp 금 테. 평면(번짐 · 움직임 없음). */
@Composable
internal fun WritingOrb(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(Cv.colors.markLine)
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(Cv.colors.glow),
    )
}

/**
 * 세로 표지(3:4): 금 머리카락 액자(1dp) + 안쪽 3dp 여백 + 옅은 그림자 한 겹.
 * 안은 앱의 표지 체계(PortraitView: 사진 또는 아이콘 + 채도 낮은 바탕, 없으면 제목 첫 글자).
 * 사진 표지일 때만 프로젝트 저장소를 연다. [store]를 이미 가지고 있으면 넘긴다.
 */
@Composable
internal fun FramedCover(meta: ProjectMeta, modifier: Modifier, store: ProjectStore? = null) {
    val app = LocalAppContainer.current
    val s = store ?: if (meta.cover?.image != null) remember(meta.id) { app.projects.open(meta.id) } else null
    val outer = RoundedCornerShape(6.dp)
    Box(
        modifier
            .shadow(1.dp, outer)
            .background(MaterialTheme.colorScheme.surface, outer)
            .border(1.dp, Cv.colors.markLine, outer)
            .padding(3.dp),
    ) {
        PortraitView(
            // 선반용 3:4 사진이 있으면 그것(표지 자르기 2/2), 없으면 넓은 표지를 가운데로.
            portrait = meta.cover?.let { c -> c.shelf?.let { c.copy(image = it) } ?: c },
            fallbackName = meta.title,
            store = s,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(3.dp),
            border = false,
        )
    }
}

// ─────────────────────────── 책장 한 칸 ───────────────────────────
/**
 * 표지 + 제목(즐겨찾기면 앞에 금 별, 쓰는 중이면 구슬, 끝에 ⋮) + 고친 때. 누르면 열고, ⋮ 또는 길게 누르면 메뉴.
 * [width]가 null이면 받은 칸 너비를 채운다(격자).
 */
@Composable
internal fun ShelfItem(
    meta: ProjectMeta,
    writing: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    menu: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val copy = LocalAppCopy.current
    val sized = if (width != null) modifier.width(width) else modifier.fillMaxWidth()
    Box(sized) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = "열기",
                    onLongClickLabel = "메뉴",
                    onLongClick = { menuOpen = true },
                    onClick = onOpen,
                )
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FramedCover(meta, Modifier.fillMaxWidth().aspectRatio(3f / 4f))
            // 폰 선반은 칸이 좁아 ⋮까지 들어가면 제목이 거의 안 보인다 → 제목은 두 줄까지, 별 · 점 · ⋮은 첫 줄에 맞춘다.
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // 즐겨찾기 = 제목 앞 작은 금 별(시안 12).
                if (meta.favorite) Icon(
                    Icons.Filled.Star, contentDescription = copy.favorites, tint = Cv.colors.mark,
                    modifier = Modifier.padding(top = 7.dp).size(13.dp),
                )
                Text(
                    meta.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = true).padding(top = 5.dp),
                )
                if (writing) WritingOrb(Modifier.padding(top = 8.dp).semantics { contentDescription = "쓰는 중" })
                // ⋮(세부) 메뉴. 누르는 자리는 32dp, 둘레까지 넉넉히.
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "메뉴") { menuOpen = true }
                        .semantics { contentDescription = "「${meta.title}」 메뉴" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.MoreVert, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            MetaText(formatWhen(meta.updatedAt), Modifier.padding(bottom = 2.dp))
        }
        menu(menuOpen) { menuOpen = false }
    }
}

// ─────────────────────────── 이어 쓰기 카드 ───────────────────────────
/**
 * 이어 쓰기(마지막으로 연 프로젝트). [pillar]가 false면 폰: 왼쪽 표지 96×128 + 오른쪽 글, 아래 인용 · 단추.
 * true면 펼친 화면 왼쪽 기둥: 받은 높이를 다 쓰고(표지 가운데 · 글 · 빈 칸 · 인용 · 단추), 모자라면 표지를 줄이거나 빼고 안에서 넘긴다.
 */
@Composable
internal fun ContinueHero(meta: ProjectMeta, pillar: Boolean, modifier: Modifier, onOpen: (chapterId: String?) -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val store = remember(meta.id) { app.projects.open(meta.id) }
    val storeMeta by store.meta.collectAsState()
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val loaded by store.loaded.collectAsState()
    val chapter = continueChapter(storeMeta ?: meta, chapters)
    val blocksFlow: StateFlow<List<Block>> = remember(store, chapter?.id) {
        chapter?.let { store.blocks(it.id) } ?: MutableStateFlow(emptyList())
    }
    val blocks by blocksFlow.collectAsState()
    val names = remember(pages) { pages.associate { it.id to it.title } }
    val last = blocks.lastOrNull { it.text.isNotBlank() }

    val m = storeMeta ?: meta
    // 다 읽기 전에는 「장이 없어요」라고 잘못 말하지 않게 비워 둔다.
    val amount = if (!loaded) "" else listOfNotNull(
        chapters.count { !it.archived }.takeIf { it > 0 }?.let { "${copy.manuscript} ${it}장" },
        pages.count { !it.archived }.takeIf { it > 0 }?.let { "${copy.wiki} $it" },
    ).joinToString(" · ")
    val metaLine = listOf(formatWhen(m.updatedAt), amount).filter { it.isNotBlank() }.joinToString(" · ")
    val hint = when {
        !loaded -> null
        chapter == null -> copy.say("개요에서 새 장을 만드세요.", "개요에서 새 장을 만들어 보자.")
        last == null -> copy.say("아직 비어 있어요. 첫 블록을 써 보세요.", "아직 비어 있군. 첫 블록을 써 보자.")
        else -> null
    }
    // 읽는 중에 누르면 개요만 연다(장 id를 아직 모름).
    val go = { onOpen(if (loaded) chapter?.id else meta.lastChapterId) }
    val buttonLabel = if (loaded && chapter == null) "개요 열기" else "이어 쓰기"

    val shape = RoundedCornerShape(if (pillar) 18.dp else 16.dp)
    val (bg, fg) = Cv.surfaceColors("card")
    Surface(
        color = bg, contentColor = fg, shape = shape,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        shadowElevation = 1.dp,
        modifier = modifier.clip(shape).clickable(role = Role.Button, onClickLabel = "이어 쓰기", onClick = go),
    ) {
        val label: @Composable () -> Unit = {
            Text("이어 쓰기", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp), color = Cv.colors.subtle)
        }
        val title: @Composable () -> Unit = {
            Text(
                m.title,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = if (pillar) 21.sp else 20.sp, lineHeight = 26.sp),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val chapterRow: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (loaded && chapter != null) WritingOrb(Modifier.semantics { contentDescription = "쓰는 중" })
                Text(
                    when { !loaded -> " "; chapter == null -> copy.say("장이 없어요", "장이 없군."); else -> chapter.title },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val quote: @Composable () -> Unit = {
            if (last != null) LastLine(last, names, maxLines = if (pillar) 4 else 3)
            else if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val button: @Composable () -> Unit = {
            Button(onClick = go, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.EditNote, null)
                Spacer(Modifier.width(8.dp))
                Text(buttonLabel)
            }
        }

        if (!pillar) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FramedCover(m, Modifier.size(width = 96.dp, height = 128.dp), store = store)
                    Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        label(); title(); chapterRow()
                        if (metaLine.isNotEmpty()) MetaText(metaLine, maxLines = 2)
                    }
                }
                quote()
                button()
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val inner = maxHeight
                // 표지 높이: 넉넉하면 240, 모자라면 줄이고 120보다 작아지면 뺀다(글 · 인용 · 단추 몫 ≈ 330dp).
                val coverH = (inner - 330.dp).coerceAtMost(240.dp)
                val coverW = minOf(coverH * 0.75f, maxWidth - 36.dp)
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = inner)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        label()
                        if (coverH >= 120.dp) FramedCover(
                            m,
                            Modifier.align(Alignment.CenterHorizontally).size(width = coverW, height = coverW / 0.75f),
                            store = store,
                        )
                        title(); chapterRow()
                        if (metaLine.isNotEmpty()) MetaText(metaLine, maxLines = 2)
                    }
                    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        quote()
                        button()
                    }
                }
            }
        }
    }
}

/** 마지막 블록 한 줄 인용: 왼쪽 2dp 금 선. 대사면 화자 이름(굵은 고딕) + 대사(세리프). */
@Composable
private fun LastLine(block: Block, names: Map<String, String>, maxLines: Int) {
    val rule = Cv.colors.markLine
    val who = if (block.type == BlockType.Dialogue) block.speaker?.let { names[it] }?.takeIf { it.isNotBlank() } else null
    val text = block.text.replace('\n', ' ').trim()
    Text(
        buildAnnotatedString {
            if (who != null) {
                withStyle(SpanStyle(fontFamily = SansFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)) { append(who) }
                append("  ")
            }
            append(text)
        },
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = SerifFamily, fontSize = 14.sp, lineHeight = 23.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(rule, size = Size(2.dp.toPx(), size.height)) }
            .padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
    )
}

/** 진행 중인 프로젝트가 없을 때 기둥 자리(펼친 화면). */
@Composable
internal fun EmptyHero(modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val copy = LocalAppCopy.current
    val newLabel = "「새 ${copy.project}」".ro()
    Box(modifier.border(1.dp, Cv.colors.hairline, shape).padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(copy.say("이어 쓸 ${copy.project.iGa()} 없어요", "이어 쓸 ${copy.project.iGa()} 없군."), style = MaterialTheme.typography.titleMedium)
            Text(copy.say("$newLabel 시작하거나 「${copy.archive}」에서 되돌려요.", "$newLabel 시작하거나 「${copy.archive}」에서 다시 꺼내 보자."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ─────────────────────────── 새 프로젝트 단추 ───────────────────────────
/** 먹 채움 + 종이 글자의 떠 있는 단추. core의 CvFab은 흰 면이라 서재의 주 동작용으로 여기서 만든다. */
@Composable
internal fun InkFab(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        containerColor = cs.primary,
        contentColor = cs.onPrimary,
        icon = { Icon(Icons.Outlined.Add, null) },
        text = { Text(label) },
    )
}
