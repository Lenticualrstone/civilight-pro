package app.civilight.pro.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal actual val IoBase: CoroutineDispatcher = Dispatchers.IO
internal actual val MainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
internal actual fun <T> locked(lock: Any, block: () -> T): T = synchronized(lock, block)
