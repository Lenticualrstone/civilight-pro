package org.junit

/** 이 자리에서는 할 수 없는 시험. 틀린 것으로 세지 않는다. */
class AssumptionViolatedException(message: String?) : RuntimeException(message)

object Assume {
    fun assumeTrue(message: String, ok: Boolean) { if (!ok) throw AssumptionViolatedException(message) }
    fun assumeFalse(message: String, no: Boolean) = assumeTrue(message, !no)
}
