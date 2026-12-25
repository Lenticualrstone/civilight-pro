package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.ColorChipGroup
import app.civilight.pro.core.ui.ColorPickerDefaults
import app.civilight.pro.core.ui.ColorPickerSheet
import app.civilight.pro.core.ui.EyedropperScreen
import app.civilight.pro.core.ui.Lingering
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.affiliationAllowed
import app.civilight.pro.core.ui.decodePhoto
import app.civilight.pro.core.ui.rememberColorPickerState
import app.civilight.pro.core.ui.rememberPhotoPicker
import app.civilight.pro.core.ui.rememberProjectImage
import app.civilight.pro.core.ui.ro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 블록 추가에 놓이는 차례. 메모에는 관계도가 없다. */
internal fun addable(note: Boolean): List<String> = listOf(
    PageBlock.Paragraph, PageBlock.Section, PageBlock.Subsection, PageBlock.Quote, PageBlock.Callout, PageBlock.Image, PageBlock.Node, PageBlock.Swatch,
).filter { !note || it != PageBlock.Node }

@Composable
internal fun BlockAddSheet(open: Boolean, note: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) = CvSheet(open, onDismiss, "블록 추가") {
    val c = Cv.colors
    val copy = LocalAppCopy.current
    val big = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth / 4 < 76.dp * big.coerceAtLeast(1f)) (if (maxWidth / 3 < 76.dp * big) 2 else 3) else 4
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            addable(note).chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t ->
                        Column(
                            Modifier.weight(1f).heightIn(min = 80.dp).background(c.fill, RowShape).tap(RowShape, { onPick(t) }).padding(horizontal = 4.dp, vertical = 8.dp),
                            Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                        ) {
                            Icon(blockIcon(t), null, Modifier.size(iconSize(22.dp)), tint = c.on)
                            Text(blockName(t, copy), style = Cv.type.caption, color = c.on, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 글 블록끼리의 전환. 글은 그대로 두고 종류만 바꾼다. */
internal fun turnItems(b: PageBlock, copy: AppCopy, onTurn: (String) -> Unit): List<MenuItem> =
    listOf(PageBlock.Paragraph, PageBlock.Section, PageBlock.Subsection, PageBlock.Quote, PageBlock.Callout).map { t -> MenuItem(blockName(t, copy), blockIcon(t), checked = b.shownType == t) { if (b.shownType != t) onTurn(t) } }

/** 종류를 바꾼 블록. 서식은 그대로, 콜아웃을 벗어나면 이름과 종류를 뺀다(이름은 잃지 않게 글 앞에 붙인다). */
internal fun turned(b: PageBlock, type: String): PageBlock {
    var text = b.text
    if (b.shownType == PageBlock.Callout && !b.title.isNullOrBlank()) text = listOf(b.title.orEmpty(), text).filter { it.isNotEmpty() }.joinToString("\n")
    if (b.shownType == PageBlock.Quote && !b.source.isNullOrBlank()) text = listOf(text, b.source.orEmpty()).filter { it.isNotEmpty() }.joinToString("\n")
    return b.copy(type = type, text = text, kind = if (type == PageBlock.Callout) PageBlock.Memo else null, title = null, source = null, folded = false)
}

/** 페이지 종류 변경. */
@Composable
internal fun PageTypeSheet(open: Boolean, now: String, categories: List<Category>, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val opening = openings(open)
    val was = remember(opening) { now }
    var pick by remember(opening) { mutableStateOf(now) }
    val name = categories.firstOrNull { it.id == pick }?.name.orEmpty()
    CvSheet(open, onDismiss, "페이지 종류 변경", footer = { PrimaryButton(if (pick == was) "변경" else "${name.ro()} 변경", { onDone(pick) }, Modifier.fillMaxWidth(), enabled = pick != was) }) {
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
            categories.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k -> CvChip(k.name, k.id == pick, { pick = k.id }, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text("본문, 속성, 관계, 링크는 그대로 · 원고의 화자로 쓴 대사도 유지", Modifier.padding(top = 12.dp), style = Cv.type.direction, color = Cv.colors.sub)
    }
}

/** 종류를 바꾼 페이지. 소속의 뜻이 달라지면 비우고, 때와 순서는 사건에만 남는다. */
internal fun retyped(p: WikiPage, kind: String): WikiPage {
    val event = kind == Category.Event
    val was = p.kind == Category.Event
    return p.copy(
        kind = kind,
        affiliation = if (event != was || !affiliationAllowed(kind)) null else p.affiliation,
        time = if (event) p.time ?: EventTime() else null,
        order = if (event) p.order else null,
        accent = p.accent?.takeIf { kind in Category.AccentKinds },
    )
}

/** 색을 고르는 중인 색상 블록. [fresh] = 막 넣은 것(그만두면 넣지 않은 것으로). */
internal class ColorPick(val id: String, val first: Long?, val fresh: Boolean)

/** 색상 블록의 색 고르기: 색 고르기 시트와 「사진」(이 페이지의 그림 · 기기 사진)에서 뽑기. */
@Composable
internal fun ColorHost(now: ColorPick?, p: WikiPage, names: Map<String, String>, store: ProjectStore, onPreview: (Long?) -> Unit, onCancel: () -> Unit, onDone: (Long) -> Unit) {
    val last = remember { arrayOf(now) }
    if (now != null) last[0] = now
    val ask = last[0] ?: return
    key(ask) { Colors(ask, now != null, p, names, store, onPreview, onCancel, onDone) }
}

@Composable
private fun Colors(now: ColorPick, open: Boolean, p: WikiPage, names: Map<String, String>, store: ProjectStore, onPreview: (Long?) -> Unit, onCancel: () -> Unit, onDone: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    val notice = LocalNotice.current
    val state = rememberColorPickerState(now.first ?: ColorPickerDefaults.FirstColor)
    var choosing by remember(now) { mutableStateOf(false) }
    var path by remember(now) { mutableStateOf<String?>(null) }
    var photo by remember(now) { mutableStateOf<ImageBitmap?>(null) }
    val device = rememberPhotoPicker { bytes -> if (bytes != null) scope.launch { photo = withContext(Dispatchers.Default) { decodePhoto(bytes) }.also { if (it == null) notice.show("사진을 읽지 못함 · 다른 사진 선택") } } }
    val sources = remember(p.blocks, p.portrait) { (listOfNotNull(p.portrait?.image?.let { "프로필" to it }) + p.blocks.filter { it.shownType == PageBlock.Image }.mapNotNull { b -> b.image?.let { (WikiPlain(b.text, names::get).ifBlank { "이미지" }) to it } }).distinctBy { it.second } }
    val others = remember(p.blocks, now) { p.blocks.filter { it.shownType == PageBlock.Swatch && it.id != now.id && it.color != null }.distinctBy { it.color } }
    ColorPickerSheet(
        state, onCancel = { onPreview(null); onCancel() }, onDone = { onPreview(null); onDone(it) }, onChange = { if (open) onPreview(it) }, open = open,
        chipGroups = if (others.isEmpty()) emptyList() else listOf(ColorChipGroup("이 페이지의 색", others.mapNotNull { it.color }, others.map(::swatchName))),
        onPhoto = { if (sources.isEmpty()) device() else choosing = true },
    )
    CvSheet(choosing, { choosing = false }, "사진 선택") {
        sources.forEachIndexed { i, (name, at) -> CvRow(name, onClick = { choosing = false; path = at }, lead = { Thumb(store, at) }, line = i > 0) }
        CvRow("기기 사진", onClick = { choosing = false; device() }, lead = { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { RowIcon(Ic.Image) } }, line = true)
    }
    val img = rememberProjectImage(store, path).let { photo ?: it }
    Lingering(img) { shown, up -> EyedropperScreen(shown, onUse = { state.setColor(it); photo = null; path = null }, onCancel = { photo = null; path = null }, open = up) }
}

@Composable
private fun Thumb(store: ProjectStore, path: String) {
    val img = rememberProjectImage(store, path)
    Box(Modifier.size(40.dp).background(Cv.colors.fill, RoundedCornerShape(8.dp))) {
        if (img != null) Image(img, null, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
    }
}
