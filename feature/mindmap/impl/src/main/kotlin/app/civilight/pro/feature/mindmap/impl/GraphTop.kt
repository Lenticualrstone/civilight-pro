package app.civilight.pro.feature.mindmap.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.SaveSlot
import app.civilight.pro.core.ui.rememberTrasher
import app.civilight.pro.core.ui.ro
import app.civilight.pro.feature.home.api.NotesKey

/** 위 막대: 맞추기 · 리스트 · 더 보기. 넓어지면 저장 표시와 되돌리기까지. 쓸 수 없는 동안에는 흐려질 뿐 자리를 지킨다. */
@Composable
internal fun GraphTop(g: Graph, store: ProjectStore, mapId: String?, title: String, empty: Boolean, readOnly: Boolean, onAdd: () -> Unit, onFind: () -> Unit) {
    val copy = LocalAppCopy.current
    val nav = LocalNavigator.current
    val trash = rememberTrasher(LocalAppContainer.current)
    val roomy = !Cv.frame.compact
    val list = g.kept.list
    val inPane = LocalInPane.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    val rename = { renaming = true }
    PageBar(
        title, root = mapId == null, crumbs = if (mapId != null) listOf(Crumb(copy.notes) { nav.switchTo(NotesKey) }, Crumb(title)) else emptyList(),
        onTitle = if (mapId != null && !readOnly) rename else null, titleLabel = "이름 변경",
    ) {
        val on = !empty && !(g.linking && !roomy)
        if (roomy && !readOnly) {
            SaveSlot(store)
            IconBtn(Ic.Undo, "되돌리기", { g.revert() }, enabled = g.canUndo && !g.linking)
        }
        if (!empty) {
            Slot(on && !list) { IconBtn(Ic.Fit, "화면에 맞추기", { g.view.fit() }, enabled = it) }
            Slot(on) { IconBtn(if (list) Ic.Board else Ic.Lines, if (list) "${g.word.ro()} 보기" else "리스트로 보기", { g.showList(!list) }, enabled = it) }
        }
        val link = LocalLinkDoor.current
        val items = buildList {
            if (link != null) add(MenuItem(link.title, Ic.Globe) { g.endText(); link.start() })
            if (!readOnly && !empty) add(MenuItem("자동 정렬", Ic.Board) { g.kept.list = false; g.tidy() })
            if (!empty) add(MenuItem(if (mapId != null) "카드 검색" else "페이지 검색", Ic.Search) { onFind() })
            if (!readOnly) add(MenuItem(if (mapId != null) "${copy.memo} 불러오기" else "페이지 추가", if (mapId != null) Ic.Note else Ic.Plus) { onAdd() })
            if (mapId != null && !readOnly) {
                val pinned = store.maps.value[mapId]?.sidecar?.pinned == true
                add(MenuItem("이름 변경", Ic.Pen, onClick = rename))
                add(MenuItem(if (pinned) copy.unpin else copy.pin, Ic.Tack) { store.setMapMeta(mapId, pinned = !pinned) })
                add(MenuItem("삭제", Ic.Trash, danger = true) { trash.map(store, mapId, title) { if (!inPane) nav.back() } })
            }
        }
        if (items.isNotEmpty()) Box {
            var open by remember { mutableStateOf(false) }
            IconBtn(Ic.More, "더 보기", { g.endText(); open = true })
            CvMenu(open, { open = false }, items)
        }
    }
    if (mapId != null) MapNameSheet(renaming, title.takeIf { it != "제목 없음" }.orEmpty(), "${g.word} 이름", { renaming = false }) { store.setMapMeta(mapId, title = it); renaming = false }
}

@Composable
private fun Slot(on: Boolean, content: @Composable (Boolean) -> Unit) {
    val a by animateFloatAsState(if (on) 1f else 0f, tween(if (on) CvMotion.IN else CvMotion.OUT), label = "단추")
    Box(Modifier.size(48.dp).graphicsLayer { alpha = a }) { if (on || a > 0f) content(on) }
}

@Composable
private fun MapNameSheet(open: Boolean, now: String, name: String, onDismiss: () -> Unit, onSave: (String) -> Unit) = CvSheet(open, onDismiss, "이름 변경") {
    var text by rememberSaveable { mutableStateOf(now) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    CvField(text, { text = it }, name, Modifier.focusRequester(focus), options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { onSave(text) }))
    PrimaryButton("저장", { onSave(text) }, Modifier.padding(top = 16.dp).fillMaxWidth())
}

/** 키보드: 화살표로 카드를 옮겨 다니고, 시프트와 함께면 그 카드를 옮긴다. */
internal fun graphKey(g: Graph, e: KeyEvent, acts: CardActs): Boolean {
    if (e.type != KeyEventType.KeyDown || g.writing != null || g.kept.renaming) return false
    if ((e.isCtrlPressed || e.isMetaPressed)) {
        if (e.key != Key.Z || !g.canEdit || !g.canUndo) return false
        g.revert(); return true
    }
    val (ux, uy) = when (e.key) { Key.DirectionLeft -> -1 to 0; Key.DirectionRight -> 1 to 0; Key.DirectionUp -> 0 to -1; Key.DirectionDown -> 0 to 1; else -> 0 to 0 }
    val now = g.state.node(g.kept.picked)
    if (ux != 0 || uy != 0) {
        if (e.isShiftPressed) { if (now != null && g.canEdit && !g.linking) g.nudge(now.id, ux * 16f, uy * 16f); return true }
        return g.step(ux, uy)
    }
    return when (e.key) {
        Key.Enter, Key.NumPadEnter -> { val c = g.card ?: return false; if (g.linking) g.linkHere() else if (c.isText) g.editText(c.id) else acts.open(c); true }
        Key.Delete, Key.Backspace -> { if (now == null || !g.canEdit || g.linking) return false; g.askRemove(now.id); true }
        Key.Escape -> g.back()
        else -> false
    }
}
