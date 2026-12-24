package app.civilight.pro.core.format

/**
 * 검색의 글자 견주기. 띄어쓰기와 대소문자가 달라도 같은 말로 본다(「등불 조합」 = 「등불조합」).
 * 찾기와 화면의 표시([ranges])가 같은 규칙을 쓴다. 순수 함수.
 */
object SearchText {
    /** 찾을 말을 견주는 모양으로: 띄어쓰기를 빼고 소문자로. 비면 찾을 것이 없다. */
    fun key(query: String): String = buildString { for (c in query) if (!c.isWhitespace()) append(fold(c)) }

    private fun fold(c: Char): Char = if (c < '\u0080') (if (c in 'A'..'Z') c + 32 else c) else c.lowercaseChar()

    /** [text]의 [from]부터 [key]가 처음 나오는 자리(원문 위치, 사이의 띄어쓰기 포함). 없으면 null. */
    fun find(text: String, key: String, from: Int = 0): IntRange? {
        if (key.isEmpty()) return null
        for (i in from until text.length) {
            if (fold(text[i]) != key[0]) continue
            var k = 1
            var j = i + 1
            while (k < key.length && j < text.length) {
                val c = text[j]
                if (!c.isWhitespace()) { if (fold(c) == key[k]) k++ else break }
                j++
            }
            if (k == key.length) return i until j
        }
        return null
    }

    /** [text]에서 맞은 자리 전부(겹치지 않게, 앞에서부터). 화면이 면으로 표시한다. [query]는 사용자가 친 그대로. */
    fun ranges(text: String, query: String): List<IntRange> {
        val key = key(query)
        return generateSequence(find(text, key)) { find(text, key, it.last + 1) }.toList()
    }

    /** 제목이 얼마나 맞는지: [EXACT] 그대로 · [HEAD] 앞부분 · [INSIDE] 안. 없으면 null. */
    fun rank(title: String, key: String): Int? {
        val at = find(title, key) ?: return null
        val head = title.substring(0, at.first).isBlank()
        return if (!head) INSIDE else if (title.substring(at.last + 1).isBlank()) EXACT else HEAD
    }

    const val EXACT = 0
    const val HEAD = 1
    const val INSIDE = 2
    /** 제목이 아닌 곳에서 맞음. */
    const val ELSEWHERE = 3

    /** [at] 둘레만 한 줄로. 잘린 쪽에 「…」. 좁은 화면의 한 줄에서도 맞은 글자가 보이게 앞은 짧게 둔다. */
    fun snippet(text: String, at: IntRange, before: Int = 12, after: Int = 60): String {
        var from = (at.first - before).coerceAtLeast(0)
        var to = (at.last + 1 + after).coerceAtMost(text.length)
        // 두 글자로 된 그림 글자를 반으로 자르지 않게.
        if (from > 0 && text[from].isLowSurrogate()) from--
        if (to < text.length && text[to].isLowSurrogate()) to++
        return (if (from > 0) "…" else "") + oneLine(text.substring(from, to)) + (if (to < text.length) "…" else "")
    }

    private val Blank = Regex("\\s+")

    /** 줄바꿈과 잇단 띄어쓰기를 한 칸으로. */
    fun oneLine(text: String): String = text.replace(Blank, " ").trim()
}
