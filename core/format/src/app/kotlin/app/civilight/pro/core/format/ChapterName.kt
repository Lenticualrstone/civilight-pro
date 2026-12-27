package app.civilight.pro.core.format

/**
 * 장의 이름. 0.5까지는 번호를 제목 안에 적었고(「1장 · 첫 번째 등」), 이제 번호는 보이는 차례에서 나온다.
 * 그래서 화면에 보일 때는 제목의 번호를 떼고([bare]) 지금 차례의 번호를 붙인다([label]).
 */
object ChapterName {
    private val Number = Regex("^제?\\s?\\d{1,4}\\s?장(?=\\s|$|[·:.,\\-–—])\\s*[·:.,\\-–—]?\\s*")

    /** 번호를 뺀 이름: 「1장 · 첫 번째 등」 → 「첫 번째 등」, 「2장」 → 빈 글. */
    fun bare(title: String): String = title.trim().let { t -> Number.find(t)?.let { t.substring(it.range.last + 1).trim() } ?: t }

    /** 「1장」. [index]는 보관하지 않은 장 가운데 몇 번째인지(0부터). */
    fun number(index: Int): String = "${index + 1}장"

    /** 「1장 · 첫 번째 등」. 이름이 없으면 「1장」. */
    fun label(index: Int, title: String): String = bare(title).let { if (it.isEmpty()) number(index) else "${number(index)} · $it" }
}
