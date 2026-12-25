package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ExistingProject
import app.civilight.pro.core.data.PendingImport
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.PropRow
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.format.ImportException
import app.civilight.pro.core.format.ImportFail
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.rememberDocPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 가져오지 못한 까닭 한 줄. 자료층의 글은 「까닭 · 할 일」이라 앞쪽만 쓴다(할 일은 버튼이 맡는다). */
internal fun failLine(message: String?): String = "${message?.substringBefore(" · ")?.takeIf { it.isNotBlank() } ?: "파일을 읽지 못함"} · 기기의 프로젝트는 그대로"

/** 기기 쪽과 파일 쪽 가운데 어느 것이 더 최근인지. */
internal fun newerLine(device: Long, file: Long): String = when {
    device > file -> "기기 쪽이 더 최근"
    device < file -> "파일 쪽이 더 최근"
    else -> "마지막 편집이 같음"
}

/**
 * 고른 파일을 가져오는 시트: 무엇이 들어오는지 보여 준 뒤에 넣는다. 끝나면 [onDone]에 새 프로젝트 id, 그만두면 null.
 * 밖에서 연 파일(껍데기)과 홈의 「가져오기」가 함께 쓴다.
 */
@Composable
fun ImportSheet(doc: DocRef?, onDone: (projectId: String?) -> Unit) {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val confirm = LocalConfirm.current
    val done by rememberUpdatedState(onDone)
    // 실패한 뒤 「다른 파일 선택」으로 고른 것.
    var again by remember { mutableStateOf<DocRef?>(null) }
    val file = again ?: doc
    var ready by remember { mutableStateOf<PendingImport?>(null) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberDocPicker { d, _ -> again = d }

    fun leave(id: String?) { open = false; busy = false; ready = null; again = null; done(id) }
    fun fail(e: Exception) {
        leave(null)
        val why = e as? ImportException
        when {
            why?.reason == ImportFail.Locked -> notice.show(WEB_LOCKED)
            // 다른 파일을 골라도 낫지 않는다.
            why?.message?.startsWith("저장 공간") == true -> confirm.tell("가져올 수 없는 파일", why.message.orEmpty())
            else -> confirm.ask("가져올 수 없는 파일", failLine(why?.message), "다른 파일 선택", cancel = "닫기") { if (!picker.open()) notice.show("파일 앱을 열 수 없음") }
        }
    }

    LaunchedEffect(file) {
        if (file == null) return@LaunchedEffect
        ready?.let(app.projects::discardImport); ready = null
        // 작은 파일은 금방 읽힌다: 빈 시트를 잠깐 보였다 채우지 않는다.
        val slow = launch { delay(300); open = true }
        try {
            ready = app.projects.prepareImport(file.uri)
            open = true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { fail(e) } finally { slow.cancel() }
    }
    val waiting by rememberUpdatedState(ready)
    DisposableEffect(Unit) { onDispose { if (!busy) waiting?.let(app.projects::discardImport) } }

    // 닫히는 동안에도 글이 남아 있게.
    var last by remember { mutableStateOf<PendingImport?>(null) }
    if (ready != null) last = ready else if (open) last = null
    val p = last
    // 숨긴 프로젝트와 같은 파일이면 그런 것이 있다는 말을 하지 않는다(사본으로 들어간다).
    val same = p?.existing?.takeIf { it.id !in app.settings.settings.value.hiddenProjects }
    fun commit() {
        val it = ready ?: return
        if (busy) return
        busy = true
        // 시트가 사라져도(화면을 돌리거나 접어도) 넣던 것은 끝까지 넣는다.
        app.scope.launch {
            try { leave(app.projects.commitImport(it).id) } catch (e: CancellationException) { throw e } catch (e: Exception) { fail(e) }
        }
    }
    CvSheet(open, { ready?.let(app.projects::discardImport); leave(null) }, if (same == null) "파일 가져오기" else "이미 있는 ${LocalAppCopy.current.project}", dismissable = !busy) {
        if (p != null && same != null) SameProject(p, same, busy, ::commit) { app.projects.discardImport(p); leave(null) } else NewOne(p, busy, ::commit)
    }
}

@Composable
private fun ColumnScope.NewOne(p: PendingImport?, busy: Boolean, onCommit: () -> Unit) {
    val copy = LocalAppCopy.current
    Column(Modifier.fillMaxWidth()) {
        Fact(copy.project, p?.title)
        Fact("내용", p?.let { countsOf(copy.manuscript, it.chapters, it.pages, it.images).ifEmpty { "비어 있음" } })
        Fact("마지막 편집", p?.let { dayLabel(it.updatedAt) })
        if (p?.readOnly == true) Fact("형식", "새 버전에서 만든 파일 · 읽기 전용")
    }
    Buttons { m -> PrimaryButton("가져오기", onCommit, m, busy = p == null || busy) }
}

@Composable
private fun ColumnScope.SameProject(p: PendingImport, same: ExistingProject, busy: Boolean, onCommit: () -> Unit, onCancel: () -> Unit) {
    val copy = LocalAppCopy.current
    Text("같은 ${copy.project.iGa()} 기기에 있음 · ${newerLine(same.updatedAt, p.updatedAt)}", style = Cv.type.note, color = Cv.colors.sub)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Fact("기기", listOf(dayLabel(same.updatedAt), countsOf(copy.manuscript, same.chapters, same.pages).ifEmpty { "비어 있음" }).joinToString(" · "))
        Fact("파일", listOf(dayLabel(p.updatedAt), countsOf(copy.manuscript, p.chapters, p.pages).ifEmpty { "비어 있음" }).joinToString(" · "))
    }
    Buttons({ m -> SecondaryButton("취소", onCancel, m, enabled = !busy) }) { m -> PrimaryButton("사본으로 추가", onCommit, m, busy = busy) }
}

@Composable
private fun Fact(name: String, value: String?) = PropRow(name) { Text(value ?: "읽는 중", style = Cv.type.plain, color = if (value == null) Cv.colors.sub else Cv.colors.on) }

/** 접은 화면은 위아래로 가득, 펼친 화면은 오른쪽 끝에 나란히. */
@Composable
private fun Buttons(second: (@Composable (Modifier) -> Unit)? = null, main: @Composable (Modifier) -> Unit) {
    if (Cv.frame.wide) Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { second?.invoke(Modifier); main(Modifier) }
    else Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { main(Modifier.fillMaxWidth()); second?.invoke(Modifier.fillMaxWidth()) }
}
