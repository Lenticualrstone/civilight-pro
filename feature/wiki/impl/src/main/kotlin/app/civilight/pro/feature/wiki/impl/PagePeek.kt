package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.Backlinks
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PropRow
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageFace
import app.civilight.pro.core.ui.PageMark
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.affiliationAllowed
import app.civilight.pro.core.ui.affiliationLabel
import app.civilight.pro.core.ui.chapterLabel
import app.civilight.pro.core.ui.displayText
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberTones
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.wiki.api.PageKey

/** 사이드 보기에 간추려 보일 수. 나머지는 「N개 더」로 크게 연다. */
private const val PeekProps = 3
private const val PeekRows = 6

/**
 * 사이드 보기의 속: 원고를 떠나지 않고 읽는 페이지. 속성은 셋까지, 본문은 전부. 고치지는 않는다.
 * 링크와 관계를 누르면 이 자리에서 그 페이지로 갈아탄다. 스크롤 · 닫기는 껍데기가 맡고, 이름을 누르면 전체 페이지가 열린다.
 */
@Composable
fun PagePeek(key: PageKey) {
    val store = rememberProjectStore(key.projectId)
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val copy = LocalAppCopy.current
    val pages by store.pages.collectAsState()
    val meta by store.meta.collectAsState()
    val loaded by store.loaded.collectAsState()
    val byId = remember(pages) { pages.associateBy { it.id } }
    val page = byId[key.pageId]
    if (page == null) {
        if (loaded) Text("삭제된 페이지", Modifier.padding(vertical = 16.dp), style = Cv.type.note, color = Cv.colors.sub)
        return
    }
    val tones = rememberTones(store)
    // 다른 페이지로 갈아타는 순간 앞 페이지의 백링크가 비치지 않게 페이지마다 따로 둔다.
    val links by key(key.pageId) { produceState<Backlinks?>(null, pages) { value = runCatching { store.backlinks(key.pageId) }.getOrNull() ?: value } }
    val open: (String) -> Unit = { shell.peek(PageKey(key.projectId, it)) }
    val full = { nav.go(key) }

    val props = remember(page, byId) { peekProps(page, byId, copy.time) }
    val blocks = remember(page) { peekBlocks(page) }
    val intro = page.subtitle.takeIf { it.isNotBlank() && blocks.isEmpty() }
    val relations = remember(page, pages) { peekRelations(page, pages, byId) }

    val medium = Cv.frame.medium
    val gap = if (Cv.frame.wide) 16.dp else 8.dp
    Column(Modifier.fillMaxWidth()) {
        PeekHead(page, meta?.categories?.firstOrNull { it.id == page.kind }?.name.orEmpty(), store, tones, !Cv.frame.wide, full)
        val about: @Composable ColumnScope.() -> Unit = {
            if (props.isNotEmpty()) Column(Modifier.padding(top = gap)) {
                props.take(PeekProps).forEachIndexed { i, f -> PropRow(f.label, line = i > 0) { LinkedText(f.text, byId, Cv.type.plain, 3, open) } }
            }
            if (blocks.isNotEmpty()) PeekBody(page, blocks, store, pages, tones, open, Modifier.padding(top = if (props.isEmpty()) gap + 4.dp else gap))
            else if (intro != null) LinkedText(intro, byId, Cv.type.direction, 8, open, Modifier.padding(top = if (props.isEmpty()) gap + 4.dp else gap))
            else if (props.isEmpty() && relations.isEmpty()) Text("내용 없음", Modifier.padding(top = gap + 4.dp), style = Cv.type.note, color = Cv.colors.sub)
        }
        val around: @Composable ColumnScope.() -> Unit = {
            val top = if (Cv.frame.wide) 16.dp else 12.dp
            if (relations.isNotEmpty()) Section("관계", Modifier.padding(top = top))
            relations.take(PeekRows).forEachIndexed { i, r ->
                CvRow(r.page.title, onClick = { open(r.page.id) }, lead = { PageMark(r.page, store, tones, size = 32.dp) }, trail = r.label, line = i > 0)
            }
            More(relations.size, full)
            links?.let { PeekLinks(it, store, tones, Modifier.padding(top = top), open, full) }
        }
        // 600–839의 시트는 폭이 남는다: 왼쪽에 속성과 본문, 오른쪽에 관계와 백링크.
        if (medium && (relations.isNotEmpty() || links?.let { it.pages.isNotEmpty() || it.chapters.isNotEmpty() } == true))
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(32.dp)) { Column(Modifier.weight(1f), content = about); Column(Modifier.weight(1f), content = around) }
        else { about(); around() }
    }
}

