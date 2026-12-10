package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

/** 한국어 가나다 정렬. 안드로이드: java.text.Collator(KOREAN). 웹: 브라우저 Intl(localeCompare 'ko'). */
expect fun koreanCollator(): Comparator<String>

/** 기기 시간대의 날짜 · 시각. [weekday]는 1 = 월요일 ‥ 7 = 일요일(ISO). */
data class LocalParts(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val weekday: Int) {
    /** 1970-01-01부터 센 날(날짜 차이 계산용). */
    val epochDay: Long get() = daysFromCivil(year, month, day)
}

/** epoch ms → 기기 시간대의 날짜 · 시각. */
expect fun localParts(epochMs: Long): LocalParts

/** 그레고리력 날짜 → 1970-01-01부터 센 날(H. Hinnant의 days_from_civil, 공개 도메인 알고리즘). */
fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
    val y = (if (m <= 2) y0 - 1 else y0).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}

/** 화면 가득 창(시스템 창 장식 없이). 안드로이드는 시스템 막대 뒤까지 그린다. */
expect fun fullScreenDialogProperties(): DialogProperties

/** 창(Dialog) 자체의 어둡게를 끈다(안드로이드 창 dim). 웹은 창 dim이 없어 아무것도 하지 않는다. */
@Composable
internal expect fun ClearDialogDim()

/** 바닥 시트 닫기 — 웹은 Esc 키로(뒤로 처리기에 올림). 안드로이드는 시트가 뒤로 제스처를 스스로 받으므로 아무것도 하지 않는다. */
@Composable
internal expect fun SheetEscape(onDismiss: () -> Unit)
