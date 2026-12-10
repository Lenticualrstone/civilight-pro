package app.civilight.pro.core.format

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** 웹 파일 층(MemoryVfs · SubVfs)이 안드로이드 DiskVfs와 같은 결과를 주는지. */
class MemoryVfsTest {
    private fun sample() = MemoryVfs(mapOf(
        "settings.json" to "{}".encodeToByteArray(),
        "projects/a/project.json" to "{}".encodeToByteArray(),
        "projects/a/scenarios/c1/blocks.jsonl" to ByteArray(0),
        "projects/b/project.json" to "{}".encodeToByteArray(),
    ))

    @Test fun subListOfRoot() {
        val projects = sample().sub("projects")
        assertEquals(listOf("a", "b"), projects.list("").sorted())
        assertTrue(projects.isDir("a"))
        assertEquals(listOf("project.json", "scenarios"), projects.sub("a").list("").sorted())
    }

    @Test fun walkFilesThroughSub() {
        val a = sample().sub("projects").sub("a")
        assertEquals(listOf("project.json", "scenarios/c1/blocks.jsonl"), a.walkFiles().sorted())
    }

    @Test fun changeEventsCarryPath() {
        val seen = mutableListOf<Pair<String, Boolean>>()
        val fs = sample()
        fs.onChange = { p, b -> seen += p to (b != null) }
        fs.sub("projects").writeAtomic("c/project.json", "{}")
        fs.sub("projects").deleteRecursively("a")
        assertEquals(listOf("projects/c/project.json" to true, "projects/a/project.json" to false, "projects/a/scenarios/c1/blocks.jsonl" to false), seen)
    }
}
