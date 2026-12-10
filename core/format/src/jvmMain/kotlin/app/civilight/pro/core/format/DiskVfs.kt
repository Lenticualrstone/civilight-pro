package app.civilight.pro.core.format

import java.io.File
import java.io.IOException

actual open class CvltIOException actual constructor(message: String) : IOException(message)

/** 디스크 폴더 파일 층(안드로이드). 예전 `ProjectFolder(File)`의 동작 그대로. */
class DiskVfs(val root: File) : Vfs {
    private fun f(path: String) = if (path.isEmpty()) root else File(root, path)

    override fun isFile(path: String) = f(path).isFile
    override fun isDir(path: String) = f(path).isDirectory
    override fun readBytes(path: String) = f(path).readBytes()
    override fun readText(path: String) = f(path).readText()
    override fun writeAtomic(path: String, bytes: ByteArray) = atomicWrite(f(path), bytes)
    override fun writeAtomic(path: String, text: String) = atomicWrite(f(path), text.toByteArray())
    override fun list(dir: String): List<String> = f(dir).listFiles()?.map { it.name }.orEmpty()
    override fun walkFiles(dir: String): List<String> {
        val base = f(dir)
        if (!base.isDirectory) return emptyList()
        return base.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.toList()
    }
    override fun size(path: String) = f(path).length()
    override fun delete(path: String) = f(path).delete()
    override fun deleteRecursively(path: String) { f(path).deleteRecursively() }
    override fun sub(dir: String): Vfs = if (dir.isEmpty()) this else DiskVfs(File(root, dir))

    companion object {
        /** 임시 파일에 쓴 뒤 바꿔 넣는다. 중간에 꺼져도 원본은 남는다. */
        fun atomicWrite(target: File, bytes: ByteArray) {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, ".${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                // 일부 파일 시스템은 덮어쓰기 rename을 거부한다.
                target.delete()
                if (!tmp.renameTo(target)) throw IOException("저장 실패: ${target.name}")
            }
        }
    }
}

/** 디스크 작업 폴더(안드로이드). */
fun ProjectFolder(root: File): ProjectFolder = ProjectFolder(DiskVfs(root))

/** 디스크 작업 폴더의 위치. 디스크가 아니면 예외. */
val ProjectFolder.root: File get() = (fs as DiskVfs).root

/** 임시 파일에 쓴 뒤 바꿔 넣는다(텍스트). */
fun ProjectFolder.Companion.atomicWrite(target: File, text: String) = DiskVfs.atomicWrite(target, text.toByteArray())
