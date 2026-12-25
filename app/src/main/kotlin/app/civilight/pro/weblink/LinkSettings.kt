package app.civilight.pro.weblink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.dayLabel

/** 설정 › 웹 연결의 속. 설정에 남는 것은 방법 · 권한 · 기억한 컴퓨터뿐이고, 연결은 어디서든 한다. 좌우 여백과 스크롤은 부르는 화면이 정한다. */
@Composable
internal fun LinkSettings(door: AppLinkDoor) {
    val copy = LocalAppCopy.current
    val near = door.nearby
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (Cv.frame.wide) 20.dp else 16.dp)) {
        FillCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Line(Ic.Globe, "연결 방법", "같은 와이파이부터 · 안 되면 모바일 데이터")
                // Android 16까지는 이 권한이 없고, 묻지 않아도 같은 와이파이로 이어진다.
                if (near.exists) {
                    if (near.granted) Line(Ic.Link, "「주변 기기」 권한", "허용됨 · 같은 와이파이로 연결")
                    else Line(Ic.Link, "「주변 기기」 권한", "없으면 모바일 데이터만 사용", "켜기", "주변 기기 권한 켜기", near::turnOn)
                }
                Line(Ic.Lock, copy.hiddenProject, "웹에서 안 보임 · 연결한 뒤 막대를 눌러 열기")
            }
        }
        SecondaryButton(door.title, door::start, Modifier.fillMaxWidth(), Ic.Globe)
        Text("메인 홈의 위 막대와 ${copy.project}의 더 보기에서도 연결", style = Cv.type.note, color = Cv.colors.sub)
        if (door.flow.kept.isNotEmpty()) Kept(door)
    }
}

/** 기억한 컴퓨터: 이름 · 마지막으로 이은 날 · 「지우기」. 하나도 없으면 묶음째 그리지 않는다. */
@Composable
private fun Kept(door: AppLinkDoor) = Column {
    val confirm = LocalConfirm.current
    val flow = door.flow
    Section("기억한 컴퓨터")
    flow.kept.forEachIndexed { i, x ->
        val name = browserName(x.name)
        val on = door.live && flow.status.kept == x.id
        CvRow(name, lead = { RowIcon(Ic.Globe) }, desc = if (on) "연결됨" else "마지막 연결 · ${dayLabel(x.lastUsed)}", line = i > 0, end = {
            RowAction("지우기", {
                confirm.ask("「$name」 지우기", if (on) "지금 연결은 그대로 · 다음부터 QR 스캔" else "다음부터 QR 스캔", "지우기", danger = true) { flow.forget(x.id) }
            }, description = "$name 지우기")
        })
    }
}

@Composable
private fun Line(icon: ImageVector, name: String, desc: String, action: String? = null, label: String? = null, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RowIcon(icon)
        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
            Text(name, style = Cv.type.item, color = Cv.colors.on)
            Text(desc, style = Cv.type.caption, color = Cv.colors.sub)
        }
        if (action != null) RowAction(action, onClick, description = label)
    }
}
