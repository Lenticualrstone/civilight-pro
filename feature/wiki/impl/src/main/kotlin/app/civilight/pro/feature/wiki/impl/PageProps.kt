package app.civilight.pro.feature.wiki.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.lineAbove
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.format.WikiText.Seg
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.PageFace
import app.civilight.pro.core.ui.RichClipboard
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.affiliationAllowed
import app.civilight.pro.core.ui.affiliationLabel
import app.civilight.pro.core.ui.belongOptions
import app.civilight.pro.core.ui.displayText
import app.civilight.pro.core.ui.shared
import app.civilight.pro.core.ui.sharedText

internal val WikiPage.isEvent get() = kind == Category.Event

// ── 제목 ──

/** 얼굴 · 이름 · 종류. 이름은 그 자리에서 고친다. 얼굴은 인물이거나 프로필을 정한 페이지에만. */
@Composable
internal fun PageHead(p: WikiPage, kind: String, env: BlockEnv, ctx: RichCtx, tones: Tones, edit: Boolean, onFace: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    if (p.kind == Category.Character || p.portrait != null) Box(
        if (edit) Modifier.tap(CircleShape, onFace, label = "프로필 변경", onInk = true).semantics { contentDescription = "프로필" } else Modifier,
    ) { PageFace(p, env.store, tones, Modifier.shared("face-${p.id}"), 48.dp) }
    val acts = remember(env) { TitleActs(env, onDone) }
    Column(Modifier.weight(1f)) {
        Box(Modifier.semantics { heading() }) {
            RichClipboard(null, { null }, plain = true) { RichField(TitleField, p.title, "이름", ctx, env.ed, env.draft.rewound, if (edit) acts else null, Cv.type.title, { _, _ -> }, Modifier.sharedText("name-${p.id}", Cv.type.title, Cv.type.item).fillMaxWidth(), hint = "이름", keepHint = true) }
        }
        Text(listOfNotNull(kind, p.time?.displayText()?.takeIf { p.isEvent }).joinToString(" · "), style = Cv.type.caption, color = Cv.colors.sub)
    }
}

internal const val TitleField = "@title"

private class TitleActs(val env: BlockEnv, val next: () -> Unit) : FieldActs {
    override fun write(text: String) = env.draft.edit(TitleField) { it.copy(title = text) }
    override val done: () -> Unit = { next() }
}

// ── 속성 ──

/** 속성의 값을 본문과 같은 글로: 페이지를 가리키면 링크, 아니면 적은 그대로. */
internal fun InfoField.raw(): String = link?.let { WikiText.linkToken(it) } ?: value

/** [raw]를 저장할 모습으로. 페이지 하나만 가리키면 `link`에 적는다. 제목과 다른 이름표가 붙은 링크는 그 글을 잃지 않게 원문 그대로 둔다(백링크는 둘 다 센다). */
internal fun InfoField.withRaw(raw: String, title: (String) -> String?): InfoField {
    val only = WikiText.parse(raw.trim()).singleOrNull() as? Seg.Link
    val id = (only?.ref as? WikiText.Ref.ById)?.id
    return if (id != null && only.marks.isEmpty() && (only.label == null || only.label == title(id))) copy(value = title(id) ?: value, link = id) else copy(value = raw, link = null)
}

/** 값이 링크만으로 이루어졌으면 그 페이지들(쉼표로 이은 것). 아니면 null. */
internal fun linksOnly(raw: String): List<String>? {
    val segs = WikiText.parse(raw)
    if (segs.none { it is Seg.Link }) return null
    return segs.mapNotNull { s -> when (s) { is Seg.Link -> (s.ref as? WikiText.Ref.ById)?.id ?: return null; is Seg.Plain -> if (s.text.all { it == ',' || it.isWhitespace() }) null else return null; else -> return null } }
}

/** 속성 줄이 할 수 있는 일. */
internal class PropActs(val edit: (Int) -> Unit, val time: () -> Unit, val tags: () -> Unit, val add: () -> Unit)

/**
 * 속성 목록. 때(사건) → 첫 속성 → 소속 → 나머지 → 태그. 이름을 누르면 편집 시트, 값을 누르면 바로 입력(링크면 사이드 보기).
 * [fresh] = 새 페이지: 자주 쓰는 빈 속성을 미리 보인다. 적기 전에는 저장하지 않는다.
 */
