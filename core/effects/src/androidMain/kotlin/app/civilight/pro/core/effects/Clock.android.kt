package app.civilight.pro.core.effects

import android.os.SystemClock

internal actual fun uptimeMs(): Long = SystemClock.uptimeMillis()
