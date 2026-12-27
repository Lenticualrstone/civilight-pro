package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.data.ProjectStore
import java.io.File
import kotlinx.coroutines.withContext

// ── 사진 읽기 ──

/** 그림을 푸는 크기의 단계(짧은 변, px). 작은 얼굴 하나에 큰 사진 하나를 통째로 풀지 않게. [PHOTO_FULL] = 줄이지 않은 것. */
private val Steps = listOf(128, 256, 512)
internal const val PHOTO_FULL = Int.MAX_VALUE

/** 화면에 [shown]px로 보일 그림을 풀 단계: 흐려지지 않게 1.5배가 들어가는 가장 작은 것. 0이면 [PHOTO_FULL]. */
internal fun photoStep(shown: Int): Int = if (shown <= 0) PHOTO_FULL else Steps.firstOrNull { it * 2 >= shown * 3 } ?: PHOTO_FULL

/** 화면에 띄웠던 그림, 단계마다 하나씩. 파일 이름이 내용의 해시라 열쇠가 바뀌지 않는다. 메인 스레드에서만 만진다. */
private object PhotoCache {
    private const val MAX = 24 * 1024 * 1024
    private val held = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0

    private fun size(b: ImageBitmap) = b.width * b.height * 4
    /** 꺼낸 것은 맨 뒤로 옮긴다(오래 안 쓴 것부터 버린다). */
    private fun get(key: String): ImageBitmap? = held.remove(key)?.also { held[key] = it }
    private fun key(photo: String, step: Int) = if (step == PHOTO_FULL) photo else "$photo@$step"

    /** [step]이나 그보다 큰 것. */
    fun enough(photo: String, step: Int): ImageBitmap? = (Steps + PHOTO_FULL).firstNotNullOfOrNull { if (it >= step) get(key(photo, it)) else null }
    /** 큰 것이 올 때까지 늘려 보일, 가진 것 가운데 가장 큰 것. */
    fun any(photo: String): ImageBitmap? = (listOf(PHOTO_FULL) + Steps.reversed()).firstNotNullOfOrNull { get(key(photo, it)) }

    fun put(photo: String, step: Int, b: ImageBitmap) {
        val key = key(photo, step)
        held.remove(key)?.let { bytes -= size(it) }
        held[key] = b
        bytes += size(b)
        while (bytes > MAX && held.size > 1) { val old = held.keys.first(); held.remove(old)?.let { bytes -= size(it) } }
    }
}

/** 방금 저장한 그림을 바로 보이게 담아 둔다(파일을 다시 읽는 동안 비지 않게). */
internal fun keepPhoto(store: ProjectStore, path: String, image: ImageBitmap) = PhotoCache.put("${store.projectId}/$path", PHOTO_FULL, image)

/** 한 번 읽은 그림의 비율(가로 ÷ 세로). 파일 이름이 내용의 해시라 바뀌지 않는다. 메인 스레드에서만 만진다. */
private val ratios = HashMap<String, Float>()

/** 그림의 비율. 파일의 머리만 바로 읽어, 그림을 푸는 동안에도 같은 높이의 자리를 비워 둘 수 있게 한다. 없거나 못 읽으면 null. */
@Composable
fun rememberImageRatio(store: ProjectStore, path: String?): Float? = remember(store.projectId, path) {
    if (path == null) return@remember null
    val key = "${store.projectId}/$path"
    ratios[key] ?: store.imageFile(path)?.let(::photoSize)?.let { it.width.toFloat() / it.height }?.also { ratios[key] = it }
}

/** 프로젝트 안의 그림. 읽는 동안과 못 읽었을 때는 null. [shown] = 보일 크기(px, 짧은 변) — 작은 얼굴과 표지는 그만큼만 푼다. 0이면 원래 크기. */
@Composable
fun rememberProjectImage(store: ProjectStore?, path: String?, shown: Int = 0): ImageBitmap? =
    if (store == null || path == null) null else rememberPhoto("${store.projectId}/$path", shown) { store.imageFile(path) }

/** 저장소를 열지 않고 프로젝트 안의 그림을 보인다(목록의 표지처럼 여러 프로젝트의 것을 함께 그릴 때). 나머지는 위와 같다. */
@Composable
fun rememberProjectImage(projectId: String?, path: String?, shown: Int = 0): ImageBitmap? {
    if (projectId == null || path == null) return null
    val projects = LocalAppContainer.current.projects
    return rememberPhoto("$projectId/$path", shown) { projects.imageFile(projectId, path) }
}

@Composable
private fun rememberPhoto(photo: String, shown: Int, file: () -> File?): ImageBitmap? {
    val step = photoStep(shown)
    // 경로가 바뀌면 앞의 그림을 버리고 새로 읽는다. 같은 그림의 작은 것이 있으면 큰 것이 올 때까지 그것을 늘려 보인다.
    val image = remember(photo, step) { mutableStateOf(PhotoCache.enough(photo, step) ?: PhotoCache.any(photo)) }
    LaunchedEffect(photo, step) {
        PhotoCache.enough(photo, step)?.let { image.value = it; return@LaunchedEffect }
        withContext(IoDispatcher) { file()?.let { readPhoto(it, step) } }?.let { PhotoCache.put(photo, step, it); image.value = it }
    }
    return image.value
}
