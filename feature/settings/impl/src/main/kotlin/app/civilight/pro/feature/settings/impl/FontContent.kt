package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.RowCheck
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.model.ScriptFont
import app.civilight.pro.core.ui.LocalAppContainer

private class FontChoice(val font: ScriptFont, val name: String, val desc: String)

/** 글꼴 셋. [ScriptFont]의 값을 쓰는 곳은 여기뿐이다. */
private val Fonts = listOf(
    FontChoice(ScriptFont.Default, "기본", "프리텐다드"),
    FontChoice(ScriptFont.Serif, "세리프", "본문만 본명조"),
    FontChoice(ScriptFont.Device, "기기 글꼴", "휴대폰에서 고른 글꼴"),
)

internal fun fontName(font: ScriptFont) = Fonts.first { it.font == font }.name

/** 글꼴: 위의 미리 보기가 고르는 즉시 함께 바뀐다. */
@Composable
internal fun FontContent() {
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Sample()
        Column(Modifier.selectableGroup()) {
            Section("글꼴")
            Fonts.forEachIndexed { i, f -> ChoiceRow(f.name, f.desc, settings.scriptFont == f.font, i > 0) { app.settings.setScriptFont(f.font) } }
        }
    }
}

/** 원고의 한 조각. 원고 화면과 같은 글자 · 같은 얼굴. */
@Composable
private fun Sample() {
    val c = Cv.colors
    val t = Cv.type
    FillCard(Modifier.clearAndSetSemantics { contentDescription = "글꼴 미리 보기" }) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("선실 복도.", style = t.scene, color = c.on)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Face("하늬", c.tones.first())
                Column {
                    Text("하늬", style = t.caption.copy(fontWeight = t.strong.fontWeight), color = c.sub)
                    Text("이건… 제 발자국이 아니에요.", style = t.body, color = c.on)
                }
            }
        }
    }
}

/** 여럿 가운데 하나를 고르는 줄. 고름은 오른쪽 끝의 표시로만 — 줄의 크기와 자리는 그대로. */
@Composable
internal fun ChoiceRow(name: String, desc: String?, on: Boolean, line: Boolean, lead: (@Composable () -> Unit)? = null, more: (@Composable () -> Unit)? = null, onClick: () -> Unit) = CvRow(
    name, Modifier.semantics { selected = on }, onClick = onClick, lead = lead, desc = desc, line = line, minHeight = 64.dp, role = Role.RadioButton,
    end = { more?.invoke(); RowCheck(on) },
)
