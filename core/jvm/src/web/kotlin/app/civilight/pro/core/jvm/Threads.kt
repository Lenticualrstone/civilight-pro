@file:OptIn(kotlin.contracts.ExperimentalContracts::class)

package app.civilight.pro.core.jvm

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/** 웹은 한 줄이라 잠글 것이 없다. */
inline fun <R> synchronized(@Suppress("UNUSED_PARAMETER") lock: Any, block: () -> R): R {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    return block()
}

/** 웹은 한 줄이라 뜻이 없다. */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
annotation class Volatile

/** 웹에는 파일 일만 하는 줄이 따로 없다. 화면이 도는 사이사이에 돈다. */
val Dispatchers.IO: CoroutineDispatcher get() = Default
