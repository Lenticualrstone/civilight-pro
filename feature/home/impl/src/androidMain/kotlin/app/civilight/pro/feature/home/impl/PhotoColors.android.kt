package app.civilight.pro.feature.home.impl

import android.graphics.BitmapFactory
import app.civilight.pro.core.data.PhotoPalette
import app.civilight.pro.core.model.PhotoColors

/** 작게 줄여 읽어(긴 변 512px 안) 대표색을 뽑는다 — PhotoPalette.extract(File)과 같은 규칙. */
internal actual fun photoColors(bytes: ByteArray): PhotoColors? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return try { PhotoPalette.extract(bmp) } finally { bmp.recycle() }
}
