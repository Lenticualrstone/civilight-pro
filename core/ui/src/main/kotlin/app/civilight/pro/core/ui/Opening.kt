package app.civilight.pro.core.ui

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * 막 만들었거나 쓰던 중에 넘어가는 것의 표. 그것을 여는 화면이 [take]로 받아 커서를 놓고 키보드를 잇는다.
 * 화면을 옮기지 않는 자리(관계도 · 링크 고르기)에서 만든 것이 나중에 열릴 때 키보드가 뜨지 않게, 잠깐만 산다.
 */
object Opening {
    private var last: Pair<String, TimeSource.Monotonic.ValueTimeMark>? = null

    fun mark(id: String) { last = id to TimeSource.Monotonic.markNow() }

    /** 이 화면을 두고 남긴 표면 true. 한 번만. */
    fun take(id: String): Boolean {
        val (to, at) = last ?: return false
        if (to != id) return false
        last = null
        return at.elapsedNow() < 3.seconds
    }
}
