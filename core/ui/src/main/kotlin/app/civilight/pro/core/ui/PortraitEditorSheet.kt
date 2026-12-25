package app.civilight.pro.core.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMenuPanel
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.CvTone
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.ProjectMark
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.Portrait
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 시트에서 고치는 중인 것. 「완료」 전에는 아무것도 바뀌지 않는다. */
@Stable
private class PortraitDraft(p: Portrait?) {
    var image by mutableStateOf(p?.image)
    var shelf by mutableStateOf(p?.shelf)
    var icon by mutableStateOf(p?.icon)
    var color by mutableStateOf(p?.color)
    /** 이번에 잘라 저장한 그림. 고르지 않은 것은 시트가 닫힐 때 지운다. */
    val made = ArrayList<String>()

    val picture: Boolean get() = image != null || icon != null
    fun photo(path: String) { made += path; image = path; shelf = null; icon = null }
    fun icon(key: String) { icon = key; image = null; shelf = null }
    fun clear() { image = null; shelf = null; icon = null }
    fun portrait(): Portrait? = if (!picture && color == null) null else Portrait(image, icon, color, shelf)

    companion object {
        val Saver = listSaver<PortraitDraft, String?>({ listOf(it.image, it.icon, it.color, it.shelf) }, { PortraitDraft(Portrait(it[0], it[1], it[2], it[3])) })
    }
}

