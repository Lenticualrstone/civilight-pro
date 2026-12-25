package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.Draft
import app.civilight.pro.core.data.SessionStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvField
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.RoundAction
import app.civilight.pro.core.designsystem.noticeAbove
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.ui.LocalPaperBottom

/** 메모 입력란에 쓰던 글. 글자마다 세션에 두어 앱이 꺼져도 남는다. */
@Stable
internal class NotePen(private val session: SessionStore) {
    var input by mutableStateOf(session.draft(KEY).let { d -> TextFieldValue(d?.text.orEmpty(), TextRange((d?.cursor ?: 0).coerceIn(0, d?.text?.length ?: 0))) })
        private set
    var focused by mutableStateOf(false)
    val blank get() = input.text.isBlank()

    fun onInput(v: TextFieldValue) {
        input = v
        session.setDraft(KEY, if (v.text.isEmpty()) null else Draft(v.text, cursor = v.selection.end))
    }

    fun clear() = onInput(TextFieldValue())

    private companion object { const val KEY = "notes" }
}

@Composable
internal fun rememberNotePen(session: SessionStore): NotePen = remember(session) { NotePen(session) }

/** 「메모 추가」 막대. Enter나 버튼으로 저장, Shift + Enter는 줄바꿈. 저장해도 커서는 그대로라 이어서 적는다. */
@Composable
internal fun NoteBar(pen: NotePen, modifier: Modifier = Modifier, onSave: () -> Unit) {
    val save = { if (!pen.blank) onSave() }
    val gap = if (Cv.frame.short) 8.dp else 16.dp
    // 웹 연결 막대가 떠 있으면 그 위에. 자판이 올라오면 자판 위에(둘 가운데 높은 쪽).
    val bottom = WindowInsets.ime.union(WindowInsets.navigationBars).union(WindowInsets(bottom = LocalPaperBottom.current))
    Row(
        modifier.fillMaxWidth().noticeAbove().windowInsetsPadding(bottom).page().padding(vertical = gap).onPreviewKeyEvent { e ->
            if ((e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isShiftPressed) { if (e.type == KeyEventType.KeyDown) save(); true } else false
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom,
    ) {
        CvField(
            pen.input, pen::onInput, "메모 추가", Modifier.weight(1f).onFocusChanged { pen.focused = it.hasFocus }, maxLines = if (Cv.frame.short) 2 else 5,
            options = KeyboardOptions(imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { save() }),
        )
        RoundAction(Ic.Send, "메모 저장", save, enabled = !pen.blank)
    }
}
