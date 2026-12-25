package app.civilight.pro.feature.home.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.CardShape
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.tap

/** 글자를 크게 하면 나란히 둘 자리가 없다. 이 크기부터 위아래로 놓는다(시안 기기 쪽: 150%). */
internal const val BIG_TEXT = 1.5f

/**
 * 이어 쓰기 카드(메인 홈 · 펼친 프로젝트 홈). [title]이 null이면 아직 모르는 것: 같은 높이의 빈자리만 두었다가 옅게 나타난다.
 * 누르는 자리는 카드 전체이고 버튼은 그 표시일 뿐이다. [roomy] = 프로젝트 홈의 넉넉한 여백.
 */
@Composable
internal fun ResumeCard(title: String?, line: String, modifier: Modifier = Modifier, roomy: Boolean = false, action: String = "이어 쓰기", onOpen: () -> Unit) {
    val c = Cv.colors
    val shown by animateFloatAsState(if (title != null) 1f else 0f, CvMotion.appear<Float>().orSnap(), label = "이어 쓰기")
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(title ?: " ", style = Cv.type.strong.copy(fontSize = 17.sp, lineHeight = if (roomy) 28.sp else 24.sp), color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line.ifEmpty { " " }, style = Cv.type.caption.copy(lineHeight = 20.sp), color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val button: @Composable (Modifier) -> Unit = { m ->
        Box(m.heightIn(min = 48.dp).background(c.on, CircleShape).padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(action, style = Cv.type.strong, color = c.inv, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
    val card = modifier.alpha(shown).then(if (title == null) Modifier.clearAndSetSemantics {} else Modifier).fillMaxWidth()
        .background(c.fill, CardShape).tap(CardShape, onOpen, enabled = title != null).semantics { contentDescription = "${title.orEmpty()}, $action" }
        .padding(horizontal = if (roomy) 24.dp else 20.dp, vertical = if (roomy) 20.dp else 16.dp)
    if (LocalDensity.current.fontScale >= BIG_TEXT) Column(card, verticalArrangement = Arrangement.spacedBy(12.dp)) { words(Modifier.fillMaxWidth().clearAndSetSemantics {}); button(Modifier.fillMaxWidth().clearAndSetSemantics {}) }
    else Row(card, horizontalArrangement = Arrangement.spacedBy(if (roomy) 20.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f).clearAndSetSemantics {}); button(Modifier.clearAndSetSemantics {}) }
}
