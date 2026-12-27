package app.civilight.pro.core.jvm

import java.io.File

/**
 * 메모리에만 있는 디스크 하나. `java.io.File` 흉내가 읽고 쓰는 곳이다. 만들 때마다 새 자리(`/<name>-<번호>`)를 받아
 * 앞 디스크를 아직 붙들고 있는 코드와 섞이지 않는다.
 *
 * [onChange]는 바뀐 파일마다 한 번 불린다: 디스크 안 경로(앞에 `/` 없음)와 새 내용, 없어졌으면 null.
 * - 쓰던 흐름을 닫을 때와 이름을 바꾼 뒤에만 알린다(쓰는 도중의 토막은 알리지 않는다).
 * - 폴더를 옮기거나 지우면 그 안의 파일마다 알린다. 옮길 때는 새 자리를 먼저, 옛 자리를 나중에.
 * - 점으로 시작하는 이름이 낀 경로(`.이름.tmp` · `.unread/` · `.readonly`)는 알리지 않는다 — 이 기기에만 두는 것이다.
 */
class MemoryDisk(
    name: String,
    files: Map<String, ByteArray> = emptyMap(),
    private val onChange: ((path: String, bytes: ByteArray?) -> Unit)? = null,
) {
    private val top = Dir("$name-${++count}")

    /** 이 디스크의 뿌리 폴더. */
    val root: File = File("/${top.name}")

    init {
        mounted[top.name] = this
        for ((path, bytes) in files) {
            val parts = path.split('/')
            if (parts.any { it.isEmpty() || it == "." || it == ".." }) continue
            var d: Dir? = top
            for (p in parts.dropLast(1)) d = d?.let { at -> at.kids.getOrPut(p) { Dir(p, at) } as? Dir }
            // 바이트는 복사하지 않고 함께 쓴다 — 고칠 때는 늘 새 배열로 바꾸므로 넘겨준 쪽의 배열은 바뀌지 않는다.
            if (d != null && parts.last() !in d.kids) d.kids[parts.last()] = Data(parts.last(), d).apply { data = bytes; size = bytes.size }
        }
    }

    /** 지금 있는 파일 전부(디스크 안 경로 → 내용). 점으로 시작하는 것도 들어 있다. */
    fun snapshot(): Map<String, ByteArray> = LinkedHashMap<String, ByteArray>().also { out -> top.files("") { path, f -> out[path] = f.bytes() } }

    /** 디스크를 뺀다. 이 뒤로 그 자리의 파일은 없는 것이고, 쓰려 하면 실패한다. 내용은 메모리에서 사라진다. */
    fun eject() {
        if (mounted[top.name] === this) mounted.remove(top.name)
        top.kids.clear()
    }

    // ── 속 ──────────────────────────────────────────────
    internal sealed class Node(var name: String, var parent: Dir?) {
        var modified: Long = nowMillis()
        var readable = true
    }

    internal class Dir(name: String, parent: Dir? = null) : Node(name, parent) {
        val kids = LinkedHashMap<String, Node>()
    }

    internal class Data(name: String, parent: Dir?) : Node(name, parent) {
        var data = EMPTY
        var size = 0

        fun bytes(): ByteArray = data.copyOf(size)

        /** 처음부터 새로. 옛 배열은 그대로 둔다(함께 쓰는 쪽이 있을 수 있다). */
        fun truncate() { data = EMPTY; size = 0; modified = nowMillis() }

        fun write(at: Int, b: ByteArray, off: Int, len: Int) {
            val end = at + len
            if (end > data.size) data = data.copyOf(maxOf(end, minOf(data.size.toLong() * 2, Int.MAX_VALUE - 8L).toInt(), 64))
            b.copyInto(data, at, off, off + len)
            if (end > size) size = end
            modified = nowMillis()
        }
    }

    /** 바뀐 것을 알린다. [node]가 디스크에서 떨어져 나갔으면(지워진 파일에 쓰던 흐름) 알리지 않는다. */
    private fun tell(node: Node) {
        val call = onChange ?: return
        val path = pathOf(node) ?: return
        node.files(path) { p, f -> if (shared(p)) call(p, f.bytes()) }
    }

    private fun pathOf(node: Node): String? {
        val names = ArrayList<String>()
        var n: Node = node
        while (n !== top) {
            val up = n.parent ?: return null
            if (up.kids[n.name] !== n) return null
            names += n.name
            n = up
        }
        return names.asReversed().joinToString("/")
    }

    internal companion object {
        private val EMPTY = ByteArray(0)
        private val mounted = LinkedHashMap<String, MemoryDisk>()
        private var count = 0

        /** 디스크들이 꽂히는 자리(`/`). 디스크 말고는 아무것도 없고, 여기에 새로 만들 수도 없다. */
        val slots: List<String> get() = mounted.keys.toList()

        private fun shared(path: String) = !path.startsWith(".") && "/." !in path

        private fun Node.files(path: String, each: (String, Data) -> Unit) {
            when (this) {
                is Data -> each(path, this)
                is Dir -> for (k in kids.values.toList()) k.files(if (path.isEmpty()) k.name else "$path/${k.name}", each)
            }
        }

        /** 절대 경로의 이름들. `.`과 `..`은 글자로 푼다(이 디스크에는 링크가 없어 실제와 같다). */
        fun parts(path: String): List<String> {
            val out = ArrayList<String>()
            for (p in path.split('/')) when (p) {
                "", "." -> {}
                ".." -> out.removeLastOrNull()
                else -> out += p
            }
            return out
        }

        fun find(path: String): Node? {
            val parts = parts(path)
            var n: Node = mounted[parts.firstOrNull() ?: return null]?.top ?: return null
            for (i in 1 until parts.size) n = (n as? Dir)?.kids?.get(parts[i]) ?: return null
            return n
        }

        private fun diskOf(path: String): MemoryDisk? = mounted[parts(path).firstOrNull()]

        /** 부모 폴더와 이름. 디스크의 뿌리나 `/`는 null(만들 수도 지울 수도 없다). */
        private fun slot(path: String): Pair<Dir, String>? {
            val parts = parts(path)
            if (parts.size < 2) return null
            return (find("/" + parts.dropLast(1).joinToString("/")) as? Dir)?.let { it to parts.last() }
        }

        fun mkdir(path: String): Boolean {
            val (dir, name) = slot(path) ?: return false
            if (name in dir.kids) return false
            dir.kids[name] = Dir(name, dir)
            dir.modified = nowMillis()
            return true
        }

        /** 있으면 그것, 없으면 새 빈 파일. 부모가 없거나 그 자리가 폴더면 null. */
        fun create(path: String): Data? {
            val (dir, name) = slot(path) ?: return null
            dir.kids[name]?.let { return it as? Data }
            return Data(name, dir).also { dir.kids[name] = it; dir.modified = nowMillis() }
        }

        /** 다 쓴 파일을 알린다. */
        fun wrote(path: String, node: Data) { diskOf(path)?.tell(node) }

        fun delete(path: String): Boolean {
            val (dir, name) = slot(path) ?: return false
            val n = dir.kids[name] ?: return false
            if (n is Dir && n.kids.isNotEmpty()) return false
            val disk = diskOf(path)
            val at = disk?.pathOf(n)
            dir.kids.remove(name)
            dir.modified = nowMillis()
            n.parent = null
            if (n is Data && at != null && shared(at)) disk.onChange?.invoke(at, null)
            return true
        }

        /** rename(2): 있는 파일은 바꿔 넣고, 폴더는 빈 폴더 자리에만. 다른 디스크로는 옮기지 못한다. */
        fun move(from: String, to: String): Boolean {
            val disk = diskOf(from)
            if (disk == null || diskOf(to) !== disk) return false
            val (dir, name) = slot(from) ?: return false
            val (into, newName) = slot(to) ?: return false
            val n = dir.kids[name] ?: return false
            val old = into.kids[newName]
            if (old === n) return true
            if (old != null && (n is Data) != (old is Data)) return false
            if (old is Dir && old.kids.isNotEmpty()) return false
            var up: Dir? = into
            while (up != null) { if (up === n) return false; up = up.parent }

            val was = ArrayList<String>()
            n.files(disk.pathOf(n) ?: return false) { p, _ -> if (shared(p)) was += p }
            dir.kids.remove(name)
            old?.parent = null
            into.kids.remove(newName)
            into.kids[newName] = n
            n.name = newName
            n.parent = into
            dir.modified = nowMillis()
            into.modified = nowMillis()
            disk.tell(n)
            was.forEach { disk.onChange?.invoke(it, null) }
            return true
        }
    }
}
