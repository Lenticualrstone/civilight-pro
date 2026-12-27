package app.civilight.pro.core.ui; import java.lang.*; import app.civilight.pro.core.jvm.*

/** 목록의 날짜: 오늘 · 어제 · 12월 20일 · 2025년 12월 20일. 때를 모르면 빈 글. */
fun dayLabel(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return ""
    val t = localParts(at)
    val n = localParts(now)
    val days = n.epochDay - t.epochDay
    return when {
        days <= 0L -> "오늘"
        days == 1L -> "어제"
        t.year == n.year -> "${t.month}월 ${t.day}일"
        else -> "${t.year}년 ${t.month}월 ${t.day}일"
    }
}

/** 한 자리 더 또렷한 때(페이지 정보 · 가져오기 견주기): 오늘 14:20 · 어제 9:05 · 12월 20일 14:20. */
fun timeLabel(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return ""
    val t = localParts(at)
    return "${dayLabel(at, now)} ${t.hour}:${t.minute.toString().padStart(2, '0')}"
}

/** 천 단위 쉼표: 1284 → 1,284. */
fun Int.comma(): String = toString().let { s ->
    val neg = s.startsWith("-")
    val d = if (neg) s.drop(1) else s
    (if (neg) "-" else "") + d.reversed().chunked(3).joinToString(",").reversed()
}
