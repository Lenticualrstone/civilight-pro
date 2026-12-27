package java.nio.file

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

class Path internal constructor(private val path: String) : Comparable<Path> {
    fun toFile(): File = File(path)
    override fun compareTo(other: Path): Int = path.compareTo(other.path)
    override fun equals(other: Any?): Boolean = other is Path && other.path == path
    override fun hashCode(): Int = path.hashCode()
    override fun toString(): String = path
}

interface CopyOption
enum class StandardCopyOption : CopyOption { REPLACE_EXISTING, COPY_ATTRIBUTES, ATOMIC_MOVE }

open class FileSystemException(val file: String?, val otherFile: String? = null, val reason: String? = null) :
    IOException(listOfNotNull(file, otherFile?.let { "-> $it" }).joinToString(" ") + (reason?.let { ": $it" } ?: ""))
class NoSuchFileException(file: String?, other: String? = null, reason: String? = null) : FileSystemException(file, other, reason)
class FileAlreadyExistsException(file: String?, other: String? = null, reason: String? = null) : FileSystemException(file, other, reason)
class DirectoryNotEmptyException(dir: String?) : FileSystemException(dir)

object Files {
    /**
     * [StandardCopyOption.ATOMIC_MOVE]면 rename(2) 그대로(있는 파일을 바꿔 넣는다). 아니면 [StandardCopyOption.REPLACE_EXISTING]일 때만 바꿔 넣는다.
     */
    fun move(source: Path, target: Path, vararg options: CopyOption): Path {
        val from = source.toFile()
        val to = target.toFile()
        if (!from.exists()) throw NoSuchFileException(source.toString())
        if (StandardCopyOption.ATOMIC_MOVE !in options) {
            if (from.canonicalPath == to.canonicalPath) return target
            if (to.exists()) {
                if (StandardCopyOption.REPLACE_EXISTING !in options) throw FileAlreadyExistsException(target.toString())
                if (!to.delete()) throw DirectoryNotEmptyException(target.toString())
            }
        }
        if (!from.renameTo(to)) {
            if (to.parentFile?.isDirectory != true) throw NoSuchFileException(source.toString(), target.toString())
            throw FileSystemException(source.toString(), target.toString(), if (to.isDirectory) "Is a directory or not empty" else "Operation not permitted")
        }
        return target
    }

    /** 파일의 내용이나 빈 폴더(안의 것은 옮기지 않는다 — 실제와 같음). */
    fun copy(source: Path, target: Path, vararg options: CopyOption): Path {
        val from = source.toFile()
        val to = target.toFile()
        if (!from.exists()) throw NoSuchFileException(source.toString())
        if (from.canonicalPath == to.canonicalPath) return target
        if (to.exists()) {
            if (StandardCopyOption.REPLACE_EXISTING !in options) throw FileAlreadyExistsException(target.toString())
            if (to.isDirectory && !to.delete()) throw DirectoryNotEmptyException(target.toString())
        }
        if (from.isDirectory) { if (!to.mkdir()) throw NoSuchFileException(target.toString()); return target }
        val bytes = FileInputStream(from).use { it.readAllBytes() }
        if (to.parentFile?.isDirectory != true) throw NoSuchFileException(target.toString())
        FileOutputStream(to).use { it.write(bytes) }
        return target
    }

    fun exists(path: Path): Boolean = path.toFile().exists()
    fun size(path: Path): Long = path.toFile().let { if (it.exists()) it.length() else throw NoSuchFileException(path.toString()) }

    fun delete(path: Path) { if (!deleteIfExists(path)) throw NoSuchFileException(path.toString()) }
    fun deleteIfExists(path: Path): Boolean {
        val f = path.toFile()
        if (!f.exists()) return false
        if (!f.delete()) throw DirectoryNotEmptyException(path.toString())
        return true
    }

    fun createDirectories(dir: Path): Path {
        val f = dir.toFile()
        if (!f.isDirectory && !f.mkdirs()) throw if (f.exists()) FileAlreadyExistsException(dir.toString()) else FileSystemException(dir.toString(), null, "Operation not permitted")
        return dir
    }
}
