package app.civilight.pro.core.format

/**
 * 작업 폴더를 다루는 작은 파일 층. 안드로이드는 디스크 폴더([DiskVfs], jvm), 웹은 메모리([MemoryVfs]).
 * 경로는 작업 폴더 기준 상대 경로, 구분자는 `/`. 빈 문자열 = 작업 폴더 자체.
 */
interface Vfs {
    fun exists(path: String): Boolean = isFile(path) || isDir(path)
    fun isFile(path: String): Boolean
    fun isDir(path: String): Boolean
    fun readBytes(path: String): ByteArray
    fun readText(path: String): String = readBytes(path).decodeToString()

    /** 부모 폴더를 만들고, 중간에 꺼져도 원본이 남게 바꿔 넣는다. */
    fun writeAtomic(path: String, bytes: ByteArray)
    fun writeAtomic(path: String, text: String) = writeAtomic(path, text.encodeToByteArray())

    /** [dir] 바로 아래 이름들(파일 · 폴더). 없으면 빈 목록. */
    fun list(dir: String): List<String>

    /** [dir] 아래 모든 파일의 상대 경로(작업 폴더 기준). */
    fun walkFiles(dir: String = ""): List<String> {
        val out = ArrayList<String>()
        fun go(d: String) {
            for (name in list(d)) {
                val p = join(d, name)
                if (isDir(p)) go(p) else if (isFile(p)) out += p
            }
        }
        go(dir)
        return out
    }

    fun size(path: String): Long
    fun delete(path: String): Boolean
    fun deleteRecursively(path: String)

    /** [dir] 아래를 뿌리로 보는 파일 층. */
    fun sub(dir: String): Vfs = if (dir.isEmpty()) this else SubVfs(this, dir)

    companion object {
        fun join(dir: String, name: String) = when {
            dir.isEmpty() -> name
            name.isEmpty() -> dir
            else -> "$dir/$name"
        }
    }
}

/** [base]의 [prefix] 아래를 뿌리로 보는 파일 층. */
class SubVfs(private val base: Vfs, private val prefix: String) : Vfs {
    private fun p(path: String) = Vfs.join(prefix, path)
    override fun isFile(path: String) = base.isFile(p(path))
    override fun isDir(path: String) = base.isDir(p(path))
    override fun readBytes(path: String) = base.readBytes(p(path))
    override fun writeAtomic(path: String, bytes: ByteArray) = base.writeAtomic(p(path), bytes)
    override fun list(dir: String) = base.list(p(dir))
    override fun size(path: String) = base.size(p(path))
    override fun delete(path: String) = base.delete(p(path))
    override fun deleteRecursively(path: String) = base.deleteRecursively(p(path))
    override fun sub(dir: String): Vfs = if (dir.isEmpty()) this else SubVfs(base, p(dir))
}

/** 메모리 파일 층(웹 · 테스트). [onChange]는 바뀔 때마다 불린다(웹에서 브라우저 저장소에 옮겨 적기). */
class MemoryVfs(
    initial: Map<String, ByteArray> = emptyMap(),
    /** 바뀐 파일 경로와 새 내용(지웠으면 null). */
    var onChange: ((path: String, bytes: ByteArray?) -> Unit)? = null,
) : Vfs {
    private val files = LinkedHashMap<String, ByteArray>(initial)

    /** 지금 파일 전부(복사본). */
    fun snapshot(): Map<String, ByteArray> = LinkedHashMap(files)

    override fun isFile(path: String) = path in files
    override fun isDir(path: String): Boolean {
        if (path.isEmpty()) return true
        val prefix = "$path/"
        return files.keys.any { it.startsWith(prefix) }
    }

    override fun readBytes(path: String): ByteArray = files[path] ?: throw CvltIOException("파일이 없어요: $path")

    override fun writeAtomic(path: String, bytes: ByteArray) {
        val copy = bytes.copyOf()
        files[path] = copy
        onChange?.invoke(path, copy)
    }

    override fun list(dir: String): List<String> {
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        return files.keys.asSequence().filter { it.startsWith(prefix) }
            .map { it.removePrefix(prefix).substringBefore('/') }.distinct().toList()
    }

    override fun size(path: String): Long = files[path]?.size?.toLong() ?: 0L

    override fun delete(path: String): Boolean {
        val removed = files.remove(path) != null
        if (removed) onChange?.invoke(path, null)
        return removed
    }

    override fun deleteRecursively(path: String) {
        val prefix = if (path.isEmpty()) "" else "$path/"
        val keys = files.keys.filter { it == path || it.startsWith(prefix) }
        keys.forEach { files.remove(it); onChange?.invoke(it, null) }
    }
}

/** 파일 형식 오류(공통). 안드로이드에서는 [java.io.IOException]을 상속한다. */
expect open class CvltIOException(message: String) : Exception
