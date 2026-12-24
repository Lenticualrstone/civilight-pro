package app.civilight.pro.core.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.palette.graphics.Palette
import app.civilight.pro.core.model.PhotoColors
import java.io.File

/**
 * 표지 사진 → 모래시계 색의 바탕 색(androidx.palette, Apache-2.0 · 참고 research/home-glass-card.md).
 * - 원천 색 = Vibrant, 없으면 Muted, 없으면 가장 많은 색(dominant).
 * - ② 여러 빛의 갈래 넷 = 짙은 선명(DarkVibrant) · 은은함(Muted) · 선명(Vibrant) · 밝은 선명(LightVibrant). 사진에 없으면 null.
 * 계산 규칙은 [app.civilight.pro.core.model.HourglassPresets]. 메인 스레드에서 부르지 않는다.
 */
object PhotoPalette {
    /** Palette가 줄여 보는 크기(넓이, 픽셀). 기본값과 같다 — 표지 한 장에 수십 ms. */
    private const val AREA = 112 * 112

    fun extract(bitmap: Bitmap): PhotoColors {
        val p = Palette.from(bitmap).resizeBitmapArea(AREA).generate()
        fun Palette.Swatch?.argb(): Long? = this?.rgb?.let { it.toLong() and 0xFFFFFFFFL or 0xFF000000L }
        val vibrant = p.vibrantSwatch.argb()
        val muted = p.mutedSwatch.argb()
        return PhotoColors(
            source = vibrant ?: muted ?: p.dominantSwatch.argb(),
            darkVibrant = p.darkVibrantSwatch.argb(),
            muted = muted,
            vibrant = vibrant,
            lightVibrant = p.lightVibrantSwatch.argb(),
        )
    }

    /** 프로젝트 `media/` 안 사진 파일에서(작게 줄여 읽음). 못 읽으면 null. */
    fun extract(file: File): PhotoColors? {
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return try { extract(bmp) } finally { bmp.recycle() }
    }
}
