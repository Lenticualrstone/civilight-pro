package app.civilight.pro.core.model

import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** 지금 시각(밀리초, 1970년부터). 안드로이드 · 웹 공통 — `System.currentTimeMillis()` 대신. */
@OptIn(ExperimentalTime::class)
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