@Composable
internal fun PageProps(p: WikiPage, pages: List<WikiPage>, env: BlockEnv, ctx: RichCtx, edit: Boolean, fresh: Boolean, acts: PropActs, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    val copy = LocalAppCopy.current
    val focus = LocalFocusManager.current
    var n = 0
    @Composable fun row(name: String, onName: (() -> Unit)?, value: @Composable () -> Unit) = Prop(name, n++ > 0, onName, value)

    if (p.isEvent) row(copy.time, acts.time.takeIf { edit }) {
        PlainValue(p.time?.displayText(), copy.time, acts.time.takeIf { edit })
    }
    // 새 페이지의 빈 첫 속성. 처음 적는 순간 진짜 속성이 되지만 같은 칸이 남아 커서와 키보드가 이어진다.
    val blank = if (fresh && edit && p.infobox.isEmpty()) freshLabel(p.kind) else null
    // 잠가도 빈 속성의 줄은 그대로 둔다: 잠금은 추가 버튼만 숨기고 자리를 옮기지 않는다.
    val shown = if (blank != null) listOf(0) else p.infobox.indices.toList()
    val total = p.infobox.size
    val label by rememberUpdatedState(blank)
    @Composable fun field(i: Int) {
        val f = p.infobox.getOrNull(i) ?: InfoField(blank.orEmpty(), "")
        row(f.label.ifBlank { "이름 없음" }, if (edit && blank == null) ({ acts.edit(i) }) else null) {
            val write = remember(env, i, total) { ValueActs(env, i, { label }, { ctx.names[it] }) { focus.clearFocus() } }
            RichField("@prop:$i", f.raw(), f.label, ctx, env.ed, env.draft.rewound, if (edit) write else null, Cv.type.plain, env.onSpot, Modifier.fillMaxWidth(), hint = "비어 있음", keepHint = true, pad = 8.dp)
        }
    }
    shown.take(1).forEach { field(it) }
    val belongs = p.affiliation?.takeIf { it in ctx.names }
    if (affiliationAllowed(p.kind)) {
        val options = remember(pages, p.kind, p.id) { belongOptions(pages, p.kind, p.id) }
        // 하위 사건을 둔 사건은 다른 사건에 속할 수 없다: 고를 것이 없으면 줄도 없다.
        if (belongs != null || !p.isEvent || options.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            val name = if (p.isEvent) copy.parentEvent else affiliationLabel(p.kind).removeSuffix(" (선택)")
            row(name, if (edit) ({ open = true }) else null) {
                Box {
                    if (belongs != null) LinkValue(ctx.names[belongs].orEmpty()) { env.onSpot(TitleField, Spot.Page(0..0, belongs)) }
                    else PlainValue(null, name, if (edit) ({ open = true }) else null)
                    CvMenu(
                        open, { open = false },
                        listOf(MenuItem("고르지 않음", checked = belongs == null) { env.draft.edit { it.copy(affiliation = null) } }) +
                            options.map { o -> MenuItem(o.label, checked = o.id == belongs) { env.draft.edit { it.copy(affiliation = o.id) } } } +
                            if (options.isEmpty()) listOf(MenuItem("고를 페이지 없음", enabled = false) {}) else emptyList(),
                        title = name, width = 320.dp,
                    )
                }
            }
        }
    }
    shown.drop(1).forEach { field(it) }
    if (p.tags.isNotEmpty()) row("태그", acts.tags.takeIf { edit }) { PlainValue(p.tags.joinToString(", "), "태그", acts.tags.takeIf { edit }) }
    // 잠그면 버튼 하나의 높이만큼 아래가 이어서 올라온다.
    AnimatedVisibility(
        edit, enter = expandVertically(CvMotion.normal<IntSize>().orSnap(), Alignment.Top) + fadeIn(CvMotion.appear<Float>().orSnap()),
        exit = shrinkVertically(CvMotion.normal<IntSize>().orSnap(), Alignment.Top) + fadeOut(CvMotion.vanish<Float>().orSnap()),
    ) { QuietButton("속성 추가", acts.add, icon = Ic.Plus, edge = EdgeAlign.Start) }
}

private fun freshLabel(kind: String): String? = if (kind == Category.Character) "역할" else null

private class ValueActs(val env: BlockEnv, val i: Int, val blank: () -> String?, val title: (String) -> String?, override val done: () -> Unit) : FieldActs {
    override fun write(text: String) = env.draft.edit("@prop:$i") { p ->
        val list = p.infobox.ifEmpty { listOf(InfoField(blank() ?: return@edit p, "")) }
        p.copy(infobox = list.mapIndexed { k, f -> if (k == i) f.withRaw(text, title) else f })
    }
}

/** 속성 한 줄: 이름 폭은 글자의 4.8배, 높이 40. 줄 사이는 옅은 선. */
@Composable
private fun ColumnScope.Prop(name: String, line: Boolean, onName: (() -> Unit)?, value: @Composable () -> Unit) {
    val c = Cv.colors
    val label = with(LocalDensity.current) { (15.sp * 4.8f).toDp() }
    Row(
        Modifier.fillMaxWidth().then(if (line) Modifier.lineAbove(c.line) else Modifier).heightIn(min = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            name, Modifier.widthIn(min = label, max = label).then(if (onName != null) Modifier.tap(RoundedCornerShape(8.dp), onName, label = "$name 편집") else Modifier).padding(vertical = 8.dp),
            style = Cv.type.plain, color = c.sub,
        )
        Box(Modifier.weight(1f)) { value() }
    }
}

@Composable
private fun PlainValue(text: String?, name: String, onClick: (() -> Unit)?) = Text(
    text ?: "비어 있음", Modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(RoundedCornerShape(8.dp), onClick, label = "$name 편집") else Modifier).padding(vertical = 8.dp), style = Cv.type.plain, color = if (text == null) Cv.colors.sub else Cv.colors.on,
)

@Composable
private fun LinkValue(text: String, onClick: () -> Unit) = Text(
    text, Modifier.tap(RoundedCornerShape(8.dp), onClick, label = "페이지 보기").padding(vertical = 8.dp), style = Cv.type.plain.copy(textDecoration = TextDecoration.Underline), color = Cv.colors.link, maxLines = 3, overflow = TextOverflow.Ellipsis,
)
