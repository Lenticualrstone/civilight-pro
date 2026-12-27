@file:Suppress("unused")

package app.civilight.pro.core.jvm

/*
 * kotlin.io의 JVM 전용 확장(File · 흐름). 이름과 규칙은 표준 라이브러리와 같다.
 * `kotlin.*` 꾸러미에는 새로 넣을 수 없어 여기 두고, tools/sync-app.py가 쓰는 파일에 import를 더한다.
 */

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.Reader

const val DEFAULT_BUFFER_SIZE: Int = 8 * 1024

open class FileSystemException(val file: File, val other: File? = null, val reason: String? = null) :
    IOException("$file" + (other?.let { " -> $it" } ?: "") + (reason?.let { ": $it" } ?: ""))
class FileAlreadyExistsException(file: File, other: File? = null, reason: String? = null) : FileSystemException(file, other, reason)
class AccessDeniedException(file: File, other: File? = null, reason: String? = null) : FileSystemException(file, other, reason)
class NoSuchFileException(file: File, other: File? = null, reason: String? = null) : FileSystemException(file, other, reason)

// ── 읽기 · 쓰기 ──────────────────────────────────────────
fun File.inputStream(): FileInputStream = FileInputStream(this)
fun File.outputStream(): FileOutputStream = FileOutputStream(this)
fun File.reader(charset: Charset = Charsets.UTF_8): InputStreamReader = inputStream().reader(charset)
fun File.bufferedReader(charset: Charset = Charsets.UTF_8, bufferSize: Int = DEFAULT_BUFFER_SIZE): BufferedReader = BufferedReader(reader(charset), bufferSize)

fun File.readBytes(): ByteArray = inputStream().use { it.readAllBytes() }
fun File.readText(charset: Charset = Charsets.UTF_8): String = charset.decode(readBytes())
fun File.readLines(charset: Charset = Charsets.UTF_8): List<String> = useLines(charset) { it.toList() }
fun File.forEachLine(charset: Charset = Charsets.UTF_8, action: (line: String) -> Unit) = useLines(charset) { it.forEach(action) }
inline fun <T> File.useLines(charset: Charset = Charsets.UTF_8, block: (Sequence<String>) -> T): T = bufferedReader(charset).use { block(it.lineSequence()) }

fun File.writeBytes(array: ByteArray) = FileOutputStream(this).use { it.write(array) }
fun File.writeText(text: String, charset: Charset = Charsets.UTF_8) = writeBytes(charset.encode(text))
fun File.appendBytes(array: ByteArray) = FileOutputStream(this, true).use { it.write(array) }
fun File.appendText(text: String, charset: Charset = Charsets.UTF_8) = appendBytes(charset.encode(text))

fun InputStream.readBytes(): ByteArray = readAllBytes()
fun InputStream.copyTo(out: OutputStream, @Suppress("UNUSED_PARAMETER") bufferSize: Int = DEFAULT_BUFFER_SIZE): Long = transferTo(out)
fun InputStream.buffered(bufferSize: Int = DEFAULT_BUFFER_SIZE): BufferedInputStream = this as? BufferedInputStream ?: BufferedInputStream(this, bufferSize)
fun InputStream.reader(charset: Charset = Charsets.UTF_8): InputStreamReader = InputStreamReader(this, charset)
fun InputStream.bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = BufferedReader(reader(charset))
fun OutputStream.buffered(bufferSize: Int = DEFAULT_BUFFER_SIZE): BufferedOutputStream = this as? BufferedOutputStream ?: BufferedOutputStream(this, bufferSize)
fun ByteArray.inputStream(): ByteArrayInputStream = ByteArrayInputStream(this)
fun String.byteInputStream(charset: Charset = Charsets.UTF_8): ByteArrayInputStream = ByteArrayInputStream(charset.encode(this))

