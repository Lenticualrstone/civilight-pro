package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.ColorRoles
import app.civilight.pro.core.model.ThemeTokens

/**
 * 테마 카드: 작은 실제 색 미리보기(라이트 | 다크) + 이름 + 보조 글. 고른 카드 = 바이올렛 테 + 체크.
 * 불러온 테마는 오른쪽 위에 「지우기」(누르면 확인 대화상자는 부르는 쪽이 띄운다).
 */
@Composable
internal fun ThemeCard(
    theme: ThemeTokens,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val sub = when {
        theme.isDefault && theme.builtin -> "기본"
        !theme.builtin -> "불러온 테마"
        else -> ""
    }
    Surface(
        color = cs.surface,
        contentColor = cs.onSurface,
        shape = shape,
        border = if (selected) BorderStroke(2.dp, cs.primary) else BorderStroke(1.dp, Cv.colors.hairline),
        modifier = modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 체크는 미리보기 오른쪽 위에 얹어 이름 줄을 넓게 둔다(커버 화면에서 지우기 버튼과 함께 있어도 이름이 보이게).
            Box {
                ThemePreview(theme)
                if (selected) Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(cs.surface),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.CheckCircle, contentDescription = "선택한 테마", tint = cs.primary, modifier = Modifier.size(22.dp)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(theme.nameKo, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                }
                if (onDelete != null) IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = "「${theme.nameKo}」 테마 삭제", tint = cs.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * 테마 토큰에서 바로 읽은 견본(지금 앱 테마와 상관없이 그 테마의 색).
 * 반대 색 띠는 원래 장면 블록 · 사이드 패널에만 쓰지만, 여기서는 그 테마가 어떤 띠를 쓰는지 보여 주는 견본이라 예외.
 */
@Composable
private fun ThemePreview(theme: ThemeTokens) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, Cv.colors.hairline, RoundedCornerShape(10.dp))
            .clearAndSetSemantics { },
    ) {
        SchemeSwatch(theme.light, Modifier.weight(1f))
        SchemeSwatch(theme.dark, Modifier.weight(1f))
    }
}

private fun c(v: Long) = Color(v.toInt())

@Composable
private fun SchemeSwatch(roles: ColorRoles, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight().background(c(roles.background)).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 면(카드) 위에 동작 색(바이올렛 자리)과 표식 색(금색 자리) 점.
        Row(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(5.dp))
                .background(c(roles.surface))
                .border(1.dp, c(roles.outlineVariant), RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(c(roles.primary)))
            Box(Modifier.size(9.dp).clip(CircleShape).background(c(roles.tertiary)))
            Spacer(Modifier.weight(1f))
        }
        // 반대 색 띠.
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(3.dp)).background(c(roles.inverseSurface)))
    }
}
