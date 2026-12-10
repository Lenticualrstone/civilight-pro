package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.CvDropdownMenu
import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.ColorChipGroup
import app.civilight.pro.core.ui.ColorPickerDefaults
import app.civilight.pro.core.ui.ColorPickerSheet
import app.civilight.pro.core.ui.ColorPickerState
import app.civilight.pro.core.ui.ColorSwatchChip
import app.civilight.pro.core.ui.EyedropperImages
import app.civilight.pro.core.ui.EyedropperScreen
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.rememberProjectImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.civilight.pro.core.data.imageFile

/*
 * 색상 시안지 블록(시안 19 · research/wiki-color-swatch.md 6절 사용자 결정).
 * 라벨지 띠 하나 = 색 하나: 왼쪽 정사각 칩(보이기 40dp · 누르는 자리 48dp) + 색 이름 · 한 줄 메모. 헥스는 칩을 누를 때만 —
 * 풀린 문서 = 색 고르기 시트(공용 부품, 헥스 칸 · 「사진」 스포이트), 잠긴 문서 = 크게 보기 + 헥스 + 「헥스 복사」.
 * 이어진 시안지는 한 장처럼 붙고 사이는 절취선(점선).
 * 대표색(인물 · 국가 · 세력 문서, 위키만): 꾹 메뉴 「대표색으로 정하기」, 정한 시안지 이름 옆에 라일락 작은 표 「대표색」.
 */

/** 이 문서에서 시안지를 대표색으로 정할 수 있는지(메모 · 다른 분류는 없음). */
internal fun accentAllowed(page: WikiPage, note: Boolean): Boolean = !note && page.kind in Category.AccentKinds

/** 시안지 색 이름(화면 읽기 · 확인 대화상자). 비면 「이름 없는 색」. */
internal fun swatchName(b: PageBlock): String = b.title?.trim()?.takeIf { it.isNotEmpty() } ?: "이름 없는 색"

/** 헥스를 한 글자씩 읽게(「# 1 F 2 A 4 4」 대신 「헥스 1 F 2 A 4 4」). */
private fun spokenHex(hex: String): String = "헥스 " + hex.removePrefix("#").toList().joinToString(" ")

@Composable
internal fun SwatchBlock(
    b: PageBlock,
    c: BlockCtx,
    editable: Boolean,
    actions: BlockActions,
    joinTop: Boolean,
    joinBottom: Boolean,
    modifier: Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val color = c.swatchPreview?.takeIf { it.first == b.id }?.second ?: b.color
    val name = b.title.orEmpty()
    val marked = c.env.page.accent == b.id && accentAllowed(c.env.page, c.noteMode)
    var zoom by remember(b.id) { mutableStateOf(false) }
    val big = 12.dp
    val shape = RoundedCornerShape(
        topStart = if (joinTop) 0.dp else big, topEnd = if (joinTop) 0.dp else big,
        bottomStart = if (joinBottom) 0.dp else big, bottomEnd = if (joinBottom) 0.dp else big,
    )
    val line = Cv.colors.hairline
    val dash = cs.outlineVariant
    val paper = cs.surface
    val chipLabel = buildString {
        append(if (name.isBlank()) "이름 없는 색" else "$name 색")
        if (marked) append(", 대표색")
        if (color == null) append(", 색 없음")
    }
    val chipAction = if (editable) "색 변경" else "크게 보기"
    fun tapChip() {
        if (editable) c.onSwatchColor(b.id) else if (color != null) zoom = true
    }

    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(paper)
                .drawWithContent {
                    drawContent()
                    val w = 1.dp.toPx()
                    // 붙은 쪽 가장자리의 실선을 지우고, 위쪽이면 절취선(점선)을 긋는다.
                    if (joinTop) {
                        drawLine(paper, Offset(w, w / 2), Offset(size.width - w, w / 2), strokeWidth = w)
                        drawLine(dash, Offset(0f, w / 2), Offset(size.width, w / 2), strokeWidth = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                    }
                    if (joinBottom) drawLine(paper, Offset(w, size.height - w / 2), Offset(size.width - w, size.height - w / 2), strokeWidth = w)
                }
                // 테를 덧그림 안쪽에 둔다: 테가 먼저 그려지고 그 위에서 붙은 쪽 실선을 지운다.
                .border(1.dp, line, shape)
                .heightIn(min = 64.dp)
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── 칩: 누름 = 색 고르기(풀림) · 크게 보기(잠금), 꾹 = 블록 메뉴 ──
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .pointerInput(b.id, editable, color, actions) {
                        blockGestures(
                            onTap = { tapChip() },
                            onLong = actions.onLong, onDragStart = actions.onDragStart, onDrag = actions.onDrag, onRelease = actions.onRelease,
                        )
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = chipLabel
                        onClick(label = chipAction) { tapChip(); true }
                        onLongClick(label = "블록 메뉴") { actions.onLong(); true }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (color != null) ColorSwatchChip(color, 40.dp, corner = 8.dp)
                else Box(Modifier.size(40.dp).border(1.dp, cs.outline, RoundedCornerShape(8.dp)))
            }
            // ── 이름 · 메모 ──
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val nameStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (editable) BlockField(
                        field = "${b.id}:title", blockId = b.id, value = name,
                        onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(title = v.replace('\n', ' ').ifEmpty { null }) } },
                        ctx = c.rich, editor = c.editor, style = nameStyle, singleLine = true,
                        placeholder = "색 이름", onNext = { c.editor.focus(b.id, null) },
                        actions = actions, formatting = false,
                        modifier = Modifier.weight(1f, fill = !marked),
                    ) else Text(
                        name.ifBlank { "이름 없는 색" }, style = nameStyle,
                        color = if (name.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = !marked).blockPress(actions),
                    )
                    if (marked) AccentTag()
                }
                val memoStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurfaceVariant)
                if (editable) BlockField(
                    field = b.id, blockId = b.id, value = b.text,
                    onValue = { v -> c.env.draft.editBlock(b.id, typing = true) { it.copy(text = v.replace('\n', ' ')) } },
                    ctx = c.rich, editor = c.editor, style = memoStyle, singleLine = true,
                    placeholder = "메모 (선택)", onNext = { nextParagraph(b, c) },
                    actions = actions,
                    modifier = Modifier.fillMaxWidth(),
                ) else if (b.text.isNotBlank()) ReadText(b, b.text, c, memoStyle, actions, Modifier.fillMaxWidth())
            }
        }
        if (color != null) SwatchZoom(expanded = zoom, name = name, argb = color, onDismiss = { zoom = false })
    }
}

