package app.civilight.pro.core.data

import kotlinx.coroutines.CoroutineDispatcher

/** 파일 · 그림 읽기처럼 화면을 막으면 안 되는 일(안드로이드 IO, 웹 Default). 저장소의 [Io]는 이것을 한 줄로 줄인 것. 공통 코드는 `Dispatchers.IO` 대신 이것을 쓴다. */
expect val IoDispatcher: CoroutineDispatcher

/** 화면 쪽 디스패처(안드로이드 Main.immediate, 웹 Main). */
internal expect val MainDispatcher: CoroutineDispatcher

/** 여러 스레드에서 같이 만지는 목록을 잠그고 부른다(웹은 스레드 하나라 그냥 부름). */
internal expect fun <T> locked(lock: Any, block: () -> T): T
