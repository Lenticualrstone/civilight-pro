package java.lang

import app.civilight.pro.core.jvm.nowMillis
import app.civilight.pro.core.jvm.nowNanos

object System {
    fun currentTimeMillis(): Long = nowMillis()

    /** 실제와 달리 같은 값이 두 번 나오지 않는다(브라우저 시계가 거칠어서). */
    fun nanoTime(): Long = nowNanos()

    fun lineSeparator(): String = "\n"

    /** 같은 물건이면 늘 같은 값. null은 0. 웹에는 물건의 주소가 없어 종류가 같은 것끼리는 값도 같다(실제는 대개 다름). */
    fun identityHashCode(x: Any?): Int = if (x == null) 0 else x::class.hashCode()

    /** 앱이 쓰는 배열만: 바이트 · 글자 · 수 · 물건. 겹치는 자리도 실제처럼 옳게 옮긴다. */
    fun arraycopy(src: Any, srcPos: Int, dest: Any, destPos: Int, length: Int) {
        val end = srcPos + length
        when {
            src is ByteArray && dest is ByteArray -> src.copyInto(dest, destPos, srcPos, end)
            src is CharArray && dest is CharArray -> src.copyInto(dest, destPos, srcPos, end)
            src is IntArray && dest is IntArray -> src.copyInto(dest, destPos, srcPos, end)
            src is LongArray && dest is LongArray -> src.copyInto(dest, destPos, srcPos, end)
            src is FloatArray && dest is FloatArray -> src.copyInto(dest, destPos, srcPos, end)
            src is DoubleArray && dest is DoubleArray -> src.copyInto(dest, destPos, srcPos, end)
            src is Array<*> && dest is Array<*> -> @Suppress("UNCHECKED_CAST") src.copyInto(dest as Array<Any?>, destPos, srcPos, end)
            else -> throw ClassCastException("arraycopy: 배열의 종류가 다름")
        }
    }
}
