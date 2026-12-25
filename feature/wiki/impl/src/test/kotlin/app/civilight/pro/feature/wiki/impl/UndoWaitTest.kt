package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Test
import kotlin.test.assertTrue

/** 지운 그림의 파일을 언제까지 남겨 두는지. */
class UndoWaitTest {
    private var shown by mutableStateOf<Any?>(null)

    private fun put(v: Any?) { shown = v; Snapshot.sendApplyNotifications() }

    private fun waits(next: Any?) = runBlocking {
        val mine = Any()
        put(mine)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { awaitGone(mine) { shown } }
        repeat(20) { yield() }
        assertTrue(job.isActive, "알림이 떠 있는 동안은 끝나지 않는다")
        put(next)
        withTimeout(5_000) { job.join() }
    }

    @Test fun `알림이 걷힐 때까지 기다린다`() = waits(null)
    @Test fun `다른 알림이 밀어내면 더 기다리지 않는다`() = waits(Any())

    @Test fun `띄운 알림이 없거나 이미 걷혔으면 바로 끝난다`() = runBlocking {
        put(Any())
        withTimeout(5_000) { awaitGone(null) { shown }; awaitGone(Any()) { shown } }
    }
}
