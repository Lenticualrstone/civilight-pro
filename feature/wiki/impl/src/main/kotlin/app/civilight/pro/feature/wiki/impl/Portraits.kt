package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PortraitView

/** 문서 머리의 프로필(원). [onEdit]가 있으면 눌러서 바꾼다(편집 중). */
@Composable
internal fun HeaderPortrait(page: WikiPage, store: ProjectStore, size: Dp, onEdit: (() -> Unit)?) {
    Box {
        PortraitView(
            portrait = page.portrait,
            fallbackName = page.title,
            store = store,
            size = size,
            contentDescription = if (onEdit != null) "프로필" else null,
            modifier = Modifier
                .clip(CircleShape)
                .then(if (onEdit != null) Modifier.clickable(role = Role.Button, onClickLabel = "프로필 바꾸기", onClick = onEdit) else Modifier),
        )
        if (onEdit != null) Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Cv.colors.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Edit, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** 편집 중 머리 맨 위: 프로필 + 「프로필 바꾸기」. */
@Composable
internal fun PortraitEditRow(page: WikiPage, store: ProjectStore, onEdit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HeaderPortrait(page, store, 64.dp, onEdit)
        TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (page.portrait == null) "프로필 넣기 · 사진 또는 아이콘" else "프로필 바꾸기")
        }
    }
}
