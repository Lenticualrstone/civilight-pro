package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.model.Terminology
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy

/** 다른 이름 셋을 이어 적은 설명: 「관계도 · 메모 · 타임라인」. 이름은 모두 [AppCopy]에서. */
private fun describe(t: Terminology): String {
    val c = AppCopy(t)
    return if (t == Terminology.DetectiveFull) "${c.manuscript} · ${c.wiki} · ${c.project}까지" else "${c.nodes} · ${c.notes} · ${c.timeline}"
}

/** 용어: 위의 미리 보기가 고르는 즉시 함께 바뀐다. 아이콘은 이름이 바뀌어도 같다. */
@Composable
internal fun TermsContent() {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val settings by app.settings.settings.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FillCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                Word(Ic.Pen, copy.manuscript); Word(Ic.Book, copy.wiki); Word(Ic.Board, copy.nodes); Word(Ic.Clock, copy.timeline); Word(Ic.Note, copy.notes)
            }
        }
        Column(Modifier.selectableGroup()) {
            Section("용어", line = false)
            Terminology.entries.forEachIndexed { i, t ->
                ChoiceRow(AppCopy(t).terminologyName, describe(t), settings.terminology == t, i > 0) { app.settings.setTerminology(t) }
            }
        }
        Text("글과 파일은 그대로 · 화면의 이름만 변경", style = Cv.type.note, color = Cv.colors.sub)
    }
}

@Composable
private fun Word(icon: ImageVector, name: String) = Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    RowIcon(icon)
    CvSwap(name, Modifier.weight(1f), Alignment.CenterStart) { Text(it, style = Cv.type.item, color = Cv.colors.on) }
}
