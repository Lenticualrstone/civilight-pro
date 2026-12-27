package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.KeyboardType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.ImageCropDialog
import app.civilight.pro.core.ui.Lingering
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.Tones

/** 페이지와 메모가 함께 쓰는 시트: 블록 추가 · 링크 · 이미지 · 색. */
@Composable
internal fun EditorSheets(desk: PageDesk, p: WikiPage, pages: List<WikiPage>, categories: List<Category>, ctx: RichCtx, tones: Tones, edit: Boolean, calls: EditorCalls) {
    BlockAddSheet(desk.adding != null, desk.note, { desk.adding = null }, desk::add)
    val pick = desk.pick
    val last = remember { arrayOf(pick) }
    if (pick != null) last[0] = pick
    PagePickSheet(
        pick != null, last[0]?.title.orEmpty(), pages, categories, p.id, desk.store, tones, desk::closePick, if (desk.note) null else calls::fresh,
        empty = if (desk.note) "다른 메모 없음" else "아직 페이지 없음", onPick = desk::picked, seek = last[0]?.seat != null,
    )
    val line = desk.line
    val shown = remember { arrayOf(line) }
    if (line != null) shown[0] = line
    shown[0].let { x -> LineSheet(line?.now, x?.title.orEmpty(), x?.name.orEmpty(), x?.hint.orEmpty(), { desk.line = null }, if (x?.url == true) KeyboardType.Uri else KeyboardType.Text) { v -> x?.save?.invoke(v) } }
    Lingering(desk.image) { ask, open -> ImageCropDialog(desk.store, ask.recrop, onDismiss = { desk.image = null }, onSaved = { path -> desk.image = null; desk.imageDone(ask, path) }, open = open) }
    ColorHost(desk.color, p, ctx.names, desk.store, { c -> desk.env.preview = desk.color?.takeIf { !it.fresh }?.let { k -> c?.let { k.id to it } } }, { desk.color = null }) { c -> desk.color?.let { desk.color = null; desk.colorDone(it, c) } }
    ColorValueSheet(p.blocks.firstOrNull { it.id == desk.colorShown }) { desk.colorShown = null }
    ImageViewer(desk.enlarge, desk.store) { desk.enlarge = null }
    desk.env.onColor = { id -> if (edit) desk.color = ColorPick(id, p.blocks.firstOrNull { it.id == id }?.color, false) else desk.colorShown = id }
}

/** 페이지에만 있는 시트: 속성 · 관계 · 종류 · 프로필. */
@Composable
internal fun PageSheets(desk: PageDesk, p: WikiPage, pages: List<WikiPage>, categories: List<Category>, ctx: RichCtx, tones: Tones, edit: Boolean, calls: EditorCalls, ties: List<Tie>) {
    EditorSheets(desk, p, pages, categories, ctx, tones, edit, calls)
    val copy = LocalAppCopy.current
    val byId = remember(pages) { pages.associateBy { it.id } }
    PropEditSheet(
        desk.propEdit, p, byId, categories, ctx, desk.draft, { desk.propEdit = null }, desk::moveProp,
        onPick = { replace -> desk.pick = PagePick("페이지 링크", prop = desk.propEdit, replace = replace) }, onDelete = desk::deleteProp,
    )
    PropAddSheet(desk.propAdd, p, pages, { desk.propAdd = false }, desk::addProp)
    // 해가 바뀌었으면 옛 해에서 정한 순서는 뜻이 없다. 남겨 두면 새 해의 사건들 사이에 엉뚱하게 끼어든다.
    val was = remember(desk.time) { p.time?.year }
    TimeSheet(desk.time, copy.time, p.time, { desk.time = false; if (desk.page?.let { it.order != null && it.time?.year != was } == true) desk.draft.flag { it.copy(order = null) } }) { typing, t -> desk.draft.edit(if (typing) "@time" else null) { it.copy(time = t.takeIf { x -> x != EventTime() } ?: EventTime()) } }
    val names = remember(pages) { tieNames(pages) }
    TieSheet(
        desk.tie, p, names, { desk.tie = null }, if (desk.tie?.old == null) ({ desk.tie = null; desk.pick = PagePick("관계 추가", tie = true) }) else null,
        { desk.tie = null; calls.open(it) }, desk::cutTie,
    ) { other, label, way -> desk.tie?.let { desk.saveTie(TieEdit(other, it.old), label, way) } }
    PageTypeSheet(desk.type, p.kind, categories, { desk.type = false }) { kind -> desk.type = false; desk.draft.edit { retyped(it, kind) } }
    PortraitEditorSheet(
        p.portrait, p.title, desk.store, PortraitUse.Profile, { desk.portrait = false }, { v ->
            p.portrait?.image?.takeIf { it != v?.image }?.let(desk.dropped::add)
            desk.draft.flag { it.copy(portrait = v) }
            desk.portrait = false
        },
        defaultIcon = categories.firstOrNull { it.id == p.kind }?.icon ?: CategoryIcon.Person, tone = tones.of(p.id), open = desk.portrait,
    )
}

/** 각주가 붙은 글의 순서: 메모에서도 같은 규칙. */
internal fun numbersOf(p: WikiPage): Map<String, Int> = noteNumbers(p.blocks)

