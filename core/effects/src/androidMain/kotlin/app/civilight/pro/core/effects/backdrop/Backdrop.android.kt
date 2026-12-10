package app.civilight.pro.core.effects.backdrop

import android.os.Build

actual val canBlurBackdrop: Boolean get() = Build.VERSION.SDK_INT >= 31
