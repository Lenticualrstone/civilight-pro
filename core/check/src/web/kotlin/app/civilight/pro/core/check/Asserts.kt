@file:OptIn(kotlin.contracts.ExperimentalContracts::class)

package app.civilight.pro.core.check

import app.civilight.pro.core.jvm.MemoryDisk
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.contracts.contract
import kotlin.math.abs

/*
 * kotlin.test 가운데 앱 시험이 쓰는 이름(새 라이브러리를 더하지 않으려고 직접 둠). 옮길 때 import의 `kotlin.test.`만 이 꾸러미로 바뀐다.
 */

@Target(AnnotationTarget.FUNCTION)
annotation class Test

fun fail(message: String? = null): Nothing = throw AssertionError(message)

fun <T> assertEquals(expected: T, actual: T, message: String? = null) { if (expected != actual) fail(says(message, "기대 <$expected>, 나온 것 <$actual>")) }
fun assertEquals(expected: Float, actual: Float, absoluteTolerance: Float, message: String? = null) { if (!(abs(expected - actual) <= absoluteTolerance)) fail(says(message, "기대 <$expected ± $absoluteTolerance>, 나온 것 <$actual>")) }
fun assertEquals(expected: Double, actual: Double, absoluteTolerance: Double, message: String? = null) { if (!(abs(expected - actual) <= absoluteTolerance)) fail(says(message, "기대 <$expected ± $absoluteTolerance>, 나온 것 <$actual>")) }
fun <T> assertNotEquals(illegal: T, actual: T, message: String? = null) { if (illegal == actual) fail(says(message, "같으면 안 되는 값 <$actual>")) }
fun <T> assertSame(expected: T, actual: T, message: String? = null) { if (expected !== actual) fail(says(message, "같은 물건이어야 함 <$expected>, 나온 것 <$actual>")) }
fun assertTrue(actual: Boolean, message: String? = null) {
    contract { returns() implies actual }
    if (!actual) fail(says(message, "참이어야 함"))
}
fun assertFalse(actual: Boolean, message: String? = null) {
    contract { returns() implies !actual }
    if (actual) fail(says(message, "거짓이어야 함"))
}
fun assertNull(actual: Any?, message: String? = null) { if (actual != null) fail(says(message, "null이어야 함, 나온 것 <$actual>")) }
fun <T : Any> assertNotNull(actual: T?, message: String? = null): T {
    contract { returns() implies (actual != null) }
    return actual ?: fail(says(message, "null이면 안 됨"))
}
inline fun <reified T> assertIs(value: Any?, message: String? = null): T {
    contract { returns() implies (value is T) }
    if (value !is T) fail("${message.orEmpty()} ${T::class.simpleName}이어야 함, 나온 것 <$value>")
    return value
}
fun assertContentEquals(expected: ByteArray?, actual: ByteArray?, message: String? = null) { if (!expected.contentEquals(actual)) fail(says(message, "바이트가 다름(${expected?.size} · ${actual?.size})")) }
fun <T> assertContentEquals(expected: Iterable<T>?, actual: Iterable<T>?, message: String? = null) = assertEquals(expected?.toList(), actual?.toList(), message)

inline fun <reified T : Throwable> assertFailsWith(message: String? = null, block: () -> Unit): T {
    try {
        block()
    } catch (e: Throwable) {
        if (e is T) return e
        throw AssertionError("${message.orEmpty()} 던져야 할 것 ${T::class.simpleName}, 던진 것 $e")
    }
    fail("${message.orEmpty()} 던져야 할 것 ${T::class.simpleName}, 아무것도 던지지 않음")
}

private fun says(message: String?, what: String) = if (message == null) what else "$message — $what"

/** 임시 폴더마다 새 메모리 디스크 하나. */
@Suppress("UnusedReceiverParameter")
fun Files.createTempDirectory(prefix: String): Path = File(MemoryDisk(prefix).root, "tmp").apply { mkdirs() }.toPath()

/** 시험 하나. */
class Case(val name: String, val run: suspend () -> Unit)

/** 실제의 `File.parentFile`은 물음표 없는 자바 값이라 시험이 `parentFile.mkdirs()`처럼 바로 쓴다. */
fun File?.mkdirs(): Boolean = this!!.mkdirs()
fun File?.delete(): Boolean = this!!.delete()
