package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

/**
 * 검색의 글자 견주기. 띄어쓰기와 대소문자가 달라도 같은 말로 본다(「등불 조합」 = 「등불조합」).
 * 마지막 글자는 아직 치는 중일 수 있어 자모로 풀어 앞부분만 맞아도 된다([part]) — 한 글자가 다 될 때까지 결과가 사라졌다 나타나지 않게.
 * 그대로 맞은 것이 늘 먼저다. 찾기와 화면의 표시([ranges])가 같은 규칙을 쓴다. 고르기 목록은 [pick]. 순수 함수.
 */
object SearchText {
    /** 찾을 말을 견주는 모양으로: 띄어쓰기를 빼고 소문자로. 비면 찾을 것이 없다. */
    fun key(query: String): String = buildString { for (c in query) if (!c.isWhitespace()) append(fold(c)) }

    private fun fold(c: Char): Char = if (c < '\u0080') (if (c in 'A'..'Z') c + 32 else c) else c.lowercaseChar()

    /** [text]의 [from]부터 [key]가 나오는 자리(원문 위치, 사이의 띄어쓰기 포함): 그대로 맞은 첫 자리, 그런 곳이 없으면 치는 중인 말로 맞은 첫 자리. 없으면 null. */
    fun find(text: String, key: String, from: Int = 0): IntRange? = exact(text, key, from) ?: part(text, key, from)

    /** 글자가 그대로 맞은 첫 자리. */
    fun exact(text: String, key: String, from: Int = 0): IntRange? {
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

    /**
     * 치는 중인 말로 맞은 첫 자리: 앞 글자들은 그대로, 마지막 한 글자는 자모로 풀어 앞부분이 맞으면 된다
     * (ㅂ → 불, 부 → 불, 좋 → 조합, 닭 → 달걀). 걸친 글자까지가 맞은 자리다. 마지막 글자가 한글이 아니면 null.
     */
    fun part(text: String, key: String, from: Int = 0): IntRange? {
        val keys = key.lastOrNull()?.let(::strokes) ?: return null
        for (i in from until text.length) {
            if (text[i].isWhitespace()) continue
            var k = 0
            var j = i
            while (k < key.length - 1 && j < text.length) {
                val c = text[j]
                if (!c.isWhitespace()) { if (fold(c) == key[k]) k++ else break }
                j++
            }
            if (k < key.length - 1) continue
            var p = 0
            while (p in 0 until keys.length && j < text.length) {
                if (!text[j].isWhitespace()) p = eat(text[j], keys, p)
                j++
            }
            if (p == keys.length) return i until j
        }
        return null
    }

    /** [keys]의 [p]번째부터 글자 [c]의 자모를 차례로 맞춘다. 맞춘 데까지, 어긋나면 -1. */
    private fun eat(c: Char, keys: String, p: Int): Int {
        val n = c - '가'
        if (n in 0 until SYLLABLES) return eat(FINAL[n % 28], keys, eat(MEDIAL[n / 28 % 21], keys, eat(INITIAL[n / 588], keys, p)))
        return eat(LETTERS[c] ?: return -1, keys, p)
    }

    private fun eat(s: String, keys: String, p: Int): Int {
        var at = p
        for (x in s) { if (at < 0 || at == keys.length) return at; if (keys[at] != x) return -1; at++ }
        return at
    }

    /** 두벌식으로 치는 차례대로 푼 자모. 한글이 아니면 null. */
    private fun strokes(c: Char): String? {
        val n = c - '가'
        return if (n in 0 until SYLLABLES) INITIAL[n / 588] + MEDIAL[n / 28 % 21] + FINAL[n % 28] else LETTERS[c]
    }

    private const val SYLLABLES = 11172
    private val INITIAL = "ㄱ ㄲ ㄴ ㄷ ㄸ ㄹ ㅁ ㅂ ㅃ ㅅ ㅆ ㅇ ㅈ ㅉ ㅊ ㅋ ㅌ ㅍ ㅎ".split(' ')
    private val MEDIAL = "ㅏ ㅐ ㅑ ㅒ ㅓ ㅔ ㅕ ㅖ ㅗ ㅗㅏ ㅗㅐ ㅗㅣ ㅛ ㅜ ㅜㅓ ㅜㅔ ㅜㅣ ㅠ ㅡ ㅡㅣ ㅣ".split(' ')
    /** 첫 칸 = 받침 없음. */
    private val FINAL = " ㄱ ㄲ ㄱㅅ ㄴ ㄴㅈ ㄴㅎ ㄷ ㄹ ㄹㄱ ㄹㅁ ㄹㅂ ㄹㅅ ㄹㅌ ㄹㅍ ㄹㅎ ㅁ ㅂ ㅂㅅ ㅅ ㅆ ㅇ ㅈ ㅊ ㅋ ㅌ ㅍ ㅎ".split(' ')
    /** 홀로 적은 자모(「등ㅂ」의 ㅂ). */
    private val LETTERS: Map<Char, String> = INITIAL.associateBy { it[0] } +
        "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ".toList().zip(MEDIAL) + "ㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀㅄ".toList().zip(FINAL.filter { it.length > 1 })

    /** [text]에서 맞은 자리 전부(겹치지 않게, 앞에서부터). 그대로 맞은 곳이 하나라도 있으면 그런 곳만. 화면이 면으로 표시한다. [query]는 사용자가 친 그대로. */
    fun ranges(text: String, query: String): List<IntRange> {
        val key = key(query)
        return generateSequence(exact(text, key)) { exact(text, key, it.last + 1) }.toList()
            .ifEmpty { generateSequence(part(text, key)) { part(text, key, it.last + 1) }.toList() }
    }

    /** 제목이 얼마나 맞는지: [EXACT] 그대로 · [HEAD] 앞부분 · [INSIDE] 안. 치는 중인 말로 맞았으면 거기에 [PART]를 더한 것. 없으면 null. */
    fun rank(title: String, key: String): Int? {
        val same = exact(title, key)
        return rank(title, same ?: part(title, key) ?: return null) + if (same == null) PART else 0
    }

    /** 제목의 [at]에서 맞은 정도. */
    fun rank(title: String, at: IntRange): Int =
        if (title.substring(0, at.first).isNotBlank()) INSIDE else if (title.substring(at.last + 1).isBlank()) EXACT else HEAD

    /** 고르기 목록에서 [query]가 [texts] 가운데 하나에라도 든 것만: 그대로 맞은 것 먼저, 그 안에서는 있던 차례. 친 것이 없으면 모두. */
    fun <T> pick(all: List<T>, query: String, vararg texts: (T) -> String?): List<T> {
        val key = key(query)
        if (key.isEmpty()) return all
        val (same, rest) = all.partition { x -> texts.any { t -> t(x)?.let { exact(it, key) } != null } }
        return same + rest.filter { x -> texts.any { t -> t(x)?.let { part(it, key) } != null } }
    }

    const val EXACT = 0
    const val HEAD = 1
    const val INSIDE = 2
    /** 제목이 아닌 곳에서 맞음. */
    const val ELSEWHERE = 3
    /** 치는 중인 말로 맞은 것에 더하는 수 — 그대로 맞은 것이 모두 앞에 온다. */
    const val PART = 4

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
