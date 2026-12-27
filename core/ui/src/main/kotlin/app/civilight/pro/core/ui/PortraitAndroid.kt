package app.civilight.pro.core.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.data.saveImage
import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.civilight.pro.core.data.ProjectStore
import java.io.File
import kotlinx.coroutines.CancellationException

// 프로필 · 자르기 · 스포이트에서 기기마다 다른 것: 그림 파일을 읽고 쓰는 일뿐. 나머지는 모두 공통 파일에 있다.

/** 자른 그림을 프로젝트에 저장하고 그 경로를 돌려준다. 저장하지 못하면 null. */
internal suspend fun ProjectStore.savePhoto(image: ImageBitmap, maxEdge: Int): String? = try {
    saveImage(image.asAndroidBitmap(), maxEdge)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/** 프로젝트 안의 그림(긴 변 2048까지). 없거나 못 읽으면 null. 메인 스레드에서 부르지 않는다. */
internal fun ProjectStore.loadPhoto(path: String): ImageBitmap? = imageFile(path)?.let(EyedropperImages::fromFile)

/** 그림 파일을 읽는다. [step] = 짧은 변이 이보다 작아지지 않는 데까지 줄여도 됨([PHOTO_FULL] = 긴 변 2048까지 그대로). 못 읽으면 null. */
internal fun readPhoto(file: File, step: Int): ImageBitmap? = runCatching { PhotoDecode.decodeFile(file, step)?.asImageBitmap() }.getOrNull()

/** 그림 파일의 크기. 머리만 읽는다. */
internal fun photoSize(file: File): IntSize? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, o)
    return if (o.outWidth > 0 && o.outHeight > 0) IntSize(o.outWidth, o.outHeight) else null
}

/** 스포이트에 넣을 사진 읽기(메인 스레드에서 부르지 않는다). 사진은 저장하지 않는다. */
object EyedropperImages {
    /** 기기 사진(시스템 사진 선택기로 받은 주소). EXIF 방향을 반영하고 긴 변 2048까지. */
    fun fromUri(context: Context, uri: Uri): ImageBitmap? = runCatching { PhotoDecode.decode(context, uri)?.asImageBitmap() }.getOrNull()

    /** 프로젝트 안의 사진 파일([ProjectStore.imageFile]). 긴 변 2048까지. */
    fun fromFile(file: File): ImageBitmap? = runCatching { PhotoDecode.decodeFile(file)?.asImageBitmap() }.getOrNull()
}
