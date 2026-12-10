package app.civilight.pro.core.ui

/**
 * 조사 노트에 새로 들어온 메모(공유하기로 받음 · 새로 적음) — 목록에 처음 보일 때 「새 단서」 순간 효과를 한 번 보이고 지운다.
 * 앱이 떠 있는 동안만 기억한다(저장하지 않음).
 */
object NewClues {
    val ids = androidx.compose.runtime.mutableStateSetOf<String>()
    fun add(id: String) { ids.add(id) }
    fun seen(id: String) { ids.remove(id) }
}
