package app.civilight.pro.core.link

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 연결된 웹이 보고 고치는 휴대폰 파일(앱이 채운다). 경로는 저장 폴더 기준 상대 경로, 구분자 `/`.
 * core:link는 앱 자료형을 모르므로 경로 · 바이트만 다룬다.
 */
interface LinkFiles {
    /** 웹에 보낼 수 있는 후보 전부(경로 → 내용). 거르기는 [LinkPaths.sendable]로 PhoneLink가 한 번 더 한다. */
    fun list(): Map<String, ByteArray>

    /** 가린 프로젝트 id(기밀 서고). 이 프로젝트 폴더는 보내지 않고, 쓰기는 거절한다 — 휴대폰에서 「웹에서도 열기」 한 동안만 빼고. */
    fun hiddenIds(): Set<String>

    /**
     * 파일 하나를 쓴다(null = 지움, 없으면 그대로 둠). 원자적으로 — 중간에 꺼져도 원본이 남게.
     * 실패하면 던진다. 받아들이지 않는 경로면 [IllegalArgumentException].
     */
    fun write(path: String, bytes: ByteArray?)

    // ── 끊긴 뒤 다시 이을 때. 앞 연결에서 웹이 알던 모습을 기억하는 쪽(앱)이 채운다. ──

    /** 웹이 방금 고친 것. [s]는 웹이 매긴 번호(그 탭에서 하나씩 는다). */
    fun write(path: String, bytes: ByteArray?, s: Long) = write(path, bytes)

    /** [s]번은 받지 않았다고 답했다. */
    fun refused(s: Long) {}

    /** 휴대폰이 쓰던 글이 디스크에 다 닿기를 기다린다. [list] · [resent] · [openHeld] 앞. */
    fun settle() {}

    /**
     * 앞 연결에서 웹이 답을 받지 못해 다시 보낸 것 모두, 보낸 차례대로. 그 사이 휴대폰에서 고친 파일은 덮거나 지우지 않는다.
     * 돌려주는 것은 [items]와 같은 차례.
     */
    fun resent(items: List<Resent>): List<ResentAnswer> = items.map { r ->
        try {
            if (LinkPaths.inHidden(r.path, hiddenIds())) ResentAnswer.Locked else { write(r.path, r.bytes, r.s); ResentAnswer.Done }
        } catch (e: IllegalArgumentException) { ResentAnswer.Refused } catch (e: Exception) { ResentAnswer.Failed }
    }

    /** 웹에 이 파일들을 다 보냈다. [vault] = 숨긴 프로젝트의 것. */
    fun sent(files: Map<String, ByteArray>, vault: Boolean) {}

    /** 따로 받아 둔 숨긴 프로젝트의 글 수([resent]). */
    fun held(): Int = 0

    /** 따로 받아 둔 것을 제자리에 넣는다. [all]이 아니면 더는 숨기지 않은 프로젝트의 것만. 넣은 수. */
    fun openHeld(all: Boolean): Int = 0
}

/** 웹이 다시 보낸 것 하나. [bytes] null = 지움. */
class Resent(val s: Long, val path: String, val bytes: ByteArray?)

enum class ResentAnswer {
    /** 받았다(제자리에 썼거나, 따로 두었거나, 이미 받은 것). */
    Done,
    /** 숨긴 프로젝트의 것이고 웹에 연 적이 없다. */
    Locked,
    /** 받지 않는 경로. */
    Refused,
    /** 적지 못했다. 웹에 답하지 않는다 — 거절하면 웹은 그 글을 버린다. */
    Failed,
}

/** 경로 규칙(순수 함수). 규약: artifact 저장소 research/qr-wireless-edit.md 6절 「데이터 채널」. */
object LinkPaths {
    /** 휴대폰에만 두는 파일: 앱 설정(가린 프로젝트 목록이 들어 있음) · 웹 창 자기 설정 자리. */
    const val SETTINGS = "settings.json"
    private const val WEB_LINK = "web-link/"