fun Reader.readText(): String = readRest(this)
fun Reader.buffered(bufferSize: Int = DEFAULT_BUFFER_SIZE): BufferedReader = this as? BufferedReader ?: BufferedReader(this, bufferSize)
fun BufferedReader.lineSequence(): Sequence<String> = generateSequence { readLine() }.constrainOnce()
fun Reader.readLines(): List<String> = buffered().lineSequence().toList()
fun Reader.forEachLine(action: (String) -> Unit) = use { buffered().lineSequence().forEach(action) }
inline fun <T> Reader.useLines(block: (Sequence<String>) -> T): T = buffered().use { block(it.lineSequence()) }

private fun readRest(r: Reader): String {
    val sb = StringBuilder()
    val buf = CharArray(DEFAULT_BUFFER_SIZE)
    while (true) { val n = r.read(buf, 0, buf.size); if (n < 0) return sb.toString(); sb.appendRange(buf, 0, n) }
}

// ── 이름과 길 ────────────────────────────────────────────
val File.extension: String get() = name.substringAfterLast('.', "")
val File.nameWithoutExtension: String get() = name.substringBeforeLast(".")
val File.invariantSeparatorsPath: String get() = path
val File.isRooted: Boolean get() = path.startsWith("/")

fun File.resolve(relative: File): File = if (relative.isRooted) relative else if (path.isEmpty() || path.endsWith("/")) File(path + relative) else File("$path/$relative")
fun File.resolve(relative: String): File = resolve(File(relative))
fun File.resolveSibling(relative: File): File = parentFile?.resolve(relative) ?: if (relative.isRooted) relative else File(relative.path)
fun File.resolveSibling(relative: String): File = resolveSibling(File(relative))

private fun File.steps(): List<String> = path.split('/').filter { it.isNotEmpty() }

/** `.`과 `..`을 푼다. 더 올라갈 데가 없는 `..`은 상대 경로에서만 남는다. */
fun File.normalize(): File {
    val out = ArrayList<String>()
    for (s in steps()) when (s) {
        "." -> {}
        ".." -> if (out.isNotEmpty() && out.last() != "..") out.removeAt(out.lastIndex) else out += s
        else -> out += s
    }
    return File((if (isRooted) "/" else "") + out.joinToString("/"))
}

fun File.startsWith(other: File): Boolean = isRooted == other.isRooted && steps().let { a -> other.steps().let { b -> a.size >= b.size && a.subList(0, b.size) == b } }
fun File.startsWith(other: String): Boolean = startsWith(File(other))
fun File.endsWith(other: File): Boolean = if (other.isRooted) this == other else steps().let { a -> other.steps().let { b -> a.size >= b.size && a.subList(a.size - b.size, a.size) == b } }
fun File.endsWith(other: String): Boolean = endsWith(File(other))

fun File.toRelativeString(base: File): String = relativeOrNull(base) ?: throw IllegalArgumentException("this and base files have different roots: $this and $base.")
fun File.relativeTo(base: File): File = File(toRelativeString(base))
fun File.relativeToOrSelf(base: File): File = relativeOrNull(base)?.let(::File) ?: this
fun File.relativeToOrNull(base: File): File? = relativeOrNull(base)?.let(::File)

private fun File.relativeOrNull(base: File): String? {
    if (isRooted != base.isRooted) return null
    val a = normalize().steps()
    val b = base.normalize().steps()
    var same = 0
    while (same < a.size && same < b.size && a[same] == b[same]) same++
    if (b.drop(same).any { it == ".." }) return null
    return (List(b.size - same) { ".." } + a.drop(same)).joinToString("/")
}

// ── 폴더 훑기 ────────────────────────────────────────────
enum class FileWalkDirection { TOP_DOWN, BOTTOM_UP }