/** 정한 시안지 이름 옆 라일락 작은 표(라일락 = 보조 정보). */
@Composable
private fun AccentTag() {
    Text(
        "대표색",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
        color = Cv.colors.subtle,
        maxLines = 1,
        modifier = Modifier
            .padding(start = 6.dp)
            .background(Cv.colors.subtleContainer, RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/**
 * 잠긴 문서(보기)에서 칩을 누르면: 큰 칩 + 이름 + 헥스 + 「헥스 복사」. 헥스가 보이는 곳은 여기와 색 고르기 안뿐.
 * 화면 읽기: 헥스는 한 글자씩, 복사하면 「헥스를 복사했어요」를 알린다.
 */
@Composable
private fun SwatchZoom(expanded: Boolean, name: String, argb: Long, onDismiss: () -> Unit) {
    val copy = LocalAppCopy.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val hex = ColorValues.toHex(argb)
    var copied by remember(expanded) { mutableStateOf(false) }
    CvDropdownMenu(
        expanded = expanded, onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.widthIn(min = 220.dp).padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ColorSwatchChip(argb, 64.dp, corner = 12.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name.ifBlank { "이름 없는 색" }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp))
                    Text(
                        hex,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                        modifier = Modifier.semantics { contentDescription = spokenHex(hex) },
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    scope.launch { runCatching { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("헥스", hex))) } }
                    copied = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { if (copied) liveRegion = LiveRegionMode.Polite },
            ) {
                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (copied) copy.say("헥스를 복사했어요", "헥스를 복사했다") else "헥스 복사")
            }
        }
    }
}

// ─────────────────────────── 색 고르기 · 사진에서 고르기 ───────────────────────────

/** 시안지 색 고르기 요청: 연 때의 색을 한 번만 잡아 둔다(실시간 미리보기가 처음 색을 바꾸지 않게). */
internal data class SwatchPick(val blockId: String, val initial: Long, val isNew: Boolean)

