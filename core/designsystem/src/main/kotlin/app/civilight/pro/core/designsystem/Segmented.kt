package app.civilight.pro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 고르기 막대(시안 「조용한 잉크」의 seg): 회색 홈 위에 고른 칸만 **온전한 알약**으로 떠 있다.
 * 색은 먹 · 종이 · 회색뿐(보라 없음). Material 분할 버튼은 고른 칸이 반쪽 캡슐 + 색 틴트라 쓰지 않는다.
 *
 * @param itemHeight 칸 높이. 바깥 홈은 위아래 3dp씩 더해진다(48dp 이상이면 터치 기준 충족).
 * @param enabled false면 흐리게 보이고 누를 수 없다(고른 칸은 그대로 보임 — 예: 서리유리를 고를 때만 켜지는 세기).
 * @param label 화면 읽기에 들릴 묶음 이름(선택).
 */
@Composable
fun CvSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 42.dp,
    enabled: Boolean = true,
    label: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .then(if (enabled) Modifier else Modifier.alpha(0.38f))
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .clip(CircleShape)
            .background(cs.surfaceContainer)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selectedIndex
            Surface(
                shape = CircleShape,
                color = if (on) cs.surface else Color.Transparent,
                contentColor = if (on) cs.onSurface else cs.onSurfaceVariant,
                border = if (on) BorderStroke(1.dp, Cv.colors.hairline) else null,
                shadowElevation = if (on) 1.dp else 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = itemHeight)
                    .clip(CircleShape)
                    .selectable(selected = on, enabled = enabled, role = Role.Tab, onClick = { onSelect(i) }),
            ) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
