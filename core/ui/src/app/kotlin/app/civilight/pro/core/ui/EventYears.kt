package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.EventTime
import app.civilight.pro.core.model.WikiPage

// 사건의 연도와 순서를 셈하는 함수. 타임라인 · 사건 페이지 · 새 페이지가 함께 쓴다.

/** 연도 글: 299 → 「299년」, −120 → 「전 120년」, ~경이면 「212년경」. */
fun eventYearLabel(year: Int, approx: Boolean = false): String =
    (if (year < 0) "전 ${-year}년" else "${year}년") + if (approx) "경" else ""

/** 문서 머리 · 인포박스에 보일 때: 대신 보일 글이 있으면 그 글, 없으면 연도 글, 둘 다 없으면 null. */
fun EventTime?.displayText(): String? {
    if (this == null) return null
    text.trim().takeIf { it.isNotEmpty() }?.let { return it }
    return year?.let { eventYearLabel(it, approx) }
}

/** 연표 순서: 연도 → 같은 해 순서([WikiPage.order]) → 이름. 연도 없는 사건(때 모름)은 맨 뒤. */
fun eventComparator(names: Comparator<String> = koreanCollator()): Comparator<WikiPage> =
    compareBy<WikiPage>({ it.time?.year == null }, { it.time?.year ?: 0 }, { it.order ?: Int.MAX_VALUE })
        .thenBy(names) { it.title }

/**
 * 「속한 사건」 후보: 사건 중 큰 사건(자기는 속한 사건이 없는 것)만, 자기 자신은 빼고 — 두 단까지.
 * 이미 아래에 사건을 둔 사건은 다른 사건에 속할 수 없다(세 단이 되지 않게) → 빈 목록.
 */
fun eventParentOptions(pages: List<WikiPage>, selfId: String? = null): List<WikiPage> {
    val events = pages.filter { it.kind == Category.Event && !it.archived }
    if (selfId != null && events.any { it.affiliation == selfId }) return emptyList()
    return events.filter { it.id != selfId && it.affiliation == null }.sortedWith(eventComparator())
}

/** 이 사건에 속한 사건(때 순서). */
fun childEvents(pages: List<WikiPage>, parentId: String): List<WikiPage> =
    pages.filter { it.kind == Category.Event && !it.archived && it.affiliation == parentId }.sortedWith(eventComparator())

/** 연도 칸의 글 → 연도. 「−」(유니코드 빼기) · 「-」 둘 다 받는다. 숫자가 없으면 null. */
fun parseEventYear(text: String): Int? {
    val t = text.trim().replace('−', '-')
    if (t.isEmpty() || t == "-") return null
    return t.toIntOrNull()
}

/** 연도 칸에 넣을 수 있는 글만 남긴다: 맨 앞 빼기 하나 + 숫자 6자리까지. */
fun filterEventYear(text: String): String {
    val t = text.replace('−', '-')
    val neg = t.startsWith("-")
    val digits = t.filter { it.isDigit() }.take(6)
    return (if (neg) "-" else "") + digits
}