/**
 * 시안지 색 고르기 시트 + 「사진」 → 어느 사진에서 → 스포이트.
 * 사진 출처: 이 문서의 프로필 그림(위키) · 이미지 블록 · 기기 사진(시스템 사진 선택기, 사진은 프로젝트에 넣지 않음).
 * 이 문서에 그림이 없으면 바로 기기 사진 선택기를 연다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwatchColorHost(
    pick: SwatchPick,
    page: WikiPage,
    store: ProjectStore,
    note: Boolean,
    onPreview: (Long?) -> Unit,
    onCancel: () -> Unit,
    onDone: (Long) -> Unit,
) {
    val copy = LocalAppCopy.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(pick) { ColorPickerState(pick.initial) }
    var choosing by remember(pick) { mutableStateOf(false) }
    var dropper by remember(pick) { mutableStateOf<ImageBitmap?>(null) }
    val device = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { dropper = withContext(Dispatchers.IO) { EyedropperImages.fromUri(context, uri) } }
    }
    fun openDevice() { device.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    fun openFile(path: String) {
        scope.launch { dropper = withContext(Dispatchers.IO) { store.imageFile(path)?.let(EyedropperImages::fromFile) } }
    }

    // 이 문서의 다른 시안지 색(같은 색은 한 번).
    val others = remember(page.blocks, pick.blockId) {
        page.blocks.filter { it.shownType == PageBlock.Swatch && it.id != pick.blockId && it.color != null }.distinctBy { it.color }
    }
    val sources = remember(page.blocks, page.portrait, note) {
        buildList {
            if (!note) page.portrait?.image?.let { add(PhotoSource("프로필", it, circle = true)) }
            var n = 0
            page.blocks.forEach { b -> if (b.shownType == PageBlock.Image) b.image?.let { n++; add(PhotoSource("이미지 블록 $n", it)) } }
        }
    }

    ColorPickerSheet(
        state = state,
        onCancel = { onPreview(null); onCancel() },
        onDone = { onPreview(null); onDone(it) },
        chipGroups = listOf(
            ColorChipGroup(
                (if (note) "이 ${copy.memo}의 색" else "이 문서의 색").let { if (others.isEmpty()) "$it · 아직 없음" else it },
                others.mapNotNull { it.color }, others.map { swatchName(it) },
            ),
        ),
        onPhoto = { if (sources.isEmpty()) openDevice() else choosing = true },
        onChange = { onPreview(it) },
    )

    if (choosing) PhotoSourceSheet(
        sources = sources, store = store,
        label = if (note) "이 ${copy.memo}의 그림" else "이 문서의 그림",
        onDismiss = { choosing = false },
        onPick = { choosing = false; openFile(it) },
        onDevice = { choosing = false; openDevice() },
    )

    dropper?.let { img ->
        EyedropperScreen(
            image = img,
            onUse = { c -> state.setColor(c); dropper = null },
            onCancel = { dropper = null },
        )
    }
}

internal data class PhotoSource(val label: String, val path: String, val circle: Boolean = false)

/** 「어느 사진에서 고를까요?」: 이 문서의 그림(썸네일) + 기기 사진. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoSourceSheet(
    sources: List<PhotoSource>,
    store: ProjectStore,
    label: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onDevice: () -> Unit,
) {
    val copy = LocalAppCopy.current
    val cs = MaterialTheme.colorScheme
    CvModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(copy.say("어느 사진에서 고를까요?", "어느 사진에서 고를까?"), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp))
            if (sources.isNotEmpty()) {
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = cs.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    sources.forEach { s ->
                        val img = rememberProjectImage(store, s.path)
                        Column(
                            Modifier
                                .width(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button, onClickLabel = "이 사진에서 고르기") { onPick(s.path) }
                                .semantics(mergeDescendants = true) { contentDescription = s.label },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val shape = if (s.circle) CircleShape else RoundedCornerShape(10.dp)
                            Box(
                                Modifier.size(if (s.circle) 78.dp else 104.dp, 78.dp).clip(shape).background(cs.surfaceContainer).border(1.dp, Cv.colors.hairline, shape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.size(if (s.circle) 78.dp else 104.dp, 78.dp))
                                else Icon(Icons.Outlined.Image, null, tint = cs.onSurfaceVariant)
                            }
                            Text(s.label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                color = cs.surface,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onDevice),
            ) {
                Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Image, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
                    Text("기기 사진에서 고르기", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                }
            }
            Text(
                copy.say(
                    "기기 사진은 시스템 사진 선택기로 열려요(권한을 묻지 않아요). 색만 가져오고 사진은 ${copy.project}에 넣지 않아요.",
                    "기기 사진은 시스템 사진 선택기로 연다(권한은 묻지 않는다). 색만 가져오고 사진은 ${copy.project}에 넣지 않는다.",
                ),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}

/** 새 시안지의 처음 색 = 먹(기본 견본 첫 칸). */
internal val SwatchFirstColor: Long get() = ColorPickerDefaults.FirstColor

/** 「블록」 시트 타일 · 메뉴 아이콘. */
internal val SwatchIcon get() = Icons.Outlined.Palette
