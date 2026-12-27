package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import app.civilight.pro.core.check.Test
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFalse
import app.civilight.pro.core.check.assertNull
import app.civilight.pro.core.check.assertTrue

/** QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만(7절 4번). */
class WebEditLockTest {
    private val chrome = WebEditor("Chrome · macOS")

    @Test fun beginOnlyAsksUntilSettled() {
        val lock = WebEditLock()
        lock.begin(chrome)
        assertEquals(chrome, lock.wanted.value)
        assertFalse(lock.locked, "화면이 내려가기 전(쓰던 글 저장 전)에는 잠그지 않는다")
        lock.settle()
        assertTrue(lock.locked)
        assertEquals(chrome, lock.active.value)
    }

    @Test fun endUnlocksAfterSettle() {
        val lock = WebEditLock()
        lock.begin(chrome); lock.settle()
        lock.end()
        assertTrue(lock.locked, "끊겨도 화면이 다시 그려질 때까지는 잠긴 채")
        lock.settle()
        assertFalse(lock.locked)
        assertNull(lock.active.value)
    }

    @Test fun rereadsWhenLockChangesAndOnWebSaves() {
        val lock = WebEditLock()
        var reads = 0
        lock.onReread = { reads++ }
        lock.begin(chrome); lock.reread()
        assertEquals(1, reads, "앱이 뒤에 있어 아직 잠기지 않았어도 웹이 저장하면 다시 읽는다")
        lock.settle()
        assertEquals(2, reads, "잠글 때 한 번")
        lock.reread()
        assertEquals(3, reads, "잠긴 동안 웹이 저장하면 다시 읽는다")
        lock.settle()
        assertEquals(3, reads, "바뀐 것이 없으면 그대로")
        lock.begin(WebEditor("Safari · iPadOS")); lock.settle()
        assertEquals(3, reads, "브라우저 이름만 바뀌면 다시 읽지 않는다")
        lock.end(); lock.settle()
        assertEquals(4, reads, "풀 때 한 번(웹이 마지막으로 고친 것까지)")
        lock.end()
        assertEquals(4, reads, "이어진 적이 없으면 그대로")
        lock.begin(chrome); lock.end(); lock.settle()
        assertEquals(5, reads, "한 번도 잠그지 못한 채 끊겨도 한 번")
    }

    @Test fun lockedExceptionExplains() {
        assertTrue(WebEditLockedException().message!!.contains("웹에서 고치는 중"))
    }

    /** 풀기는 다 읽은 뒤에. 그 사이 다시 이어지면 풀지 않고, 늦게 온 앞의 풀기는 듣지 않는다. */
    @Test fun unlocksOnlyAfterRereadingAndNotIfReconnected() {
        val lock = WebEditLock()
        val waiting = mutableListOf<() -> Unit>()
        var reads = 0
        lock.onReread = { reads++ }
        lock.beforeUnlock = { waiting += it }
        lock.begin(chrome); lock.settle()
        lock.end(); lock.settle()
        assertTrue(lock.locked, "아직 읽는 중")
        assertEquals(1, reads)
        // 읽는 사이에 다른 브라우저와 이어졌다.
        val safari = WebEditor("Safari · iPadOS")
        lock.begin(safari); waiting.removeAt(0)()
        assertEquals(chrome, lock.active.value)
        lock.settle()
        assertEquals(safari, lock.active.value)
        // 끊기고 이어지기를 거듭하면 마지막 풀기만.
        lock.end(); lock.settle(); lock.begin(chrome); lock.settle(); lock.end(); lock.settle()
        waiting.removeAt(0)()
        assertTrue(lock.locked, "앞의 풀기는 앞의 연결 것이다")
        waiting.removeAt(0)()
        assertFalse(lock.locked)
        assertEquals(2, reads)
        assertTrue(waiting.isEmpty())
    }
}