/** 본문 전체. 페이지와 같은 블록을 작은 글로 그린다. 링크는 이 자리에서 갈아타고, 가린 글은 눌러야 보인다. */
@Composable
private fun PeekBody(page: WikiPage, blocks: List<PageBlock>, store: ProjectStore, pages: List<WikiPage>, tones: Tones, onOpen: (String) -> Unit, modifier: Modifier) {
    val nav = LocalNavigator.current
    val uri = LocalUriHandler.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val ctx = rememberRichCtx(pages, emptyMap())
    var large by remember { mutableStateOf<String?>(null) }
    var color by remember { mutableStateOf<String?>(null) }
    val go by rememberUpdatedState(onOpen)
    // 읽기만 하므로 초안은 저장소에 아무것도 적지 않는다.
    val env = remember(store, page.id) {
        val ed = EditorState()
        BlockEnv(store, PageDraft(page, scope) { false }, ed, note = false, small = true).apply {
            onSpot = { field, s -> when (s) { is Spot.Page -> go(s.id); is Spot.Spoiler -> ed.reveal(field, s.no); is Spot.Note -> Unit } }
            onEnlarge = { large = it }
            onColor = { color = it }
            onUrl = { if (runCatching { uri.openUri(it) }.isFailure) notice.show("링크를 열지 못함 · 주소 확인") }
            onGraph = { nav.switchTo(NodesKey(store.projectId, focusPageId = page.id)) }
        }
    }
    SideEffect { if (env.draft.page != page) env.draft.adopt(page) }
    Column(modifier.fillMaxWidth()) {
        blocks.forEachIndexed { i, b ->
            key(b.id) {
                val section = b.shownType == PageBlock.Section
                Box(Modifier.padding(top = blockGap(blocks.getOrNull(i - 1), b, note = false, wide = false)).then(if (section && i > 0) Modifier.lineAbove(Cv.colors.edge).padding(top = 8.dp) else Modifier).fillMaxWidth()) {
                    BlockBody(b, env, ctx, edit = false, hint = null, first = i == 0, tones)
                }
            }
        }
    }
    ColorValueSheet(blocks.firstOrNull { it.id == color }) { color = null }
    ImageViewer(large, store) { large = null }
}

/** 사이드 보기에 보일 블록: 빈 글 블록은 빼고, 각주의 번호는 뺀다(각주는 전체 페이지에서). */
internal fun peekBlocks(p: WikiPage): List<PageBlock> = p.blocks.filterNot { it.isBare }.map { b ->
    b.copy(text = withoutNotes(b.text), title = b.title?.let(::withoutNotes), source = b.source?.let(::withoutNotes))
}

private fun withoutNotes(raw: String): String {
    val notes = WikiText.parse(raw).filterIsInstance<WikiText.Seg.Note>()
    return if (notes.isEmpty()) raw else buildString {
        var at = 0
        for (n in notes) { append(raw, at, n.srcStart); at = n.srcEnd }
        append(raw, at, raw.length)
    }
}

