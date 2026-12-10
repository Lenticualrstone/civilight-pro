package app.civilight.pro.core.ui

import android.graphics.BitmapFactory
import app.civilight.pro.core.data.IoDispatcher
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Anchor
import androidx.compose.material.icons.outlined.Castle
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.model.PortraitColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 표지 · 프로필 그림 하나.
 * 그리는 순서: ① 사진([Portrait.image]) ② 아이콘 + 바탕색 ③ 이름 첫 글자([fallbackName], [app.civilight.pro.core.designsystem.Avatar]와 같은 모양).
 *
 * - 크기는 [size](정사각) 또는 [modifier](표지처럼 16:9)로 정한다.
 * - [selected]면 바이올렛 고리(화자 고르기 등 「선택」에만).
 * - 사진은 메인 스레드 밖에서 읽고, 작은 LRU 메모리 캐시에 둔다.
 */
@Composable
fun PortraitView(
    portrait: Portrait?,
    fallbackName: String,
    store: ProjectStore?,
    modifier: Modifier = Modifier,
    size: Dp = Dp.Unspecified,
    shape: Shape = CircleShape,
    selected: Boolean = false,
    border: Boolean = true,
    contentDescription: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val image = rememberPortraitImage(store, portrait?.image)
    val icon = portrait?.icon?.takeIf { image == null }
    val (bg, fg) = if (icon != null) PortraitPalette.colors(portrait?.color) else cs.surfaceContainer to cs.onSurface
    val ring = when {
        selected -> BorderStroke(2.dp, Cv.colors.accent)
        border -> BorderStroke(1.dp, Cv.colors.hairline)
        else -> null
    }
    BoxWithConstraints(
        modifier
            .then(if (size != Dp.Unspecified) Modifier.size(size) else Modifier)
            .clip(shape)
            .background(bg)
            .then(if (ring != null) Modifier.border(ring, shape) else Modifier)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val side = min(maxWidth, maxHeight)
        when {
            image != null -> Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            icon != null -> Icon(PortraitIcons.vector(icon), null, Modifier.size(side * 0.55f), tint = fg)
            else -> Text(
                fallbackName.trim().take(1).ifEmpty { "?" },
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontSize = (side.value * 0.42f).sp),
                color = fg,
            )
        }
    }
}

// ─────────────────────────── 사진 읽기 · 캐시 ───────────────────────────

/** 경로 → 그림. 파일 이름이 내용의 해시라 키가 바뀌지 않는다. 바이트 수로 상한(24MB). */
private object PortraitCache {
    private const val MAX_BYTES = 24L * 1024 * 1024
    private val map = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0L
    private fun sizeOf(v: ImageBitmap) = v.width.toLong() * v.height * 4

    fun get(key: String): ImageBitmap? = map.remove(key)?.also { map[key] = it }

    fun put(key: String, value: ImageBitmap) {
        map.remove(key)?.let { bytes -= sizeOf(it) }
        map[key] = value
        bytes += sizeOf(value)
        while (bytes > MAX_BYTES && map.size > 1) {
            val oldest = map.keys.first()
            map.remove(oldest)?.let { bytes -= sizeOf(it) }
        }
    }
}

/** 프로젝트 `media/` 그림을 읽는다(캐시 공유). 위키 이미지 블록도 쓴다. */
@Composable
fun rememberProjectImage(store: ProjectStore?, path: String?): ImageBitmap? = rememberPortraitImage(store, path)

@Composable
private fun rememberPortraitImage(store: ProjectStore?, path: String?): ImageBitmap? {
    if (store == null || path == null) return null
    val key = "${store.projectId}/$path"
    // 경로가 바뀌면(화자 전환 · 새 사진) 이전 그림을 버리고 새로 읽는다.
    val image = remember(key) { mutableStateOf(PortraitCache.get(key)) }
    LaunchedEffect(key) {
        if (image.value != null) return@LaunchedEffect
        image.value = withContext(IoDispatcher) {
            runCatching {
                store.imageBytes(path)?.let { decodePhoto(it, 4096) }
            }.getOrNull()?.also { PortraitCache.put(key, it) }
        }
    }
    return image.value
}

