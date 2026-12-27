package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.ProjectFolder
import java.io.File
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

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** 임시 파일(점으로 시작해 내보내기에서 빠짐)에 쓰고 디스크에 내린 뒤 바꿔 넣는다. */
    fun atomicWrite(target: File, bytes: ByteArray) = ProjectFolder.atomicWrite(target, bytes)
}