/** 훑는 동안 지워지거나 새로 생긴 것은, 그 폴더에 들어갈 때의 목록대로 다룬다(실제와 같음). */
class FileTreeWalk internal constructor(
    private val start: File,
    private val direction: FileWalkDirection = FileWalkDirection.TOP_DOWN,
    private val enter: ((File) -> Boolean)? = null,
    private val leave: ((File) -> Unit)? = null,
    private val fail: ((File, IOException) -> Unit)? = null,
    private val depth: Int = Int.MAX_VALUE,
) : Sequence<File> {
    override fun iterator(): Iterator<File> = iterator { if (start.isDirectory) into(start, 0) else if (start.isFile) yield(start) }

    private suspend fun SequenceScope<File>.into(dir: File, at: Int) {
        if (enter?.invoke(dir) == false) return
        if (direction == FileWalkDirection.TOP_DOWN) yield(dir)
        if (at < depth) {
            val kids = dir.listFiles()
            if (kids == null) fail?.invoke(dir, AccessDeniedException(dir, reason = "Cannot list files in a directory"))
            for (f in kids.orEmpty()) if (f.isDirectory) into(f, at + 1) else yield(f)
        }
        if (direction == FileWalkDirection.BOTTOM_UP) yield(dir)
        leave?.invoke(dir)
    }

    fun onEnter(function: (File) -> Boolean): FileTreeWalk = FileTreeWalk(start, direction, function, leave, fail, depth)
    fun onLeave(function: (File) -> Unit): FileTreeWalk = FileTreeWalk(start, direction, enter, function, fail, depth)
    fun onFail(function: (File, IOException) -> Unit): FileTreeWalk = FileTreeWalk(start, direction, enter, leave, function, depth)
    fun maxDepth(depth: Int): FileTreeWalk {
        require(depth > 0) { "depth must be positive, but was $depth." }
        return FileTreeWalk(start, direction, enter, leave, fail, depth)
    }
}

fun File.walk(direction: FileWalkDirection = FileWalkDirection.TOP_DOWN): FileTreeWalk = FileTreeWalk(this, direction)
fun File.walkTopDown(): FileTreeWalk = walk(FileWalkDirection.TOP_DOWN)
fun File.walkBottomUp(): FileTreeWalk = walk(FileWalkDirection.BOTTOM_UP)

// ── 지우기 · 복사 ────────────────────────────────────────
/** 없으면 true(지울 것이 없다). 하나라도 못 지우면 false. */
fun File.deleteRecursively(): Boolean = walkBottomUp().fold(true) { ok, f -> (f.delete() || !f.exists()) && ok }

fun File.copyTo(target: File, overwrite: Boolean = false, @Suppress("UNUSED_PARAMETER") bufferSize: Int = DEFAULT_BUFFER_SIZE): File {
    if (!exists()) throw NoSuchFileException(this, reason = "The source file doesn't exist.")
    if (target.exists()) {
        if (!overwrite) throw FileAlreadyExistsException(this, target, "The destination file already exists.")
        if (!target.delete()) throw FileAlreadyExistsException(this, target, "Tried to overwrite the destination, but failed to delete it.")
    }
    if (isDirectory) {
        if (!target.mkdirs()) throw FileSystemException(this, target, "Failed to create target directory.")
    } else {
        target.parentFile?.mkdirs()
        inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
    }
    return target
}

enum class OnErrorAction { SKIP, TERMINATE }

fun File.copyRecursively(target: File, overwrite: Boolean = false, onError: (File, IOException) -> OnErrorAction = { _, e -> throw e }): Boolean {
    if (!exists()) return onError(this, NoSuchFileException(this, reason = "The source file doesn't exist.")) != OnErrorAction.TERMINATE
    for (src in walkTopDown().toList()) {
        if (!src.exists()) {
            if (onError(src, NoSuchFileException(src, reason = "The source file doesn't exist.")) == OnErrorAction.TERMINATE) return false
            continue
        }
        val rel = src.toRelativeString(this)
        val dst = if (rel.isEmpty()) target else File(target, rel)
        if (dst.exists() && !(src.isDirectory && dst.isDirectory)) {
            val stuck = !overwrite || if (dst.isDirectory) !dst.deleteRecursively() else !dst.delete()
            if (stuck) {
                if (onError(dst, FileAlreadyExistsException(src, dst, "The destination file already exists.")) == OnErrorAction.TERMINATE) return false
                continue
            }
        }
        if (src.isDirectory) dst.mkdirs()
        else if (src.copyTo(dst, overwrite).length() != src.length()) {
            if (onError(src, IOException("Source file wasn't copied completely, length of destination file differs.")) == OnErrorAction.TERMINATE) return false
        }
    }
    return true
}
