package app.civilight.pro.core.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntSize
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.jvm.readBytes
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.EncodedOrigin
import org.jetbrains.skia.Image
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/* PortraitAndroid.kt · PhotoDecode의 웹 짝: 그림 바이트를 읽고 WEBP로 굳힌다(Skia). 파일은 브라우저 안에서만 다룬다. */

/** 앱의 MediaFiles.QUALITY와 같다. */
private const val QUALITY = 85

/** 자른 그림을 프로젝트에 저장하고 그 경로를 돌려준다. 저장하지 못하면 null. */
internal suspend fun ProjectStore.savePhoto(image: ImageBitmap, maxEdge: Int): String? = try {
    // 앱과 같은 형식(.webp)으로만 저장한다. 굳히지 못하면 다른 형식으로 바꿔 적지 않는다.
    Image.makeFromBitmap(image.asSkiaBitmap()).fit(maxEdge).encodeToData(EncodedImageFormat.WEBP, QUALITY)?.bytes?.let { saveImageBytes(it) }
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}

/** 프로젝트 안의 그림(긴 변 2048까지). 없거나 못 읽으면 null. */
internal fun ProjectStore.loadPhoto(path: String): ImageBitmap? = imageFile(path)?.let { f -> decodePhoto(f.readBytes()) }

/** 그림 파일을 읽는다. [step] = 짧은 변이 이보다 작아지지 않는 데까지 줄여도 됨([PHOTO_FULL] = 긴 변 2048까지 그대로). 못 읽으면 null. */
internal fun readPhoto(file: File, step: Int): ImageBitmap? = runCatching { decodePhoto(file.readBytes())?.halved(step) }.getOrNull()

/** 그림 파일의 크기. 머리만 읽는다. */
internal fun photoSize(file: File): IntSize? = runCatching {
    val codec = Codec.makeFromData(Data.makeFromBytes(file.readBytes()))
    try { IntSize(codec.width, codec.height).takeIf { it.width > 0 && it.height > 0 } } finally { codec.close() }
}.getOrNull()

private fun ImageBitmap.halved(step: Int): ImageBitmap {
    var k = 1
    while (minOf(width, height) / 2 / k >= step) k *= 2
    return if (k == 1) this else Image.makeFromBitmap(asSkiaBitmap()).fit(maxOf(width, height) / k).toComposeImageBitmap()
}

/** 그림 바이트 → 화면 그림. 긴 변이 [maxEdge]를 넘으면 줄이고 EXIF 방향을 반영한다. 못 읽으면 null. */
fun decodePhoto(bytes: ByteArray, maxEdge: Int = 2048): ImageBitmap? = runCatching {
    val codec = Codec.makeFromData(Data.makeFromBytes(bytes))
    val origin = try { codec.encodedOrigin } finally { codec.close() }
    Image.makeFromEncoded(bytes).fit(maxEdge).turned(origin).toComposeImageBitmap()
}.getOrNull()

/** 긴 변을 [maxEdge]까지 줄인다. */
private fun Image.fit(maxEdge: Int): Image {
    val long = maxOf(width, height)
    if (long <= maxEdge) return this
    val k = maxEdge.toFloat() / long
    val w = (width * k).toInt().coerceAtLeast(1)
    val h = (height * k).toInt().coerceAtLeast(1)
    val s = Surface.makeRasterN32Premul(w, h)
    s.canvas.drawImageRect(this, Rect.makeWH(width.toFloat(), height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.MITCHELL, null, true)
    return s.makeImageSnapshot()
}

/** 휴대폰 사진은 눕혀 저장하고 방향만 적어 둔다(EXIF). 그 방향대로 세운다. */
private fun Image.turned(o: EncodedOrigin): Image {
    val w = width.toFloat()
    val h = height.toFloat()
    val m = when (o) {
        EncodedOrigin.TOP_LEFT -> return this
        EncodedOrigin.TOP_RIGHT -> Matrix33(-1f, 0f, w, 0f, 1f, 0f, 0f, 0f, 1f)
        EncodedOrigin.BOTTOM_RIGHT -> Matrix33(-1f, 0f, w, 0f, -1f, h, 0f, 0f, 1f)
        EncodedOrigin.BOTTOM_LEFT -> Matrix33(1f, 0f, 0f, 0f, -1f, h, 0f, 0f, 1f)
        EncodedOrigin.LEFT_TOP -> Matrix33(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
        EncodedOrigin.RIGHT_TOP -> Matrix33(0f, -1f, h, 1f, 0f, 0f, 0f, 0f, 1f)
        EncodedOrigin.RIGHT_BOTTOM -> Matrix33(0f, -1f, h, -1f, 0f, w, 0f, 0f, 1f)
        EncodedOrigin.LEFT_BOTTOM -> Matrix33(0f, 1f, 0f, -1f, 0f, w, 0f, 0f, 1f)
        else -> return this
    }
    val side = o.ordinal >= EncodedOrigin.LEFT_TOP.ordinal
    val s = Surface.makeRasterN32Premul(if (side) height else width, if (side) width else height)
    s.canvas.concat(m)
    s.canvas.drawImage(this, 0f, 0f)
    return s.makeImageSnapshot()
}
