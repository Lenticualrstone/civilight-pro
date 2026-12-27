package app.civilight.pro.core.brand

import kotlin.math.exp
import kotlin.math.sqrt

/*
 * 시작 장면의 시간표(밀리초)와 셈: 빈 바탕 → 책이 기대며 열리고 빛무리가 켜짐 → 바탕과 함께 옅어져 화면이 보임.
 */
/** 책이 다 열려 옅어지기 시작하는 때 · 옅어지는 시간. */
internal const val LEAVE = 460f
internal const val FADE = 140f
/** 표지가 들리고 빛이 번지기 시작하는 때. */
private const val LIFT = 120f

/** 튕기지 않는 스프링으로 0에서 1로. [stiffness]는 CvMotion과 같은 뜻, [ms] = 시작한 뒤 지난 시간. */
internal fun settle(ms: Float, stiffness: Float): Float {
    if (ms <= 0f) return 0f
    val at = sqrt(stiffness) * ms / 1000
    return 1 - (1 + at) * exp(-at)
}

/** 책의 자세: 세워 둔 책이 기대며 나타나고, 표지가 들리고, 책장으로 빛이 번진다. */
internal fun bookAt(t: Float): BookPose {
    val lean = settle(t, 900f)
    val open = settle(t - LIFT, 900f)
    return BookPose(lean, lift = open, glow = open, alpha = lean)
}

/** 장면 전체의 짙기: [LEAVE]부터 [FADE] 동안 옅어진다. */
internal fun shownAt(t: Float): Float = 1 - ((t - LEAVE) / FADE).coerceIn(0f, 1f)
