package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SwitchRow
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppCopy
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
    var naming by rememberSaveable { mutableStateOf(false) }
    var kinds by rememberSaveable { mutableStateOf(false) }
    var cover by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        PageBar("${copy.project} 설정")
        val m = meta ?: return@Column
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).page(Cv.readable).padding(top = 12.dp, bottom = 48.dp + LocalPaperBottom.current),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (readOnly && !web) ReadOnlyStrip() else SaveStrip(store)
            Card {
                CvRow(m.title, onClick = if (readOnly) null else ({ naming = true }), lead = { RowIcon(Ic.Text) }, desc = m.logline.ifBlank { if (readOnly) null else "한 줄 소개 없음" }, minHeight = 56.dp, maxLines = 2)
                if (!readOnly) {
                    CvRow("커버", onClick = { cover = true }, lead = { RowIcon(Ic.Image) }, trail = coverLabel(m.cover), line = true)
                    CvRow("페이지 종류", onClick = { kinds = true }, lead = { RowIcon(Ic.Lines) }, trail = "${m.categories.size}개", line = true)
                }
            }
            if (!readOnly) Card {
                SwitchRow("즐겨찾기", m.favorite, { door.favorite(m, it) }, lead = { RowIcon(Ic.Star) })
                SwitchRow("인물 색", m.personColor, { on -> door.edit(m.id) { it.copy(personColor = on) } }, desc = "${copy.manuscript.gwaWa()} ${copy.nodes}에 옅은 색으로 표시", lead = { RowIcon(Ic.User) }, line = true)
            }
            Card {
                CvRow("내보내기", onClick = { door.exporter.project(m) }, lead = { RowIcon(Ic.Download) }, enabled = !door.exporter.busy)
                if (!readOnly) CvRow(if (m.archived) "보관함에서 꺼내기" else "보관함으로 이동", onClick = { door.archive(m, !m.archived) }, lead = { RowIcon(if (m.archived) Ic.Undo else Ic.Book) }, line = true)
                CvRow("숨기기", onClick = { door.trasher.hide(m) { nav.toHome() } }, lead = { RowIcon(Ic.Lock) }, desc = "기기 잠금으로 열기", minHeight = 56.dp, line = true)
                CvRow("삭제", onClick = { door.trasher.project(m) { nav.toHome() } }, lead = { RowIcon(Ic.Trash, Cv.colors.danger) }, color = Cv.colors.danger, line = true)
            }
        }
    }

    val m = meta ?: return
    RenameSheet(naming, m.title, m.logline, { naming = false }) { t, l -> door.rename(m.id, t, l) }
    KindsSheet(kinds && !readOnly, m, store, door) { kinds = false }
    PortraitEditorSheet(
        current = m.cover, fallbackName = m.title, store = store, use = PortraitUse.Cover, onDismiss = { cover = false },
        onSave = { p -> cover = false; door.edit(m.id) { it.copy(cover = p) } },
        open = cover && !readOnly,
    )
}

@Composable
private fun Card(rows: @Composable ColumnScope.() -> Unit) = FillCard { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = rows) }
