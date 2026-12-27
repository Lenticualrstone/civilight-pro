package java.util.concurrent

import app.civilight.pro.core.check.waitUntil

/** 시험이 화면의 줄을 손으로 돌릴 때 쓰는 줄. 비어 있으면 그 자리에서 맡겨진 일을 돌리며 기다린다. */
class LinkedBlockingQueue<T : Any> {
    private val waiting = ArrayDeque<T>()
    fun put(item: T) = waiting.addLast(item)
    fun take(): T {
        waitUntil { waiting.isNotEmpty() }
        return waiting.removeFirst()
    }
}
