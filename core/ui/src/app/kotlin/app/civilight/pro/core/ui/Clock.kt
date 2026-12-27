package app.civilight.pro.core.ui

/** 기기 시간대의 날짜 · 시각. [weekday]는 1 = 월요일 ‥ 7 = 일요일(ISO). */
data class LocalParts(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val weekday: Int) {
    /** 1970-01-01부터 센 날(날짜 차이 계산용). */
    val epochDay: Long get() = daysFromCivil(year, month, day)
}

/** 그레고리력 날짜 → 1970-01-01부터 센 날(H. Hinnant의 days_from_civil, 공개 도메인 알고리즘). */
fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
    val y = (if (m <= 2) y0 - 1 else y0).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}
