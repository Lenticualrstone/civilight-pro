package app.civilight.pro.core.data; import java.lang.*; import app.civilight.pro.core.jvm.*; import app.civilight.pro.core.check.*

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import app.civilight.pro.core.check.runBlocking
import app.civilight.pro.core.check.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.LinkedBlockingQueue
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import app.civilight.pro.core.check.assertEquals
import app.civilight.pro.core.check.assertFailsWith

class ReadingFileTest {
    private fun bytes(n: Int) = ByteArrayInputStream(ByteArray(n))

    @Test fun tellsEachPercentOnce() {
        val told = ArrayList<Float>()
        val s = ReadingFile(bytes(400), null, told::add, size = 400)
        val buf = ByteArray(1)
        while (s.read(buf, 0, 1) >= 0) Unit
        assertEquals(101, told.size)
        assertEquals(0f to 1f, told.first() to told.last())
    }

    @Test fun saysNothingWhenSizeIsUnknown() {
        val told = ArrayList<Float>()
        ReadingFile(bytes(40), null, told::add).readBytes()
        assertEquals(emptyList(), told)
    }

    @Test fun stopsAtTheNextReadAfterCancel() {
        val job = Job()
        val s = ReadingFile(bytes(400), job, {}, size = 400)
        s.read(ByteArray(8))
        job.cancel()
        assertFailsWith<CancellationException> { s.read(ByteArray(8)) }
    }

    /** 다 풀고 돌려주려는 바로 그때 그만두어도 풀어 둔 것이 남지 않는다. */
    @Test fun leavesNothingWhenCancelledAfterUnpacking() {
        val device = Device().apply { project050() }
        val repo = device.start()
        val file = ByteArrayOutputStream().also { out -> runBlocking { repo.exportCvlt("prj_a") { out } } }.toByteArray()
        val queue = LinkedBlockingQueue<Runnable>()
        val screen = object : CoroutineDispatcher() { override fun dispatch(context: CoroutineContext, block: Runnable) = queue.put(block) }
        val job = CoroutineScope(screen).launch { repo.prepareImport { file.inputStream() } }
        queue.take().run()
        val back = queue.take()
        val staged = { device.file("staging").listFiles().orEmpty().size }
        assertEquals(1, staged())
        job.cancel()
        back.run()
        device.idle()
        assertEquals(0, staged())
    }
}
