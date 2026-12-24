package app.civilight.pro.core.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 파일 · 그림 읽기를 맡는 줄. 웹 갈래에도 같은 이름이 있다(웹은 따로 줄이 없어 Default). */
val IoDispatcher: CoroutineDispatcher = Dispatchers.IO

/** 고른 문서의 자리. 화면은 받아서 저장소에 넘기기만 한다(웹은 고른 파일의 바이트). */
typealias DocUri = Uri

fun androidStorage(context: Context): AppStorage {
    val app = context.applicationContext
    return AppStorage(
        files = app.filesDir, oldCache = app.cacheDir,
        bundled = { dir ->
            app.assets.list(dir).orEmpty().filter { it.endsWith(".json") }.sorted()
                .map { name -> app.assets.open("$dir/$name").bufferedReader().use { it.readText() } }
        },
        input = { app.contentResolver.openInputStream(it) },
        output = { app.contentResolver.openOutputStream(it, "wt") },
    )
}

fun AppContainer(context: Context): AppContainer = AppContainer(androidStorage(context))

/** 그림을 굳혀([MediaFiles.QUALITY], 긴 변 [maxEdge]) 프로젝트에 저장한다([ProjectStore.saveImageBytes]). */
suspend fun ProjectStore.saveImage(bitmap: Bitmap, maxEdge: Int = MediaFiles.MAX_EDGE): String =
    saveImageBytes(withContext(Dispatchers.Default) { encodeWebp(bitmap, maxEdge) })

/** 긴 변을 [maxEdge]로 줄이고 WEBP(손실)로 굳힌다. */
private fun encodeWebp(src: Bitmap, maxEdge: Int): ByteArray {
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
    val ok = scaled.compress(format, MediaFiles.QUALITY, out)
    if (scaled !== src) scaled.recycle()
    if (!ok) throw IOException("그림 저장 안 됨 · 다른 그림 선택")
    return out.toByteArray()
}