/** 얼굴 48 · 이름 · 종류. 누르면 전체 페이지. */
@Composable
private fun PeekHead(page: WikiPage, kind: String, store: ProjectStore, tones: Tones, button: Boolean, onFull: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Row(
        Modifier.weight(1f).bleed(12.dp).fillMaxWidth().tap(RowShape, onFull, label = "전체 페이지 보기").padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (page.kind == Category.Character || page.portrait != null) PageFace(page, store, tones, size = 48.dp)
        Column(Modifier.weight(1f)) {
            Text(page.title, Modifier.semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(kind, page.time?.displayText()).filter { it.isNotEmpty() }.joinToString(" · "), style = Cv.type.caption, color = Cv.colors.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (button) IconBtn(Ic.Full, "전체 페이지 보기", onFull, Modifier.bleed(0.dp, 14.dp))
}

/** 백링크: 나온 장(대사 · 언급의 수)과 이 페이지를 적어 둔 페이지. 장을 누르면 처음 나온 자리로. */
@Composable
private fun PeekLinks(b: Backlinks, store: ProjectStore, tones: Tones, modifier: Modifier, onOpen: (String) -> Unit, onFull: () -> Unit) {
    val nav = LocalNavigator.current
    val total = b.chapters.size + b.pages.size
    if (total == 0) return
    Section("백링크", modifier)
    b.chapters.take(PeekRows).forEachIndexed { i, x ->
        CvRow(
            chapterLabel(x.index, x.chapter.title), onClick = { nav.go(ChapterKey(store.projectId, x.chapter.id, x.firstBlockId)) }, lead = { RowIcon(Ic.Pen) },
            trail = listOfNotNull("대사 ${x.dialogue}".takeIf { x.dialogue > 0 }, "언급 ${x.mentions}".takeIf { x.mentions > 0 }).joinToString(" · "), line = i > 0,
        )
    }
    b.pages.take((PeekRows - b.chapters.size).coerceAtLeast(0)).forEachIndexed { i, x ->
        CvRow(x.page.title, onClick = { onOpen(x.page.id) }, lead = { PageMark(x.page, store, tones, size = 32.dp) }, trail = x.where, line = i > 0 || b.chapters.isNotEmpty())
    }
    More(total, onFull)
}

@Composable
private fun More(count: Int, onFull: () -> Unit) {
    if (count > PeekRows) CvRow("${count - PeekRows}개 더", onClick = onFull, line = true, minHeight = 48.dp, color = Cv.colors.sub)
}

/** 속성 한 줄의 글. 페이지를 가리키면 본문과 같은 링크 글로 바꿔 둔다. */
internal class PeekProp(val label: String, val text: String)

/** 속성의 차례는 시안대로: 때 → 첫 속성 → 소속 → 나머지. 빈 것은 뺀다. */
internal fun peekProps(p: WikiPage, byId: Map<String, WikiPage>, time: String): List<PeekProp> {
    val own = p.infobox.filter { it.value.isNotBlank() }.map { f -> PeekProp(f.label, f.link?.takeIf { it in byId }?.let { WikiText.linkToken(it, f.value) } ?: f.value) }
    val belongs = p.affiliation?.takeIf { it in byId && affiliationAllowed(p.kind) }?.let { PeekProp(affiliationLabel(p.kind).removeSuffix(" (선택)"), WikiText.linkToken(it)) }
    val at = p.time?.displayText()?.let { PeekProp(time, it) }
    return listOfNotNull(at) + own.take(1) + listOfNotNull(belongs) + own.drop(1)
}

internal class PeekRelation(val page: WikiPage, val label: String)

/** 이 페이지가 적은 관계 먼저, 그다음 상대만 이쪽을 적어 둔 관계. 한 페이지는 한 번만. */
internal fun peekRelations(p: WikiPage, pages: List<WikiPage>, byId: Map<String, WikiPage>): List<PeekRelation> {
    val mine = p.relations.mapNotNull { r -> byId[r.to]?.let { PeekRelation(it, r.label) } }
    val theirs = incomingRelations(p.id, pages).filterNot { it.from.archived }.map { PeekRelation(it.from, it.label) }
    return (mine + theirs).distinctBy { it.page.id }
}

/** 링크가 살아 있는 짧은 글. 각주 번호는 빼고, 스포일러는 누를 때까지 가린다. */
@Composable
private fun LinkedText(raw: String, byId: Map<String, WikiPage>, style: TextStyle, maxLines: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Cv.colors
    var shown by remember(raw) { mutableStateOf(false) }
    val text = remember(raw, byId, c, shown) { linked(raw, byId, SpanStyle(c.link, textDecoration = TextDecoration.Underline), SpanStyle(c.on, background = c.on), shown, onOpen) { shown = true } }
    Text(text, modifier, style = style, color = c.on, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

private fun linked(raw: String, byId: Map<String, WikiPage>, link: SpanStyle, cover: SpanStyle, shown: Boolean, onOpen: (String) -> Unit, onShow: () -> Unit): AnnotatedString = buildAnnotatedString {
    for (s in WikiText.parse(raw)) {
        val marks = when (s) { is WikiText.Seg.Plain -> s.marks; is WikiText.Seg.Link -> s.marks; else -> continue }
        val target = (s as? WikiText.Seg.Link)?.let { l -> when (val r = l.ref) { is WikiText.Ref.ById -> byId[r.id]; is WikiText.Ref.ByTitle -> WikiText.resolveTitle(r.title, byId.values.toList()) } }
        val words = when (s) {
            is WikiText.Seg.Plain -> s.text
            is WikiText.Seg.Link -> s.label ?: target?.title ?: (s.ref as? WikiText.Ref.ByTitle)?.title ?: "(삭제된 페이지)"
            else -> continue
        }
        val look = SpanStyle().withMarks(marks)
        when {
            WikiText.Mark.Spoiler in marks && !shown -> withLink(LinkAnnotation.Clickable("spoiler", TextLinkStyles(cover)) { onShow() }) { append(words) }
            target != null -> withLink(LinkAnnotation.Clickable("page:${target.id}", TextLinkStyles(look.merge(link))) { onOpen(target.id) }) { append(words) }
            else -> withStyle(look) { append(words) }
        }
    }
}
