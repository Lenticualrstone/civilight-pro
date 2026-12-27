package app.civilight.pro.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/**
 * 고른 사진을 안전하게 읽는다.
 * - 먼저 크기만 읽고 `inSampleSize`(2의 거듭제곱)로 줄여 읽은 뒤, 긴 변을 [MAX_EDGE]에 맞춘다.
 * - EXIF 방향(회전 · 뒤집기)을 픽셀에 반영한다.
 * 메인 스레드에서 부르지 않는다.
 */
internal object PhotoDecode {
    /** 자르기 화면에서 확대해도 충분한 크기(프로필 512 · 표지 1200 출력). */
    const val MAX_EDGE = 2048

    /** 긴 변이 [MAX_EDGE] 이하가 되는 가장 작은 2의 거듭제곱. */
    fun sampleFor(width: Int, height: Int): Int {
        var sample = 1
        while (maxOf(width, height) / sample > MAX_EDGE) sample *= 2
        return sample
    }

    /** [sampleFor]보다 더 줄여도 짧은 변이 [step]보다 작아지지 않는 가장 큰 2의 거듭제곱. 작은 얼굴과 표지는 이만큼만 푼다(네모로 잘라 보이므로 짧은 변을 본다). */
    fun sampleFor(width: Int, height: Int, step: Int): Int {
        var sample = sampleFor(width, height)
        while (minOf(width, height) / 2 / sample >= step) sample *= 2
        return sample
    }

    /** 그림 바이트. 크기만 먼저 읽고 긴 변 ≤ [maxEdge]로 줄여 읽고, EXIF 방향을 반영한다. */
    fun decodeBytes(bytes: ByteArray, maxEdge: Int = MAX_EDGE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        // 2의 거듭제곱으로만 줄이면 조금 넘는 사진이 반으로 깎인다. [maxEdge]보다 작아지지 않는 데까지만 줄여 읽고, 나머지는 정확히 맞춘다.
        val long = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (long / (sample * 2) >= maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val orientation = runCatching {
            ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyOrientation(fit(raw, maxEdge), orientation)
    }

    private fun fit(raw: Bitmap, maxEdge: Int): Bitmap {
        val long = maxOf(raw.width, raw.height)
        if (long <= maxEdge) return raw
        val k = maxEdge.toFloat() / long
        return Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true).also { if (it !== raw) raw.recycle() }
    }

    /** 앱 안 그림 파일(프로젝트 사진 등). 크기만 먼저 읽고 긴 변 ≤ [MAX_EDGE]로, [step]을 주면 짧은 변이 그보다 작아지지 않는 데까지 더 줄여 읽는다. */
    fun decodeFile(file: File, step: Int = Int.MAX_VALUE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, step)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.path, opts)
    }

    fun decode(context: Context, uri: Uri): Bitmap? = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { decodeBytes(it) }

    /** EXIF 방향(회전 · 뒤집기)을 픽셀에 반영한다. */
    fun applyOrientation(raw: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return raw
        }
        val out = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (out !== raw) raw.recycle()
        return out
    }
}
