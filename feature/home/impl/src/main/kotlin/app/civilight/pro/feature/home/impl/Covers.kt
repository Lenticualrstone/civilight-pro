package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.PortraitEditorSheet
import app.civilight.pro.core.ui.PortraitUse
import app.civilight.pro.core.ui.PortraitView
import app.civilight.pro.core.ui.shape
import kotlinx.coroutines.launch

/**
 * 서재의 프로젝트 표지(16:9). 사진 표지일 때만 프로젝트 저장소를 연다(여는 것은 디스크를 읽으므로).
 * [store]를 이미 가지고 있으면 넘긴다.
 */
@Composable
internal fun CoverThumb(meta: ProjectMeta, modifier: Modifier, store: ProjectStore? = null, corner: Dp = 8.dp, contentDescription: String? = null) {
    val app = LocalAppContainer.current
    val s = store ?: if (meta.cover?.image != null) remember(meta.id) { app.projects.open(meta.id) } else null
    PortraitView(
        portrait = meta.cover,
        fallbackName = meta.title,
        store = s,
        modifier = modifier.aspectRatio(PortraitUse.Cover.aspect),
        shape = RoundedCornerShape(corner),
        contentDescription = contentDescription,
    )
}

/** 개요 머리의 표지: 누르면 표지 고르기(사진 · 아이콘). 읽기 전용이면 보기만. */
@Composable
internal fun OverviewCover(meta: ProjectMeta, store: ProjectStore, editable: Boolean, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(modifier) {
        CoverThumb(
            meta, store = store, corner = 10.dp, contentDescription = "표지",
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (editable) Modifier.clickable(role = Role.Button, onClickLabel = "표지 바꾸기") { editing = true }
                    else Modifier,
                ),
        )
        if (editable) Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Cv.colors.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Edit, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (editing) PortraitEditorSheet(
        current = meta.cover,
        fallbackName = meta.title,
        store = store,
        use = PortraitUse.Cover,
        onDismiss = { editing = false },
        onSave = { p ->
            editing = false
            scope.launch { store.updateMeta { it.copy(cover = p) } }
        },
    )
}

/** 문서 행 앞 그림: 프로필이 있으면 그것, 없으면 첫 글자 표(모양은 분류로). */
@Composable
internal fun PageThumb(page: WikiPage, category: Category, store: ProjectStore?, size: Dp = 40.dp) {
    val portrait = page.portrait
    if (portrait == null || store == null) {
        Monogram(page.title, monoShapeOf(category.id), size)
        return
    }
    PortraitView(
        portrait = portrait,
        fallbackName = page.title,
        store = store,
        size = size,
        shape = if (category.id == Category.Character) PortraitUse.Profile.shape() else RoundedCornerShape(10.dp),
    )
}