/**
 * 프로필 · 커버 고르기(시안 「프로필」): 사진이나 아이콘, 대표색 넷과 직접 고른 색. 「완료」를 눌러야 [onSave]가 온다.
 * null이면 아무것도 고르지 않은 것 — 이름 첫 글자와 저절로 정한 색으로 돌아간다.
 *
 * @param startWithIcon true면 아이콘 고르기를 펼친 채로 연다.
 * @param tone 색을 정하지 않았을 때 화면에 보이는 색(페이지는 [Tones.of]). 커버는 비워 두면 저절로 정한 색.
 * @param open 닫히는 움직임까지 보이려면 늘 불러 두고 이것으로 여닫는다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortraitEditorSheet(
    current: Portrait?,
    fallbackName: String,
    store: ProjectStore,
    use: PortraitUse,
    onDismiss: () -> Unit,
    onSave: (Portrait?) -> Unit,
    defaultIcon: String = if (use == PortraitUse.Profile) CategoryIcon.Person else CategoryIcon.Book,
    startWithIcon: Boolean? = null,
    tone: CvTone? = null,
    open: Boolean = true,
) {
    val c = Cv.colors
    val scope = rememberCoroutineScope()
    val cover = use == PortraitUse.Cover
    val name = if (cover) "커버" else "프로필"
    // 열 때마다 지금 값에서 다시 시작한다.
    val round = remember { IntArray(1) }
    val was = remember { BooleanArray(1) }
    if (open && !was[0]) round[0]++
    was[0] = open
    val draft = rememberSaveable(round[0], saver = PortraitDraft.Saver) { PortraitDraft(current) }
    var icons by remember(round[0]) { mutableStateOf(startWithIcon == true) }
    // 직접 고르기를 연 때의 색. null이면 닫혀 있다.
    var custom by remember(round[0]) { mutableStateOf<Long?>(null) }
    var crop by remember(round[0]) { mutableStateOf<CropState?>(null) }
    var reading by remember(round[0]) { mutableStateOf(false) }
    var error by remember(round[0]) { mutableStateOf<String?>(null) }
    var face by remember { mutableStateOf<Rect?>(null) }

    val pick = rememberPhotoPicker { bytes ->
        if (bytes != null) scope.launch {
            error = null
            reading = true
            val img = withContext(IoDispatcher) { decodePhoto(bytes) }
            reading = false
            if (img == null) error = PhotoUnread else crop = CropState(img, use.outW, use.outH)
        }
    }

    fun finish(save: Boolean) {
        val p = draft.portrait()
        // 부른 쪽이 아직 저장하지 않고 들고 있는 그림([current])도 남긴다.
        val keep = setOfNotNull(current?.image, if (save) p?.image else null)
        draft.made.filter { it !in keep }.forEach(store::deleteImageIfUnused)
        if (save && p != current) onSave(p) else onDismiss()
    }

    val auto = tone ?: if (cover) c.tone(autoCoverTone(store.projectId)) else c.plain
    val shown = portraitTone(draft.color, c) ?: auto
    val at = c.tones.indexOf(shown)

    CvSheet(
        open, { finish(false) }, name,
        actions = {
            // 제목 줄의 높이는 그대로 두고 단추만 얹는다: 지울 것이 생기고 없어져도 아래가 움직이지 않는다.
            if (draft.picture) QuietButton(if (draft.image != null) "사진 지우기" else "아이콘 지우기", { draft.clear() }, Modifier.slim(40.dp), edge = if (Cv.frame.wide) EdgeAlign.None else EdgeAlign.End)
        },
        footer = { PrimaryButton("완료", { finish(true) }, Modifier.fillMaxWidth(), enabled = !reading) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val photo = portraitContent(Portrait(draft.image, draft.icon), store, shown, 72.dp)
            Box(Modifier.onGloballyPositioned { face = it.boundsInRoot() }) { if (cover) ProjectMark(fallbackName, shown, size = 72.dp, photo = photo) else Face(fallbackName, shown, size = 72.dp, photo = photo) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("사진 선택", pick, icon = Ic.Image, busy = reading)
                Box {
                    SecondaryButton("아이콘", { icons = true }, icon = Ic.Star)
                    IconMenu(icons, draft.icon ?: defaultIcon.takeIf { draft.image == null && startWithIcon == true }, { icons = false }) { draft.icon(it); icons = false }
                }
            }
        }
        error?.let { Text(it, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Cv.type.caption, color = c.danger) }
        Spacer(Modifier.size(12.dp))
        Text("대표색", style = Cv.type.caption, color = c.sub)
        Spacer(Modifier.size(4.dp))
        FlowRow(Modifier.bleed(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            c.tones.forEachIndexed { i, t -> ToneDot(t, at == i, ToneNames[i]) { draft.color = ToneKeys[i] } }
            // 정한 색이 넷 가운데 없으면 그 색이 이 자리에 보인다.
            val own = at < 0 && (draft.color != null || tone != null)
            ToneDot(if (own) shown else c.plain, own, "직접 고르기", mark = true) { custom = customColor(draft.color) ?: (0xFF000000L or (shown.name.value shr 32).toLong()) }
        }
    }

    Lingering(custom) { first, up ->
        ColorPickerSheet(rememberColorPickerState(first), { custom = null }, { draft.color = ColorValues.toHex(it); custom = null }, open = up)
    }
    Lingering(crop) { state, up ->
        CropScreen(
            state, circle = !cover, title = "$name 자르기", onCancel = { crop = null },
            save = { img -> store.savePhoto(img, use.maxEdge)?.also { keepPhoto(store, it, img) } },
            onDone = { draft.photo(it); crop = null }, face = { face }, open = up,
        )
    }
}

/** 줄의 높이를 [height]로만 차지하고 누르는 자리는 그대로 둔다. */
internal fun Modifier.slim(height: Dp): Modifier = layout { m, cons ->
    val p = m.measure(cons.copy(minHeight = 0))
    val h = cons.constrainHeight(minOf(p.height, height.roundToPx()))
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

/** 대표색 하나: 보이기 36, 누르는 자리 48. 고른 것은 틈 2와 강조색 테 2. */
@Composable
private fun ToneDot(tone: CvTone, selected: Boolean, name: String, mark: Boolean = false, onClick: () -> Unit) {
    val c = Cv.colors
    Dot(tone.container, selected, name, onClick) { if (mark) Icon(Ic.Drop, null, Modifier.size(18.dp), tint = if (selected) c.on else c.sub) }
}

/** 아이콘 고르기: 버튼에서 떠오르는 칸 여섯씩. */
@Composable
private fun IconMenu(open: Boolean, selected: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) = CvMenuPanel(open, onDismiss, title = "아이콘", width = 304.dp) {
    Column(Modifier.padding(horizontal = 8.dp).selectableGroup()) {
        for (line in PortraitIcons.All.chunked(6)) Row {
            for (key in line) {
                val on = key == selected
                Box(
                    Modifier.size(48.dp).then(if (on) Modifier.border(2.dp, Cv.colors.accent, RowShape) else Modifier).tap(RowShape, { onPick(key) }, role = Role.RadioButton)
                        .semantics { contentDescription = PortraitIcons.label(key); this.selected = on },
                    contentAlignment = Alignment.Center,
                ) { Icon(PortraitIcons.vector(key), null, Modifier.size(24.dp), tint = Cv.colors.on) }
            }
        }
    }
}
