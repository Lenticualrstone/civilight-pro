package app.civilight.pro.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.ChipRow
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.model.Category
import kotlinx.coroutines.launch

/**
 * 메모를 프로젝트로 보내기: 프로젝트 → 페이지 종류 → 보내기. 사본이 가고 메모는 그대로 남는다. 메모 목록과 메모 화면이 함께 쓴다.
 * 숨긴 것 · 보관한 것 · 읽기 전용인 프로젝트는 나오지 않는다. [onSent] = 보낸 뒤(프로젝트 id, 새 페이지 id). 시트를 닫는 것은 부르는 쪽.
 * 시트를 닫거나 화면을 떠나도 보내던 것은 끝까지 가고 [onSent]도 불린다. 그때 보내지 못했으면 알림으로 말한다.
 */
@Composable
fun SendNoteSheet(open: Boolean, onDismiss: () -> Unit, noteId: String, onSent: (projectId: String, pageId: String) -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val all by app.projects.projects.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val flusher = LocalFlusher.current
    val sender = rememberNoteSender()
    val web = webEditing()
    val list = remember(all, settings.hiddenProjects, open) {
        all.filter { it.id !in settings.hiddenProjects && !it.archived && !app.projects.isReadOnly(it.id) }.sortedByDescending { maxOf(it.openedAt, it.updatedAt) }
    }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(Category.Term) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) failed = false }
    // 지금 이 시트가 보이는지: 보이지 않으면 실패를 시트 안에 적어도 알 길이 없다.
    val seen = remember { booleanArrayOf(false) }
    SideEffect { seen[0] = open }
    DisposableEffect(Unit) { onDispose { seen[0] = false } }

    val to = list.firstOrNull { it.id == picked } ?: list.firstOrNull()
    val kinds = to?.categories.orEmpty()
    // 다른 프로젝트에는 고른 종류가 없을 수 있다.
    val into = sendKind(kinds, kind)
    val send = {
        if (to != null && into != null && !busy) {
            busy = true; failed = false
            // 옆 칸에서 쓰던 글까지 함께 간다.
            flusher.flush()
            app.scope.launch {
                val sent = sender.toWiki(noteId, to.id, into)
                busy = false
                if (sent != null) onSent(to.id, sent.id) else if (seen[0]) failed = true else sender.failed(to.id)
            }
        }
    }
    val button: @Composable ColumnScope.() -> Unit = {
        PrimaryButton("보내기", send, if (Cv.frame.wide) Modifier.align(Alignment.End) else Modifier.fillMaxWidth(), enabled = into != null && !web, busy = busy, busyText = "보내는 중")
    }
    // 낮은 창에서는 칩이 보일 자리가 먼저라 버튼을 속에 둔다.
    val pinned = !Cv.frame.short
    CvSheet(open, onDismiss, "${copy.project.ro()} 보내기", footer = button.takeIf { pinned && to != null }) {
        if (to == null) { Text(if (web) "웹에서 편집 중 · 연결을 끊은 뒤 가능" else "보낼 ${copy.project} 없음", style = Cv.type.note, color = Cv.colors.sub); return@CvSheet }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Part(copy.project) {
                ChipRow { list.forEach { p -> CvChip(p.title, p.id == to.id, { picked = p.id }, Modifier.widthIn(max = 240.dp)) } }
            }
            Part("페이지 종류") { KindChips(kinds.map { it.id to it.name }, into.orEmpty()) { kind = it } }
            if (failed) Text(
                "보내지 못함 · 읽기 전용이거나 저장할 수 없음", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Cv.type.caption, color = Cv.colors.danger,
            )
            if (!pinned) button()
        }
    }
}

@Composable
private fun Part(label: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, style = Cv.type.caption, color = Cv.colors.sub)
    content()
}
