package app.civilight.pro.feature.settings.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.brand.AppIcon
import app.civilight.pro.core.brand.AppIconImage
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalFlusher
import app.civilight.pro.core.ui.ro

/** 앱 아이콘 아홉. 바꾸면 시스템이 앱을 닫으므로 먼저 묻고, 쓰던 글을 저장한 뒤 바꾼다. */
@Composable
internal fun AppIconContent() {
    val app = LocalAppContainer.current
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    val flusher = LocalFlusher.current
    val turn = rememberAppIconTurn()
    val settings by app.settings.settings.collectAsState()
    val now = AppIcons.byId(settings.appIcon)

    fun ask(target: AppIcon) = confirm.ask(
        "「${target.label}」${target.label.ro().removePrefix(target.label)} 변경", "앱이 닫힘 · 쓴 글은 저장됨 · 홈 화면에는 몇 초 뒤 표시", "변경",
        lead = { AppIconImage(target.id, Modifier.size(48.dp)) },
    ) {
        flusher.flush()
        // 바꾸는 순간 앱이 닫히므로 설정을 먼저 적는다. 별칭이 바뀌지 않았으면 되돌린다.
        app.settings.setAppIcon(target.id)
        if (turn?.invoke(now, target) != true) {
            app.settings.setAppIcon(now.id)
            notice.show("앱 아이콘을 바꾸지 못함 · 다시 시도")
        }
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppIcons.All.chunked(COLUMNS).forEach { row ->
            Row {
                for (icon in row) IconCell(icon, icon == now, Modifier.weight(1f)) { if (icon != now) ask(icon) }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val COLUMNS = 3

/** 아이콘 한 칸. 고른 것은 둘레의 고리로만 — 크기와 자리는 그대로. */
@Composable
private fun IconCell(icon: AppIcon, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Cv.colors
    val ring by animateFloatAsState(if (on) 1f else 0f, tween<Float>(CvMotion.IN).orSnap(), label = "고른 아이콘")
    Column(
        modifier.tap(RoundedCornerShape(16.dp), onClick, role = Role.RadioButton).semantics { selected = on }.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIconImage(icon.id, Modifier.size(64.dp).drawBehind {
            // 테두리는 그림 바깥 1, 고른 고리는 바깥 3–5.
            if (ring < 1f) drawCircle(c.edge, size.minDimension / 2f + 0.5.dp.toPx(), alpha = 1f - ring, style = Stroke(1.dp.toPx()))
            if (ring > 0f) drawCircle(c.accent, size.minDimension / 2f + 4.dp.toPx(), alpha = ring, style = Stroke(2.dp.toPx()))
        })
        Text(
            remember(icon) { whole(icon.label) },
            Modifier.fillMaxWidth().heightIn(min = with(LocalDensity.current) { 36.sp.toDp() }).clearAndSetSemantics { text = AnnotatedString(icon.label) },
            style = Cv.type.caption, color = c.on, textAlign = TextAlign.Center,
        )
    }
}

/** 좁은 칸에서 「불꽃」이 「불 / 꽃」으로 갈라지지 않게 낱말의 글자를 붙여 둔다. */
private fun whole(label: String) = label.split(' ').joinToString(" ") { it.toList().joinToString("\u2060") }
