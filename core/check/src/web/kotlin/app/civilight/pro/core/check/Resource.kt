@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package app.civilight.pro.core.check

import app.civilight.pro.core.jvm.MemoryDisk
import java.io.File
import kotlin.io.encoding.Base64

private val shelf by lazy { MemoryDisk("resources", AppResources.mapValues { Base64.decode(it.value) }) }

/** 앱 시험의 `javaClass.getResource(path)!!.toURI()` 자리: 메모리 디스크에 푼 자료의 경로. */
internal fun resource(path: String): String = File(shelf.root, path.removePrefix("/")).path
