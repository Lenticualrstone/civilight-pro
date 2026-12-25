package app.civilight.pro.feature.home.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.DamagedProject
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvEmpty
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.ui.AuthResult
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.ProjectFace
import app.civilight.pro.core.ui.listName
import app.civilight.pro.core.ui.pagePadding
import app.civilight.pro.core.ui.rememberDeviceAuth
import app.civilight.pro.core.ui.rememberSecureAsk
import app.civilight.pro.core.ui.webEditing

/** 숨긴 프로젝트. 잠긴 동안에는 이름도 개수도, 하나라도 있는지도 말하지 않는다. */
@Composable
internal fun HiddenShelf() {
    val title = LocalAppCopy.current.hiddenProject
    val open = LocalHiddenSession.current.unlocked
    val wide = Cv.frame.wide
    // 열릴 때만 옅은 데서 떠오른다. 잠길 때는 그 자리에서 사라진다 — 앱으로 돌아온 첫 순간에 이름이 비치지 않게.
    val shown = remember { Animatable(if (open) 1f else 0f) }
    val appear = CvMotion.appear<Float>().orSnap()
    LaunchedEffect(open) { if (open) shown.animateTo(1f, appear) else shown.snapTo(0f) }

    Column(Modifier.fillMaxSize()) {
        PageBar(if (wide) "" else title, root = wide)
        if (open) Box(Modifier.weight(1f).graphicsLayer { alpha = shown.value }) { HiddenList(title.takeIf { wide }) }
        else Locked(title.takeIf { wide }, Modifier.weight(1f))
    }
}

@Composable
private fun BigTitle(text: String) = Text(text, Modifier.padding(top = 12.dp, bottom = 12.dp).semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)

@Composable
private fun Locked(title: String?, modifier: Modifier) {
    val session = LocalHiddenSession.current
    val notice = LocalNotice.current
    val auth = rememberDeviceAuth()
    val secure = rememberSecureAsk()
    val name = LocalAppCopy.current.hiddenProject
    var asking by remember { mutableStateOf(false) }
    val ask = {
        if (!asking && secure()) {
            asking = true
            auth.authenticate(name) { r ->
                asking = false
                when (r) {
                    AuthResult.Success -> session.unlock()
                    AuthResult.Cancelled -> Unit
                    is AuthResult.Unavailable -> notice.show(r.message)
                }
            }
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (title != null) Box(Modifier.page()) { BigTitle(title) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).page().padding(bottom = LocalPaperBottom.current), verticalArrangement = Arrangement.Center) {
            Icon(Ic.Lock, null, Modifier.size(iconSize(28.dp)), tint = Cv.colors.sub)
            Spacer(Modifier.height(8.dp))
            Text("잠김", Modifier.semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
            Spacer(Modifier.height(8.dp))
            Text("지문이나 기기 잠금으로 열기 · 5분 뒤 다시 잠김", style = Cv.type.input, color = Cv.colors.sub)
            Spacer(Modifier.height(24.dp))
            PrimaryButton("열기", ask, (if (Cv.frame.wide) Modifier.widthIn(max = 320.dp) else Modifier).fillMaxWidth(), Ic.Unlock)
        }
    }
}

@Composable
private fun HiddenList(title: String?) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val shell = LocalShell.current
    val all by app.projects.projects.collectAsState()
    val damaged by app.projects.damaged.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val counts = rememberSummaries()
    val door = rememberProjectDoor()
    val notice = LocalNotice.current
    val web = webEditing()
    val now = remember { System.currentTimeMillis() }
    var broken by remember { mutableStateOf<DamagedProject?>(null) }
    val session = LocalHiddenSession.current
    val confirm = LocalConfirm.current
    // 확인 창에도 이름이 있다. 잠기면 함께 닫는다.
    DisposableEffect(session, confirm) { onDispose { if (!session.unlocked) confirm.cancel() } }
    val hidden = settings.hiddenProjects
    val trash by app.projects.trash.collectAsState()
    val gone = remember(trash, hidden) { hiddenTrash(trash, hidden) }
    val list = rememberStill(remember(all, damaged, hidden) {
        (all.filter { it.id in hidden } + damaged.filter { it.id in hidden }.map { ProjectMeta(id = it.id, title = it.title?.takeIf(String::isNotBlank) ?: "이름 모름", createdAt = it.at, updatedAt = it.at) })
            .sortedByDescending(::lastUsed)
    }) { it.id }

    if (list.isEmpty() && gone.isEmpty()) Column(Modifier.fillMaxSize().page().padding(top = 12.dp, bottom = LocalPaperBottom.current)) {
        if (title != null) BigTitle(title)
        CvEmpty("숨긴 ${copy.project} 없음", "${copy.project} 메뉴의 「숨기기」로 홈 · 목록 · 검색에서 숨김")
    }
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = pagePadding(top = 12.dp, horizontal = 0.dp)) {
        if (title != null) item("title", "title") { Moving { BigTitle(title) } }
        item("note", "note") { Moving { Text("5분 뒤 다시 잠김", Modifier.padding(bottom = 12.dp), style = Cv.type.plain, color = Cv.colors.sub) } }
        itemsIndexed(list, { _, m -> m.id }, { _, _ -> true }) { i, m ->
            val bad = damaged.firstOrNull { it.id == m.id }
            Moving {
                CvRow(
                    m.title, onClick = { if (bad != null) broken = bad else shell.openProject(m.id) }, lead = { if (bad != null) BrokenMark() else ProjectFace(m) },
                    desc = if (bad != null) "열 수 없음" else countsLine(counts[m.id], copy), line = i > 0,
                    end = { RowAction("숨김 해제", { door.trasher.unhide(m) }, description = "${m.title} 숨김 해제") },
                )
            }
        }
        // 숨긴 채 지운 것은 휴지통에 이름을 드러내지 않고 여기에만 있다. 되살리면 숨긴 채로 돌아온다.
        if (gone.isNotEmpty()) item("trash", "part") { Moving { Section("휴지통", Modifier.padding(top = if (list.isEmpty()) 0.dp else 24.dp), line = false) } }
        itemsIndexed(gone, { _, e -> "trash-${e.id}" }, { _, _ -> true }) { i, e ->
            Moving {
                CvRow(
                    e.listName(), onClick = { if (web) notice.show(WEB_LOCKED) else door.trasher.purge(e) }, lead = { RowIcon(Ic.Book) }, desc = trashLine(e, copy.manuscript, now, false),
                    line = i > 0, clickLabel = "영구 삭제", end = { RowAction("복원", { door.trasher.restore(e) }, enabled = !web, description = "${e.listName(24)} 복원") },
                )
            }
        }
    }
    BrokenSheet(broken, door) { broken = null }
}