    /** 상대 경로이고 `..` · `.` · 빈 칸(`a//b`, 끝 `/`) · `\` · 널 글자가 없을 것. */
    fun isSafe(path: String): Boolean =
        path.isNotEmpty() && !path.startsWith("/") && '\\' !in path && '\u0000' !in path &&
            path.split('/').none { it.isEmpty() || it == "." || it == ".." }

    fun phoneOnly(path: String): Boolean = path == SETTINGS || path.startsWith(WEB_LINK)

    /** `projects/<id>/` 아래인지. 앞부분만 같은 다른 id(`projects/<id>x/`)는 아니다. */
    fun inHidden(path: String, hidden: Set<String>): Boolean = hidden.any { path.startsWith("projects/$it/") }

    fun sendable(path: String, hidden: Set<String>): Boolean = isSafe(path) && !phoneOnly(path) && !inHidden(path, hidden)

    /** 기밀 서고를 열 때 보낼 파일(`{t:"file", p, b, v:1}`): 가린 프로젝트 폴더 아래만. */
    fun vaultSendable(path: String, hidden: Set<String>): Boolean = isSafe(path) && !phoneOnly(path) && inHidden(path, hidden)

    /**
     * 웹의 put · del을 거절할 이유(`nak`의 `why`). null이면 받아도 된다.
     * 가린 프로젝트는 기밀 서고가 열려 있을 때([vaultOpen])만 받는다. `settings.json`은 늘 거절.
     */
    fun refuse(path: String, hidden: Set<String>, vaultOpen: Boolean = false): String? = when {
        !isSafe(path) -> "path"
        phoneOnly(path) -> "locked"
        inHidden(path, hidden) && !vaultOpen -> "locked"
        else -> null
    }
}

/**
 * 앱 저장 폴더(`filesDir`)를 그대로 쓰는 [LinkFiles]. `projects/` · `notes/` · `themes/` 아래만 다루고,
 * 점으로 시작하는 이름(원자적 쓰기의 임시 파일 `.이름.tmp` 등)은 뺀다.
 * 쓸 때는 실제 경로(canonicalPath)가 저장 폴더 안인지 한 번 더 본다(링크로 밖을 가리키는 경우 등).
 */
class FolderLinkFiles(
    private val root: File,
    private val hidden: () -> Set<String> = { emptySet() },
) : LinkFiles {
    override fun list(): Map<String, ByteArray> {
        val out = sortedMapOf<String, ByteArray>()
        for (top in ROOTS) {
            val dir = File(root, top)
            if (!dir.isDirectory) continue
            dir.walkTopDown()
                .onEnter { it == dir || !it.name.startsWith(".") }
                .filter { it.isFile && !it.name.startsWith(".") }
                .forEach { f -> out[f.relativeTo(root).invariantSeparatorsPath] = f.readBytes() }
        }
        return out
    }

    override fun hiddenIds(): Set<String> = hidden()

    /** 받아도 되는 자리인지. 아니면 [IllegalArgumentException]. */
    fun check(path: String): File {
        val segments = path.split('/')
        require(LinkPaths.isSafe(path) && segments.size >= 2 && segments[0] in ROOTS && segments.none { it.startsWith(".") }) {
            "받지 않는 경로: $path"
        }
        val target = File(root, path)
        val base = root.canonicalFile
        require(target.canonicalPath.startsWith(base.path + File.separator)) { "저장 폴더 밖: $path" }
        return target
    }

    override fun write(path: String, bytes: ByteArray?) {
        val target = check(path)
        if (target.isDirectory) throw IOException("파일이 아니라 폴더: $path")
        if (bytes == null) {
            if (target.exists() && !target.delete()) throw IOException("지우지 못함: $path")
            return
        }
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        try {
            // 웹에는 이것이 끝난 뒤에야 받았다(ack)고 한다 → 전원이 꺼져도 남게 디스크까지 내린다.
            FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (e: IOException) {
            tmp.delete() // 옛 파일은 그대로 둔다
            throw IOException("저장하지 못함: $path", e)
        }
    }

    companion object {
        /** 웹이 보고 고치는 폴더. `settings.json`(휴대폰 전용) · 그 밖의 앱 내부 파일은 다루지 않는다. */
        val ROOTS = listOf("projects", "notes", "themes")
    }
}
