package app.civilight.pro.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.model.CategoryIcon

/*
 * 옮기는 동안만 남겨 둔 옛 부품. 모든 화면이 새 부품으로 바뀌면 이 파일과 Segmented.kt, Theme.kt · Motion.kt의 「옛 것」 토막을 지운다.
 */

/** 옛 테마의 면 배치. 새 화면은 쓰지 않는다. */
@Immutable
data class CvSurfaces(private val map: Map<String, String> = emptyMap()) {
    fun role(part: String): String = map[part] ?: "surface"
    val topBar get() = role("topBar")
    val navigation get() = role("navigation")
    val sceneBlock get() = role("sceneBlock")
    val card get() = role("card")
    val composer get() = role("composer")
    val infoboxHeader get() = role("infoboxHeader")
}

@Immutable
data class CvShapes(val small: Dp = 16.dp, val medium: Dp = 16.dp, val large: Dp = 24.dp, val blockScene: Dp = 16.dp, val blockNote: Dp = 16.dp)

val SerifFamily: FontFamily get() = platformFonts().ui
val SansFamily: FontFamily get() = platformFonts().ui

object ScriptText {
    val dialogue get() = TextStyle(fontFamily = SansFamily, fontSize = 17.sp, lineHeight = 28.sp)
    val direction get() = TextStyle(fontFamily = SansFamily, fontSize = 15.sp, lineHeight = 24.sp)
    val scene get() = TextStyle(fontFamily = SansFamily, fontSize = 17.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
}

// ─────────────────────────── 아이콘 ───────────────────────────
object CvIcons {
    val Menu = Icons.Outlined.Menu
    val Back = Icons.AutoMirrored.Outlined.ArrowBack
    val Add = Icons.Outlined.Add
    val Close = Icons.Outlined.Close
    val Search = Icons.Outlined.Search
    val Mark = Icons.Outlined.Bookmark

    /** 분류 아이콘 키 → 그림. */
    fun category(key: String): ImageVector = when (key) {
        CategoryIcon.Person -> Icons.Outlined.Person
        CategoryIcon.Flag -> Icons.Outlined.Flag
        CategoryIcon.Shield -> Icons.Outlined.Shield
        CategoryIcon.Pin -> Icons.Outlined.Place
        CategoryIcon.Book -> Icons.Outlined.AutoStories
        "star" -> Icons.Outlined.Star
        // 사건: 모래시계(시안 16).
        CategoryIcon.Event -> Icons.Outlined.HourglassEmpty
        "pets" -> Icons.Outlined.Pets
        "diamond" -> Icons.Outlined.Diamond
        else -> Icons.AutoMirrored.Outlined.Label
    }
}

// ─────────────────────────── 위 막대 ───────────────────────────
/**
 * 화면 위 막대. [navigation]에 ≡(사이드 패널) 또는 ←. 제목은 명조.
 * 면 색은 테마 surfaceMap의 topBar.
 */
@Composable
fun CvTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val (bg, fg) = Cv.surfaceColors("topBar")
    Surface(color = bg, contentColor = fg, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .heightIn(min = 64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigation != null) navigation() else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(CvIcons.Back, contentDescription = "뒤로") }
}

@Composable
fun MenuButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(CvIcons.Menu, contentDescription = "사이드 패널 열기") }
}

// ─────────────────────────── 떠 있는 + ───────────────────────────
/** 새 문서는 어디서든 오른쪽 아래 이 버튼 하나. */
@Composable
fun CvFab(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "새 문서", extended: Boolean = false) {
    FloatingActionButton(
        onClick = onClick,
        // 떠 있는 종이: 흰 면 + 머리카락 테 + 옅은 그림자, 글자 먹. 먹 채움은 화면의 주 동작(이어 쓰기 · 보내기)에 양보한다.
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(16.dp),
        elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 3.dp, 3.dp),
        modifier = modifier.semantics { contentDescription = label }.border(1.dp, Cv.colors.hairline, RoundedCornerShape(16.dp)),
    ) {
        if (extended) Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(CvIcons.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        } else Icon(CvIcons.Add, null)
    }
}

// ─────────────────────────── 화자 아바타 ───────────────────────────
/** 인물 이름 첫 글자 원. 선택되면 바이올렛 고리. */
@Composable
fun Avatar(name: String, size: Dp = 36.dp, selected: Boolean = false, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val ring = if (selected) BorderStroke(2.dp, cs.primary) else BorderStroke(1.dp, Cv.colors.hairline)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(cs.surfaceContainer)
            .border(ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).ifEmpty { "?" },
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontSize = (size.value * 0.42f).sp),
            color = cs.onSurface,
        )
    }
}

// ─────────────────────────── 목록 행 ───────────────────────────
/** 설정 화면처럼 생긴 행: 아이콘 · 제목 · 보조 글 · 오른쪽 값. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when {
            leading != null -> leading()
            icon != null -> Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!supporting.isNullOrEmpty()) Text(
                supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

/** 묶음 제목(작은 회색 글자). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = Cv.colors.hairline)

// ─────────────────────────── 카드 ───────────────────────────
@Composable
fun CvCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit,
) {
    val (bg, fg) = Cv.surfaceColors("card")
    val shape = MaterialTheme.shapes.medium
    Surface(
        color = bg, contentColor = fg, shape = shape,
        border = BorderStroke(1.dp, Cv.colors.hairline),
        // 표면 단계: 테 + 아주 옅은 그림자 한 겹(평면 색 덩어리처럼 보이지 않게).
        shadowElevation = 1.dp,
        modifier = modifier.then(if (onClick != null) Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick) else Modifier),
    ) { Box(Modifier.padding(contentPadding)) { content() } }
}

// ─────────────────────────── 찾기 칸 ───────────────────────────
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(CvIcons.Search, null) },
        trailingIcon = if (value.isNotEmpty()) ({ IconButton(onClick = { onValueChange("") }) { Icon(CvIcons.Close, "검색어 삭제") } }) else null,
        singleLine = true,
        shape = RoundedCornerShape(999.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch() }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

// ─────────────────────────── 빈 상태 ───────────────────────────
@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) { Spacer(Modifier.height(8.dp)); action() }
    }
}

// ─────────────────────────── 저장 상태 ───────────────────────────
/** 작은 저장 상태: 저장됨 / 저장 중 / 저장 실패. */
@Composable
fun SaveStatus(state: String, modifier: Modifier = Modifier) {
    val (icon, label, color) = when (state) {
        "Saving" -> Triple(Icons.Outlined.Sync, "저장 중", MaterialTheme.colorScheme.onSurfaceVariant)
        "Failed" -> Triple(Icons.Outlined.ErrorOutline, "저장 실패", MaterialTheme.colorScheme.error)
        else -> Triple(Icons.Outlined.CloudDone, "저장됨", MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = color)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = color)
    }
}
