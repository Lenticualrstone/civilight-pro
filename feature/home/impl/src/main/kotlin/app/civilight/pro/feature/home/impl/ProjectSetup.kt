package app.civilight.pro.feature.home.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.StarMark
import app.civilight.pro.core.designsystem.SwitchRow
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.ReadOnlyStrip
import app.civilight.pro.core.ui.SaveStrip
import app.civilight.pro.core.ui.gwaWa
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.core.ui.rememberReadOnly
import app.civilight.pro.core.ui.webEditing
import app.civilight.pro.feature.home.api.ProjectSettingsKey

/** 커버 줄의 끝에 적는 것. */
internal fun coverLabel(cover: Portrait?): String = when {
    cover?.image != null -> "사진"
    cover?.icon != null -> "아이콘"
    cover?.color != null -> "색"
    else -> "없음"
}

/** 프로젝트 설정: 무엇인지 · 어떻게 보일지 · 어디로 옮길지, 세 묶음. 읽기 전용이면 고치는 줄을 그리지 않는다. */
@Composable
internal fun ProjectSetup(key: ProjectSettingsKey) {
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val store = rememberProjectStore(key.projectId)
    val meta by store.meta.collectAsState()
    val readOnly = rememberReadOnly(store)
    val web = webEditing()
    val door = rememberProjectDoor()
    val session = LocalHiddenSession.current
    val settings by LocalAppContainer.current.settings.settings.collectAsState()
    val hidden = key.projectId in settings.hiddenProjects
    var naming by rememberSaveable { mutableStateOf(false) }
    var kinds by rememberSaveable { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PageBar("${copy.project} 설정")
        val scroll = rememberScrollState()
        SaveStrip(store, Modifier.page().padding(vertical = 8.dp), scroll)
        val m = meta ?: return@Column
        Column(
            Modifier.weight(1f).verticalScroll(scroll).page(Cv.readable).padding(top = 12.dp, bottom = 48.dp + LocalPaperBottom.current),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (readOnly && !web) ReadOnlyStrip()
            Card {
                CvRow(m.title, onClick = if (readOnly) null else ({ naming = true }), lead = { RowIcon(Ic.Text) }, desc = m.logline.ifBlank { if (readOnly) null else "한 줄 소개 없음" }, minHeight = 56.dp, maxLines = 2)
                if (!readOnly) {
                    CvRow("커버", onClick = { cover = true }, lead = { RowIcon(Ic.Image) }, trail = coverLabel(m.cover), line = true)
                    CvRow("페이지 종류", onClick = { kinds = true }, lead = { RowIcon(Ic.Lines) }, trail = "${m.categories.size}개", line = true)
                }
            }
            if (!readOnly) Card {
                SwitchRow("즐겨찾기", m.favorite, { door.favorite(m, it) }, lead = { StarMark(m.favorite, iconSize()) })
                SwitchRow("인물 색", m.personColor, { on -> door.edit(m.id) { it.copy(personColor = on) } }, desc = "${copy.manuscript.gwaWa()} ${copy.nodes}에 옅은 색으로 표시", lead = { RowIcon(Ic.User) }, line = true)
            }
            Card {
                CvRow("내보내기", onClick = { door.exporter.project(m) }, lead = { RowIcon(Ic.Download) }, enabled = !door.exporter.busy)
                if (!readOnly) CvRow(if (m.archived) copy.restore else copy.toArchive, onClick = { if (m.archived) door.restore(m) else door.archive(m) }, lead = { RowIcon(if (m.archived) Ic.Undo else Ic.Book) }, line = true)
                // 숨겨도 이 화면에 머문다. 떠나거나 5분이 지나면 잠긴다. 되돌리기로 다시 숨겨도 같다.
                val keep = { session.keep(m.id) }
                CvRow(
                    if (hidden) copy.unhide else copy.hide, onClick = { if (hidden) door.trasher.unhide(m, keep) else door.trasher.hide(m, keep) }, lead = { LockMark(hidden) },
                    desc = if (hidden) "숨긴 ${copy.project}에만 보임" else "기기 잠금으로 열기", minHeight = 56.dp, line = true,
                )
                CvRow("삭제", onClick = { door.trasher.project(m) { nav.toHome() } }, lead = { RowIcon(Ic.Trash, Cv.colors.danger) }, color = Cv.colors.danger, line = true)
            }
        }
    }

    val m = meta ?: return
    RenameSheet(naming, m.title, m.logline, { naming = false }) { t, l -> door.rename(m.id, t, l) }
    KindsSheet(kinds && !readOnly, m, store, door) { kinds = false }
    PortraitEditorSheet(
        current = m.cover, fallbackName = m.title, store = store, use = PortraitUse.Cover, onDismiss = { cover = false },
        onSave = { p -> cover = false; door.cover(m.id, p) },
        open = cover && !readOnly,
    )
}

@Composable
private fun Card(rows: @Composable ColumnScope.() -> Unit) = FillCard { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = rows) }

/** 숨김 줄의 자물쇠. 숨기면 열려 있던 고리의 끝이 내려와 닫힌다. */
@Composable
private fun LockMark(shut: Boolean) {
    val at = animateFloatAsState(if (shut) 1f else 0f, CvMotion.normal(0.002f).orSnap(), label = "고리")
    Box {
        RowIcon(Ic.Unlock)
        Box(Modifier.drawWithContent {
            // 두 그림은 고리의 오른쪽 끝만 다르다. 그 끝을 위에서부터 드러낸다.
            val t = at.value.coerceIn(0f, 1f)
            if (t > 0f) clipRect(left = size.width / 2, bottom = size.height * (6.5f + 4f * t) / 24f) { this@drawWithContent.drawContent() }
        }) { RowIcon(Ic.Lock) }
    }
}
