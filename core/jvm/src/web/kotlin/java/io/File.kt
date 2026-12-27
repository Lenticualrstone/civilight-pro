package java.io

import app.civilight.pro.core.jvm.MemoryDisk
import java.nio.file.Path

/**
 * 메모리 디스크([MemoryDisk]) 위의 `java.io.File`. 규칙은 유닉스의 JVM과 같다. 다른 점:
 * - 상대 경로는 `/`부터로 친다. `/` 바로 아래에는 꽂힌 디스크만 있고, 새로 만들 수 없다.
 * - 링크가 없고, 권한은 [setReadable]뿐이다. `.`과 `..`은 글자로 푼다.
 * - [usableSpace]는 어림값이다(브라우저가 남은 메모리를 알려 주지 않는다). 있는 자리면 늘 넉넉하고, 없는 자리면 실제처럼 0.
 * - 폴더의 이름 차례는 만든 차례다(실제는 정해져 있지 않다).
 */
open class File : Comparable<File> {
    val path: String

    constructor(pathname: String) { path = tidy(pathname) }
    constructor(parent: String?, child: String) { path = if (parent == null) tidy(child) else join(tidy(parent), tidy(child)) }
    constructor(parent: File?, child: String) { path = if (parent == null) tidy(child) else join(parent.path, tidy(child)) }

    val name: String get() = path.substringAfterLast('/')
    val parent: String? get() = when (val i = path.lastIndexOf('/')) { -1 -> null; 0 -> if (path.length > 1) "/" else null; else -> path.substring(0, i) }
    val parentFile: File? get() = parent?.let(::File)

    val isAbsolute: Boolean get() = path.startsWith("/")
    val absolutePath: String get() = if (isAbsolute) path else join("/", path)
    val absoluteFile: File get() = File(absolutePath)
    val canonicalPath: String get() = "/" + MemoryDisk.parts(path).joinToString("/")
    val canonicalFile: File get() = File(canonicalPath)

    private val node get() = MemoryDisk.find(path)
    private val isTop get() = MemoryDisk.parts(path).isEmpty()

    fun exists(): Boolean = isTop || node != null
    val isFile: Boolean get() = node is MemoryDisk.Data
    val isDirectory: Boolean get() = isTop || node is MemoryDisk.Dir
    val isHidden: Boolean get() = name.startsWith(".")
    fun canRead(): Boolean = isTop || node?.readable == true
    fun canWrite(): Boolean = node != null
    /** 파일을 못 읽게 해 두는 것만 흉내 낸다(폴더에는 뜻이 없다). */
    fun setReadable(readable: Boolean): Boolean = node?.let { it.readable = readable; true } ?: false
    fun length(): Long = (node as? MemoryDisk.Data)?.size?.toLong() ?: 0L
    fun lastModified(): Long = node?.modified ?: 0L
    fun setLastModified(time: Long): Boolean = node?.let { it.modified = time; true } ?: false

    /** 폴더가 아니면 null. */
    fun list(): Array<String>? = if (isTop) MemoryDisk.slots.toTypedArray() else (node as? MemoryDisk.Dir)?.kids?.keys?.toTypedArray()
    fun list(filter: (dir: File, name: String) -> Boolean): Array<String>? = list()?.filter { filter(this, it) }?.toTypedArray()
    fun listFiles(): Array<File>? = list()?.map { File(this, it) }?.toTypedArray()
    fun listFiles(filter: (File) -> Boolean): Array<File>? = listFiles()?.filter(filter)?.toTypedArray()

    fun mkdir(): Boolean = MemoryDisk.mkdir(path)
    fun mkdirs(): Boolean {
        if (exists()) return false
        if (mkdir()) return true
        val up = canonicalFile.parentFile ?: return false
        return (up.mkdirs() || up.exists()) && canonicalFile.mkdir()
    }

    /** 이미 있으면 false. */
    fun createNewFile(): Boolean {
        if (exists()) return false
        val made = MemoryDisk.create(path) ?: throw IOException("No such file or directory")
        MemoryDisk.wrote(path, made)
        return true
    }

    /** 비어 있지 않은 폴더와 디스크의 뿌리는 지우지 못한다. */
    fun delete(): Boolean = MemoryDisk.delete(path)
    fun renameTo(dest: File): Boolean = MemoryDisk.move(path, dest.path)

    val totalSpace: Long get() = if (exists()) ROOM else 0L
    val freeSpace: Long get() = totalSpace
    val usableSpace: Long get() = totalSpace

    fun toPath(): Path = Path(path)

    override fun compareTo(other: File): Int = path.compareTo(other.path)
    override fun equals(other: Any?): Boolean = other is File && other.path == path
    override fun hashCode(): Int = path.hashCode() xor 1234321
    override fun toString(): String = path

    companion object {
        const val separator: String = "/"
        const val separatorChar: Char = '/'

        private const val ROOM = 1024L * 1024 * 1024

        /** 겹친 `/`와 끝의 `/`를 뺀다. */
        private fun tidy(p: String): String {
            if ("//" !in p && (p.length < 2 || !p.endsWith("/"))) return p
            val s = p.split('/').filter { it.isNotEmpty() }.joinToString("/")
            return if (p.startsWith("/")) "/$s" else s
        }

        private fun join(parent: String, child: String): String = when {
            child.isEmpty() || child == "/" -> parent.ifEmpty { "/" }
            child.startsWith("/") -> if (parent == "/") child else parent + child
            parent == "/" || parent.isEmpty() -> "/$child"
            else -> "$parent/$child"
        }
    }
}
