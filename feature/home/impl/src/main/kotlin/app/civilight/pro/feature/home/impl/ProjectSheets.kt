package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.LabeledField
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.ui.ButtonRise
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.RisingButton
import app.civilight.pro.core.ui.risesInto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 새 프로젝트: 이름 하나면 된다. 만들면 [onCreated]에 새 프로젝트 id. [rise] = 빈 화면의 버튼이 「만들기」로 이어질 때. */
@Composable
internal fun NewProjectSheet(open: Boolean, onDismiss: () -> Unit, rise: ButtonRise? = null, onCreated: (projectId: String) -> Unit) {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    if (rise != null) RisingButton(rise, open, "만들기", enabled = false)
    CvSheet(open, { if (!busy) onDismiss() }, "새 ${LocalAppCopy.current.project}") {
        NameForm("", "", true, "만들기", busy, rise = rise) { title, logline ->
            // 닫히는 동안 자판의 「완료」로 하나 더 만들지 않게.
            if (busy || !open) return@NameForm
            busy = true
            scope.launch {
                try {
                    val made = app.projects.create(title, logline)
                    rise?.done()
                    onDismiss(); onCreated(made.id)
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    notice.show(if (app.webEdit.active.value != null) WEB_LOCKED else "만들지 못함 · 저장 공간 확인")
                } finally { busy = false }
            }
        }
    }
}

/** 이름(과 소개) 고치기. [logline]이 null이면 이름만. [required]가 false면 비울 수 있다(장 이름). */
@Composable
internal fun RenameSheet(
    open: Boolean, title: String, logline: String?, onDismiss: () -> Unit, name: String = if (logline == null) "이름 변경" else "이름과 소개", required: Boolean = true, onSave: (title: String, logline: String?) -> Unit,
) = CvSheet(open, onDismiss, name) {
        NameForm(title, logline.orEmpty(), logline != null, "저장", false, required) { t, l -> onDismiss(); onSave(t, if (logline == null) null else l) }
    }

@Composable
private fun NameForm(title: String, logline: String, withLogline: Boolean, action: String, busy: Boolean, required: Boolean = true, rise: ButtonRise? = null, onDone: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(title) }
    var intro by rememberSaveable { mutableStateOf(logline) }
    val focus = remember { FocusRequester() }
    // 시트가 올라오는 도중에 키보드가 뜨면 시트가 두 번 움직인다.
    LaunchedEffect(Unit) { delay(180); runCatching { focus.requestFocus() } }
    val ready = !required || name.isNotBlank()
    fun done() { if (ready && !busy) onDone(name.trim(), intro.trim()) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LabeledField("이름") {
            CvField(
                name, { name = it }, "이름", Modifier.focusRequester(focus),
                options = KeyboardOptions(imeAction = if (withLogline) ImeAction.Next else ImeAction.Done), actions = KeyboardActions(onDone = { done() }),
            )
        }
        if (withLogline) LabeledField("한 줄 소개 (선택)") {
            CvField(intro, { intro = it }, "한 줄 소개", placeholder = "예: 등대선 견습 항해사의 첫 항해", options = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { done() }))
        }
        if (Cv.frame.wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { PrimaryButton(action, { done() }, enabled = ready, busy = busy) }
        else PrimaryButton(action, { done() }, Modifier.fillMaxWidth().risesInto(rise), enabled = ready, busy = busy)
    }
}

internal const val WEB_LOCKED = "웹에서 편집 중 · 연결을 끊은 뒤 가능"
internal const val READ_ONLY = "읽기 전용 · 바꾸지 않음"
