package app.civilight.pro.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.initialOf
import app.civilight.pro.core.model.Portrait
import kotlinx.coroutines.withContext

/**
 * 프로필 · 커버 그림 하나: 사진 → 아이콘과 바탕색 → 이름 첫 글자. 크기는 [size](정사각)나 [modifier](16:9 커버)로 정한다.
 * 페이지의 얼굴과 프로젝트의 네모 표지는 [PageFace] · [ProjectFace]를 쓴다.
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
    val c = Cv.colors
    val image = rememberProjectImage(store, portrait?.image)
    val icon = portrait?.icon?.takeIf { image == null }
    val tone = portraitTone(portrait?.color, c)?.takeIf { image == null } ?: c.plain
    BoxWithConstraints(
        modifier.then(if (size != Dp.Unspecified) Modifier.size(size) else Modifier).clip(shape).background(tone.container)
            .then(if (selected) Modifier.border(2.dp, c.accent, shape) else if (border) Modifier.border(1.dp, c.line, shape) else Modifier)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val side = min(maxWidth, maxHeight)
        when {
            image != null -> Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            icon != null -> Icon(PortraitIcons.vector(icon), null, Modifier.size(side * 0.5f), tint = c.on)
            else -> with(LocalDensity.current) { Text(initialOf(fallbackName).ifEmpty { "?" }, style = Cv.type.strong.copy(fontSize = (side * 0.4f).toSp(), lineHeight = (side * 0.55f).toSp()), color = c.on, maxLines = 1) }
        }
    }
}

// ── 사진 읽기 ──

/** 화면에 띄웠던 그림. 파일 이름이 내용의 해시라 열쇠가 바뀌지 않는다. 메인 스레드에서만 만진다. */
private object PhotoCache {
    private const val MAX = 24 * 1024 * 1024
    private val held = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0

    private fun size(b: ImageBitmap) = b.width * b.height * 4
    /** 꺼낸 것은 맨 뒤로 옮긴다(오래 안 쓴 것부터 버린다). */
    fun get(key: String): ImageBitmap? = held.remove(key)?.also { held[key] = it }
    fun put(key: String, b: ImageBitmap) {
        held.remove(key)?.let { bytes -= size(it) }
        held[key] = b
        bytes += size(b)
        while (bytes > MAX && held.size > 1) { val old = held.keys.first(); held.remove(old)?.let { bytes -= size(it) } }
    }
}

/** 방금 저장한 그림을 바로 보이게 담아 둔다(파일을 다시 읽는 동안 비지 않게). */
internal fun keepPhoto(store: ProjectStore, path: String, image: ImageBitmap) = PhotoCache.put("${store.projectId}/$path", image)

/** 프로젝트 안의 그림. 읽는 동안과 못 읽었을 때는 null. */
@Composable
fun rememberProjectImage(store: ProjectStore?, path: String?): ImageBitmap? {
    if (store == null || path == null) return null
    val key = "${store.projectId}/$path"
    // 경로가 바뀌면 앞의 그림을 버리고 새로 읽는다.
    val image = remember(key) { mutableStateOf(PhotoCache.get(key)) }
    LaunchedEffect(key) {
        if (image.value == null) image.value = withContext(IoDispatcher) { store.loadPhoto(path) }?.also { PhotoCache.put(key, it) }
    }
    return image.value
}
