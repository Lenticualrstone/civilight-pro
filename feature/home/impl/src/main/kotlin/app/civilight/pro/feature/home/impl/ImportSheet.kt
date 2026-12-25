package app.civilight.pro.feature.home.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ExistingProject
import app.civilight.pro.core.data.PendingImport
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.PropRow
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.format.ImportException
import app.civilight.pro.core.format.ImportFail
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.DocRef
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.dayLabel
import app.civilight.pro.core.ui.iGa
import app.civilight.pro.core.ui.rememberDocPicker
import app.civilight.pro.feature.home.api.HiddenKey
import kotlin.math.roundToInt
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
 * 고른 파일을 가져오는 시트: 무엇이 들어오는지 보여 준 뒤에 넣는다. 넣거나 그만두면 [onDone].
 * 넣은 뒤에는 들어가지 않고 목록에 머문다: 새 줄이 앉아 한 번 빛나고, 알림에서 연다. [stay] = 지금 화면에 그 줄이 보이는지(아니면 모든 프로젝트로 간다).
 * 밖에서 연 파일(껍데기)과 홈의 「가져오기」가 함께 쓴다.
 */
@Composable
fun ImportSheet(doc: DocRef?, stay: (projectId: String) -> Boolean = { false }, onDone: () -> Unit) {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val shell = LocalShell.current
    val copy = LocalAppCopy.current
    val notice = LocalNotice.current
    val confirm = LocalConfirm.current
    val done by rememberUpdatedState(onDone)
    val seen by rememberUpdatedState(stay)
    // 실패한 뒤 「다른 파일 선택」으로 고른 것.
    var again by remember { mutableStateOf<DocRef?>(null) }
    val file = again ?: doc
    var ready by remember { mutableStateOf<PendingImport?>(null) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    /** 읽은 만큼(0–1). 파일의 크기를 모르면 null. */
    var read by remember { mutableStateOf<Float?>(null) }
    val picker = rememberDocPicker { d, _ -> again = d }

    fun leave() { open = false; busy = false; ready = null; again = null; done() }
    fun arrive(m: ProjectMeta) {
        leave()
        // 숨긴 프로젝트의 사본은 숨긴 채 들어온다. 이름을 드러내지 않고 간 곳만 알린다.
        if (m.id in app.settings.settings.value.hiddenProjects) return notice.show("${copy.hiddenProject} 목록에 추가됨", "보기") { nav.switchTo(HiddenKey) }
        Arrived.id = m.id
        if (!seen(m.id)) nav.toLibrary()
        notice.show("「${m.title}」 추가됨", "열기") { if (Arrived.id == m.id) Arrived.id = null; shell.openProject(m.id) }
    }
    fun fail(e: Exception) {
        ready?.let(app.projects::discardImport)
        leave()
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
        ready?.let(app.projects::discardImport); ready = null; read = null
        // 작은 파일은 금방 읽힌다: 빈 시트를 잠깐 보였다 채우지 않는다.
        val slow = launch { delay(300); open = true }
        try {
            ready = app.projects.prepareImport(file.uri) { read = it }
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
            try { arrive(app.projects.commitImport(it)) } catch (e: CancellationException) { throw e } catch (e: Exception) { fail(e) }
        }
    }
    // 읽는 동안에도 그만둘 수 있다: 풀던 것은 치워지고 기기에는 아무것도 남지 않는다.
    fun cancel() { ready?.let(app.projects::discardImport); leave() }
    CvSheet(open, { cancel() }, if (same == null) "파일 가져오기" else "이미 있는 ${copy.project}", dismissable = !busy) {
        if (p != null && same != null) SameProject(p, same, busy, { commit() }) { cancel() } else NewOne(p, read, busy, { cancel() }) { commit() }
    }
}

@Composable
private fun ColumnScope.NewOne(p: PendingImport?, read: Float?, busy: Boolean, onCancel: () -> Unit, onCommit: () -> Unit) {
    val copy = LocalAppCopy.current
    Column(Modifier.fillMaxWidth()) {
        Fact(copy.project, p?.title)
        Fact("내용", p?.let { countsOf(copy.manuscript, it.chapters, it.pages, it.images).ifEmpty { "비어 있음" } })
        Fact("마지막 편집", p?.let { dayLabel(it.updatedAt) })
        if (p?.readOnly == true) Fact("형식", "새 버전에서 만든 파일 · 읽기 전용")
    }
    AnimatedVisibility(p == null, enter = EnterTransition.None, exit = shrinkVertically(CvMotion.normal<IntSize>().orSnap()) + fadeOut(CvMotion.vanish<Float>().orSnap())) { Reading(read) }
    Buttons { m ->
        CvSwap(p == null, m) { reading ->
            // 두 버튼은 같은 자리 · 같은 폭.
            val fill = if (Cv.frame.wide) Modifier else Modifier.fillMaxWidth()
            if (reading) SecondaryButton("취소", onCancel, fill, alternatives = listOf("가져오기")) else PrimaryButton("가져오기", onCommit, fill, busy = busy, busyText = "가져오는 중")
        }
    }
}

/** 읽는 동안의 한 줄과 막대. 크기를 모르는 파일은 막대 없이 글만. */
@Composable
private fun Reading(read: Float?) {
    val c = Cv.colors
    val at = animateFloatAsState(read ?: 0f, CvMotion.quick<Float>().orSnap(), label = "읽은 만큼")
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) { if (read != null) progressBarRangeInfo = ProgressBarRangeInfo(read, 0f..1f) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (read == null) "읽는 중" else "${(read * 100).roundToInt()}%", style = Cv.type.caption, color = c.sub)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).drawBehind { if (read != null) { drawRect(c.line); drawRect(c.on, size = Size(size.width * at.value, size.height)) } })
    }
}

@Composable
private fun ColumnScope.SameProject(p: PendingImport, same: ExistingProject, busy: Boolean, onCommit: () -> Unit, onCancel: () -> Unit) {
    val copy = LocalAppCopy.current
    Text("같은 ${copy.project.iGa()} 기기에 있음 · ${newerLine(same.updatedAt, p.updatedAt)}", style = Cv.type.note, color = Cv.colors.sub)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Fact("기기", listOf(dayLabel(same.updatedAt), countsOf(copy.manuscript, same.chapters, same.pages).ifEmpty { "비어 있음" }).joinToString(" · "))
        Fact("파일", listOf(dayLabel(p.updatedAt), countsOf(copy.manuscript, p.chapters, p.pages).ifEmpty { "비어 있음" }).joinToString(" · "))
    }
    Buttons({ m -> SecondaryButton("취소", onCancel, m, enabled = !busy) }) { m -> PrimaryButton("사본으로 추가", onCommit, m, busy = busy, busyText = "추가하는 중") }
}

@Composable
private fun Fact(name: String, value: String?) = PropRow(name) { Text(value ?: "읽는 중", style = Cv.type.plain, color = if (value == null) Cv.colors.sub else Cv.colors.on) }

/** 접은 화면은 위아래로 가득, 펼친 화면은 오른쪽 끝에 나란히. */
@Composable
private fun Buttons(second: (@Composable (Modifier) -> Unit)? = null, main: @Composable (Modifier) -> Unit) {
    if (Cv.frame.wide) Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { second?.invoke(Modifier); main(Modifier) }
    else Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { main(Modifier.fillMaxWidth()); second?.invoke(Modifier.fillMaxWidth()) }
}
