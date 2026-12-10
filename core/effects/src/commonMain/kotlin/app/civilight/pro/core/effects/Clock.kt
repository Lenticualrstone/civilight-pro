package app.civilight.pro.core.effects

/** 연출 시계(ms, 단조 증가). 안드로이드 `SystemClock.uptimeMillis()`와 같은 축 — 상태의 시작 시각과 무대 시계가 같은 값을 쓴다. */
internal expect fun uptimeMs(): Long
