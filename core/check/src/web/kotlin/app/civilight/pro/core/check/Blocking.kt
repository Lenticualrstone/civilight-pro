package app.civilight.pro.core.check

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/*
 * 웹에는 줄이 하나라 `runBlocking`이 없다. 앱의 시험은 「기다리며 서 있기」로 짜여 있으므로 node에서만 되는 꾀를 쓴다:
 * 코루틴이 다음 할 일을 맡기는 두 자리(process.nextTick · setTimeout)를 가로채 두었다가, 서 있는 동안 그 자리에서 돌린다.
 * 앱의 코드와 코루틴 라이브러리는 그대로이고 시험의 글자도 그대로 옮겨진다.
 */

private fun jsInstall(): Unit = js(
    """{
  const ticks = [], timers = [], tick = process.nextTick, wait = globalThis.setTimeout, cancel = globalThis.clearTimeout;
  let id = 1000000;
  const step = () => {
    if (ticks.length) { ticks.shift()(); return true; }
    const now = Date.now();
    let next = -1;
    for (let i = 0; i < timers.length; i++) if (timers[i].at <= now && (next < 0 || timers[i].at < timers[next].at)) next = i;
    if (next < 0) return false;
    timers.splice(next, 1)[0].f();
    return true;
  };
  const drain = () => { while (step()) {} if (timers.length) wait(drain, 1); };
  process.nextTick = (f, ...a) => { ticks.push(() => f(...a)); tick.call(process, drain); };
  globalThis.setTimeout = (f, ms, ...a) => { timers.push({ id: ++id, at: Date.now() + (ms || 0), f: () => f(...a) }); wait(drain, ms || 0); return id; };
  globalThis.clearTimeout = (t) => { const i = timers.findIndex((x) => x.id === t); if (i >= 0) timers.splice(i, 1); else cancel(t); };
  globalThis.civilightCheck = { step: step, idle: () => ticks.length === 0 && timers.length === 0 };
}""",
)
private fun jsStep(): Boolean = js("globalThis.civilightCheck.step()")
private fun jsIdle(): Boolean = js("globalThis.civilightCheck.idle()")
private fun jsNow(): Double = js("performance.now()")

/** 시험을 시작하기 전에 한 번. */
internal fun installBlocking() = jsInstall()

/** 서 있는 줄에서 돌 일(시험의 몸). 맡겨진 일 속에서 이어지지 않아, 그 안에서 다시 서 있어도 멈추지 않는다(실제의 줄마다 하나인 고리와 같음). */
private object Here : CoroutineDispatcher() {
    private val waiting = ArrayDeque<Runnable>()
    override fun dispatch(context: CoroutineContext, block: Runnable) { waiting.addLast(block) }
    fun step(): Boolean = waiting.removeFirstOrNull()?.run() != null
}

/** [block]이 끝날 때까지 여기 서서 맡겨진 일을 돌린다. */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> runBlocking(block: suspend CoroutineScope.() -> T): T {
    val job = CoroutineScope(SupervisorJob() + Here).async(block = block)
    waitUntil { job.isCompleted }
    return job.getCompleted()
}

/** [ready]가 될 때까지 여기 서서 맡겨진 일을 돌린다. 더 돌 일이 없으면 틀림으로 알린다. */
internal fun waitUntil(ready: () -> Boolean) {
    while (!ready()) if (!Here.step() && !jsStep() && jsIdle()) error("끝나지 않는 일을 기다림")
}

object Thread {
    /** 실제로는 다른 줄이 그동안 돈다. 여기서는 그 시간만큼 맡겨진 일을 돌린다. */
    fun sleep(millis: Long, nanos: Int = 0) {
        val end = jsNow() + millis + nanos / 1e6
        while (jsNow() < end) jsStep()
    }
}
