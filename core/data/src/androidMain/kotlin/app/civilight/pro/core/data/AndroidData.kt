package app.civilight.pro.core.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import app.civilight.pro.core.format.CvltArchive
import app.civilight.pro.core.format.DiskVfs
import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.plugin.ThemeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** 안드로이드 앱 하나의 데이터: 앱 안 폴더(`filesDir`) + assets. Application에서 만든다. */
fun AppContainer(context: Context): AppContainer {
    val app = context.applicationContext
    val storage = AppStorage(DiskVfs(app.filesDir)) { dir, suffix ->
        val am = app.assets
        am.list(dir).orEmpty().filter { it.endsWith(suffix) }.sorted().mapNotNull { name ->
            runCatching { am.open("$dir/$name").bufferedReader().readText() }.getOrNull()
        }
    }
    File(app.filesDir, ProjectRepository.PROJECTS_DIR).mkdirs()
    File(app.filesDir, "themes").mkdirs()
    return AppContainer(storage)
}

private val ProjectRepository.rootDir: File get() = (root as DiskVfs).root

/** 디스크 위의 작업 폴더(안드로이드). */
private val ProjectStore.dir: File get() = (folder.fs as DiskVfs).root

/** `.cvlt` 파일 가져오기(스트림으로 풂). 같은 id가 이미 있으면 새 id로 복사본을 만든다. */
suspend fun ProjectRepository.importCvlt(context: Context, uri: Uri) = withContext(Io) {
    val root = rootDir
    val tmp = File(context.cacheDir, "import_${System.nanoTime()}")
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("파일을 열 수 없어요")
    val unpacked = input.use { CvltArchive.unpack(it, tmp) }
    try {
        val meta = adoptImported(ProjectFolder(tmp).readProject())
        ProjectFolder(tmp).writeProject(meta)
        val dest = File(root, meta.id)
        if (!tmp.renameTo(dest)) {
            tmp.copyRecursively(dest, overwrite = true)
            tmp.deleteRecursively()
        }
        if (unpacked.readOnly) File(dest, ProjectRepository.READ_ONLY_MARK).writeText("${unpacked.formatVersion}")
        onMetaChanged(meta)
        meta
    } finally {
        tmp.deleteRecursively()
    }
}

/** `.cvlt`로 내보내기 ([uri]는 ACTION_CREATE_DOCUMENT로 받은 것). */
suspend fun ProjectRepository.exportCvlt(context: Context, projectId: String, uri: Uri) = withContext(Io) {
    require(app.civilight.pro.core.model.Ids.isSafe(projectId))
    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("파일에 쓸 수 없어요")
    out.use { CvltArchive.pack(File(rootDir, projectId), it) }
}

/** 파일에서 테마 불러오기. 실패하면 이유를 담은 예외. */
suspend fun ThemeRepository.import(context: Context, uri: Uri) = withContext(Io) {
    val text = context.contentResolver.openInputStream(uri)?.use { s ->
        val bytes = s.readNBytes(ThemeParser.MAX_BYTES + 1)
        if (bytes.size > ThemeParser.MAX_BYTES) throw ThemeParser.InvalidTheme("파일이 너무 커요")
        bytes.toString(Charsets.UTF_8)
    } ?: throw IOException("파일을 열 수 없어요")
    importText(text)
}

/**
 * 자르고 다듬은 그림을 프로젝트의 `media/<sha256>.webp`로 저장하고 상대 경로를 돌려준다.
 * WEBP(손실, 품질 85). 긴 변은 [maxEdge]px로 줄인다(기본 1024). 나머지 규칙은 [ProjectStore.saveImageBytes].
 */
suspend fun ProjectStore.saveImage(bitmap: Bitmap, maxEdge: Int = MediaFiles.MAX_EDGE): String {
    if (readOnly) throw IOException("읽기 전용이라 수정할 수 없어요")
    val bytes = withContext(Dispatchers.Default) { encodeWebp(bitmap, maxEdge) }
    return saveImageBytes(bytes, "webp")
}

/** 그림 경로 → 파일. 경로가 `media/` 아래의 안전한 이름이 아니거나 파일이 없으면 null. */
fun ProjectStore.imageFile(path: String): File? {
    if (!MediaFiles.isSafePath(path)) return null
    return File(dir, path).takeIf { it.isFile }
}

/** 긴 변을 [maxEdge]로 줄이고 WEBP(손실)로 굳힌다. */
internal fun encodeWebp(src: Bitmap, maxEdge: Int): ByteArray {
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
    if (!ok) throw IOException("이미지를 저장하지 못했어요")
    return out.toByteArray()
}
