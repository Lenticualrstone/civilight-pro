package app.civilight.pro.core.effects

import kotlin.time.TimeSource

private val start = TimeSource.Monotonic.markNow()
internal actual fun uptimeMs(): Long = start.elapsedNow().inWholeMilliseconds
