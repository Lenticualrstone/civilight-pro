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
 * - 먼저 크기만 읽고 `inSampleSize`(2의 거듭제곱)로 줄여 읽는다: 긴 변 ≤ [MAX_EDGE]. 50MP 사진도 약 12MB.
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
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxEdge) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val orientation = runCatching {
            ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyOrientation(raw, orientation)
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

    fun decode(context: Context, uri: Uri): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // 크기만 읽을 때 decodeStream은 늘 null을 돌려준다. 그래서 스트림을 열었는지만 본다.
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); Unit } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val orientation = runCatching {
            cr.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        return applyOrientation(raw, orientation)
    }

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
