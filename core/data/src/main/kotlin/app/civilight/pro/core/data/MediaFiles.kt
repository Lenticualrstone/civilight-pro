package app.civilight.pro.core.data

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** 프로젝트 안 그림 파일(`media/`) 도우미. 화면은 [ProjectStore.saveImage] · [ProjectStore.imageFile]만 쓴다. */
internal object MediaFiles {
    const val DIR = "media"
    const val MAX_EDGE = 1024
    const val QUALITY = 85

    private val SafeName = Regex("^[A-Za-z0-9_-]{1,128}\\.(webp|png|jpg|jpeg)$")

    /** `media/<안전한 이름>`만 받는다. `..` · 하위 폴더 · 이상한 글자는 거절. */
    fun isSafePath(path: String): Boolean {
        if (!path.startsWith("$DIR/") || ".." in path || '\\' in path) return false
        val name = path.removePrefix("$DIR/")
        return '/' !in name && SafeName.matches(name)
    }

    /** 긴 변을 [maxEdge]로 줄이고 WEBP(손실)로 굳힌다. */
    fun encodeWebp(src: Bitmap, maxEdge: Int): ByteArray {
        val long = maxOf(src.width, src.height)
        val scaled = if (long > maxEdge) {
            val k = maxEdge.toFloat() / long
            Bitmap.createScaledBitmap(
                src,
                (src.width * k).toInt().coerceAtLeast(1),
                (src.height * k).toInt().coerceAtLeast(1),
                true,
            )
        } else src
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        val out = ByteArrayOutputStream()
        val ok = scaled.compress(format, QUALITY, out)
        if (scaled !== src) scaled.recycle()
        if (!ok) throw IOException("그림을 저장하지 못했습니다")
        return out.toByteArray()
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** 임시 파일(점으로 시작해 내보내기에서 빠짐)에 쓴 뒤 바꿔 넣는다. */
    fun atomicWrite(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IOException("저장 실패: ${target.name}")
            }
        }
    }
}