// ─────────────────────────── 아이콘 · 색 ───────────────────────────

/** 표지 · 프로필 아이콘. 분류 아이콘([CategoryIcon.All]) + 세계관에 자주 쓰는 몇 개. */
object PortraitIcons {
    private val Extra: List<Pair<String, ImageVector>> = listOf(
        "castle" to Icons.Outlined.Castle,
        "forest" to Icons.Outlined.Forest,
        "anchor" to Icons.Outlined.Anchor,
        "sun" to Icons.Outlined.WbSunny,
        "moon" to Icons.Outlined.NightsStay,
        "flame" to Icons.Outlined.LocalFireDepartment,
        "music" to Icons.Outlined.MusicNote,
        "key" to Icons.Outlined.Key,
    )

    val All: List<String> = CategoryIcon.All + Extra.map { it.first }

    fun vector(key: String): ImageVector = Extra.firstOrNull { it.first == key }?.second ?: CvIcons.category(key)

    /** TalkBack용 이름. */
    fun label(key: String): String = when (key) {
        CategoryIcon.Person -> "사람"
        CategoryIcon.Flag -> "깃발"
        CategoryIcon.Shield -> "방패"
        CategoryIcon.Pin -> "장소"
        CategoryIcon.Book -> "책"
        CategoryIcon.Generic -> "라벨"
        "star" -> "별"
        "event" -> "달력"
        "pets" -> "발자국"
        "diamond" -> "보석"
        "castle" -> "성"
        "forest" -> "숲"
        "anchor" -> "닻"
        "sun" -> "해"
        "moon" -> "달"
        "flame" -> "불꽃"
        "music" -> "음표"
        "key" -> "열쇠"
        else -> key
    }
}

/**
 * 아이콘 바탕색: 채도가 낮은 먹 · 옅은 톤만(「조용한 잉크」).
 * 라이트는 옅은 바탕 + 짙은 글자, 다크는 짙은 바탕 + 옅은 글자.
 * 먹(ink)은 테마의 반전 면(inverseSurface)을 쓴다.
 */
object PortraitPalette {
    val All: List<String> = PortraitColor.All

    private class Tone(val lightBg: Long, val lightFg: Long, val darkBg: Long, val darkFg: Long)

    private val tones = mapOf(
        "violet" to Tone(0xFFE9E5F1, 0xFF4A4262, 0xFF37323F, 0xFFD8D0E8),
        "plum" to Tone(0xFFEEE3EA, 0xFF573B4B, 0xFF3D3038, 0xFFE3D0DB),
        "rose" to Tone(0xFFF1E4E2, 0xFF64403B, 0xFF41302E, 0xFFE8D0CC),
        "amber" to Tone(0xFFF0E9DA, 0xFF5A4827, 0xFF3D3628, 0xFFE2D5B8),
        "olive" to Tone(0xFFE7E9DC, 0xFF484E31, 0xFF34372B, 0xFFD3D8C0),
        "teal" to Tone(0xFFDFE9E6, 0xFF2F4E49, 0xFF2B3836, 0xFFC5D9D4),
        "slate" to Tone(0xFFE2E5EA, 0xFF3C4552, 0xFF30343B, 0xFFCDD3DB),
    )

    /** (바탕, 글자). 모르는 키 · null은 먹. */
    @Composable
    fun colors(key: String?): Pair<Color, Color> {
        val cs = MaterialTheme.colorScheme
        val t = tones[key] ?: return cs.inverseSurface to cs.inverseOnSurface
        return if (Cv.colors.dark) Color(t.darkBg) to Color(t.darkFg) else Color(t.lightBg) to Color(t.lightFg)
    }

    /** TalkBack용 이름. */
    fun label(key: String): String = when (key) {
        "ink" -> "먹"
        "violet" -> "보라"
        "plum" -> "자두"
        "rose" -> "장미"
        "amber" -> "호박"
        "olive" -> "올리브"
        "teal" -> "청록"
        "slate" -> "청회색"
        else -> key
    }
}
