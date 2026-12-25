package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvType
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.RowCheck
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.platformFonts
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
            Section("글꼴", line = false)
            Fonts.forEachIndexed { i, f -> ChoiceRow(f.name, f.desc, settings.scriptFont == f.font, i > 0) { app.settings.setScriptFont(f.font) } }
        }
    }
}

/** 원고의 한 조각. 칸의 높이는 세 글꼴 가운데 가장 큰 것이라 글꼴을 바꿔도 아래 줄이 제자리에 있다. 바뀌는 순간의 겹침은 앱 전체의 것(`CvChangeover`)이 한다. */
@Composable
private fun Sample() {
    val fonts = platformFonts()
    val all = remember(fonts) { listOf(CvType(fonts.ui, fonts.ui), CvType(fonts.ui, fonts.serif), CvType(fonts.device, fonts.device)) }
    val now = Cv.type
    FillCard(Modifier.clearAndSetSemantics { contentDescription = "글꼴 미리 보기" }) {
        // 첫 것만 보이고 나머지는 높이만 잰다.
        Layout({ Lines(now); for (t in all) Lines(t) }, Modifier.padding(20.dp)) { ms, cons ->
            val ps = ms.map { it.measure(cons.copy(minHeight = 0)) }
            layout(cons.maxWidth, ps.maxOf { it.height }) { ps.first().place(0, 0) }
        }
    }
}

/** 장면 한 줄과 대사 하나. 원고 화면과 같은 글자 · 얼굴 · 말풍선. */
@Composable
private fun Lines(t: CvType) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val c = Cv.colors
    val tone = c.tones.first()
    Text("선실 복도.", style = t.scene, color = c.on)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Face("하늬", tone)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("하늬", style = t.caption.copy(fontWeight = t.strong.fontWeight), color = tone.name)
            Text("이건… 제 발자국이 아니에요.", Modifier.background(tone.container, Bubble).padding(horizontal = 16.dp, vertical = 8.dp), style = t.body, color = c.on)
        }
    }
}

private val Bubble = RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp)

/** 여럿 가운데 하나를 고르는 줄. 고름은 오른쪽 끝의 표시로만 — 줄의 크기와 자리는 그대로. */
@Composable
internal fun ChoiceRow(name: String, desc: String?, on: Boolean, line: Boolean, lead: (@Composable () -> Unit)? = null, more: (@Composable () -> Unit)? = null, onClick: () -> Unit) = CvRow(
    name, Modifier.semantics { selected = on }, onClick = onClick, lead = lead, desc = desc, line = line, minHeight = 64.dp, role = Role.RadioButton,
    end = { more?.invoke(); RowCheck(on) },
)
