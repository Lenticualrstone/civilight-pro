package app.civilight.pro.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import org.junit.Test
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.test.assertEquals

/** 끌던 줄이 놓인 것인지 빼앗긴 것인지. */
class CarryOnTest {
    private class Hand : AwaitPointerEventScope, Density by Density(1f) {
        override val size = IntSize(100, 100)
        override val extendedTouchPadding = Size.Zero
        override val viewConfiguration = object : ViewConfiguration {
            override val longPressTimeoutMillis = 500L; override val doubleTapTimeoutMillis = 300L; override val doubleTapMinTimeMillis = 40L; override val touchSlop = 18f
        }
        override val currentEvent = PointerEvent(emptyList())
        private var waiting: Continuation<PointerEvent>? = null
        val did = ArrayList<String>()
        override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent = suspendCoroutine { waiting = it }
        override suspend fun <T> withTimeout(timeMillis: Long, block: suspend AwaitPointerEventScope.() -> T): T = block(this)
        override suspend fun <T> withTimeoutOrNull(timeMillis: Long, block: suspend AwaitPointerEventScope.() -> T): T? = block(this)
        init {
            val run: suspend AwaitPointerEventScope.() -> Unit = { carryOn(PointerId(1), { did += "놓음" }, { did += "취소" }) { _, by -> did += "${by.y.toInt()}" } }
            run.startCoroutine(this, Continuation(EmptyCoroutineContext) { it.getOrThrow() })
        }
        fun send(y: Float, was: Float, down: Boolean = true, stolen: Boolean = false, id: Long = 1) {
            val w = waiting; waiting = null
            w?.resume(PointerEvent(listOf(PointerInputChange(PointerId(id), 16, Offset(0f, y), down, 0, Offset(0f, was), true, isInitiallyConsumed = stolen))))
        }
    }

    @Test fun `손을 떼면 놓은 것`() { val h = Hand(); h.send(12f, 0f); h.send(12f, 12f, down = false); h.send(30f, 12f); assertEquals(listOf("12", "놓음"), h.did) }
    @Test fun `시스템이 가져가면 그만둔 것`() { val h = Hand(); h.send(12f, 0f); h.send(12f, 12f, down = false, stolen = true); h.send(30f, 12f); assertEquals(listOf("12", "취소"), h.did) }
    @Test fun `그 손가락이 사라져도 그만둔 것`() { val h = Hand(); h.send(5f, 0f, id = 2); assertEquals(listOf("취소"), h.did) }
}
