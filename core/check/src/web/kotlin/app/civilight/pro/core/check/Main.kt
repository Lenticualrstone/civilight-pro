package app.civilight.pro.core.check

import org.junit.AssumptionViolatedException

private fun quit(code: Int): Unit = js("process.exit(code)")

private val WebCases = UnsentCases + KeptCases

/** 흉내 확인(:core:jvm) → 웹의 셈(web/src/unsent) → 앱에서 옮겨 온 시험. 하나라도 틀리면 1로 끝난다. */
fun main() {
    installBlocking()
    var bad = 0
    var skipped = 0
    for (c in ShimCases + WebCases + AppCases) {
        try {
            runBlocking { c.run() }
        } catch (e: AssumptionViolatedException) {
            skipped++
            println("건너뜀 ${c.name}: ${e.message}")
        } catch (e: Throwable) {
            bad++
            println("틀림 ${c.name}: ${e.message ?: e}")
            println(e.stackTraceToString().lines().drop(1).take(12).joinToString("\n"))
        }
    }
    println("시험 ${ShimCases.size + WebCases.size + AppCases.size}개(흉내 ${ShimCases.size} · 웹 ${WebCases.size} · 앱 ${AppCases.size}) · 건너뜀 $skipped · 틀림 $bad")
    if (bad > 0) quit(1)
}
