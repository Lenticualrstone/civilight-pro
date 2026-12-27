package app.civilight.pro.core.jvm

private fun jsNow(): Double = js("Date.now()")
private fun jsPerf(): Double = js("performance.now()")
private fun jsPart(ms: Double, part: Int): Int =
    js("{ const d = new Date(ms); return [d.getFullYear(), d.getMonth() + 1, d.getDate(), d.getHours(), d.getMinutes(), d.getSeconds()][part]; }")

internal fun nowMillis(): Long = jsNow().toLong()

private var lastNano = 0L

/** 브라우저 시계는 0.1ms(어떤 곳은 1ms)로 거칠다. 앱이 이 값을 임시 폴더 이름으로도 쓰므로 부를 때마다 반드시 늘어나게 한다. */
internal fun nowNanos(): Long {
    val now = (jsPerf() * 1_000_000).toLong()
    lastNano = if (now > lastNano) now else lastNano + 1
    return lastNano
}

/** 기기 시간대의 [년, 월, 일, 시, 분, 초](zip 항목의 시각). */
internal fun localTime(ms: Long): IntArray = ms.toDouble().let { t -> IntArray(6) { jsPart(t, it) } }
