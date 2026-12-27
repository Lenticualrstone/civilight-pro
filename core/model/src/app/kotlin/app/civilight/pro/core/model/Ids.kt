package app.civilight.pro.core.model; import java.lang.*; import app.civilight.pro.core.jvm.*

import kotlin.random.Random

/** 정렬 가능한 짧은 id: 접두어 + 시각(36진) + 무작위. 파일 경로에 그대로 쓴다(소문자 영숫자 · `_`). */
object Ids {
    private const val ALPHA = "0123456789abcdefghijklmnopqrstuvwxyz"

    fun new(prefix: String, now: Long = System.currentTimeMillis()): String {
        val time = now.toString(36)
        val rand = buildString { repeat(6) { append(ALPHA[Random.nextInt(ALPHA.length)]) } }
        return "${prefix}_$time$rand"
    }

    fun project() = new("prj")
    fun page() = new("pg")
    fun chapter() = new("ch")
    fun block() = new("b")
    fun pageBlock() = new("k")
    fun node() = new("n")
    fun edge() = new("e")
    fun category() = new("cat")
    fun note() = new("nt")
    fun map() = new("map")
    fun trash() = new("tr")

    /** [new]가 지은 모양인지(접두어 + 시각 + 무작위 여섯 자). 그런 id는 두 번 나오지 않는다 — 손으로 만든 파일은 장마다 `b1`부터 다시 셀 수 있다. */
    fun isMade(id: String): Boolean = id.substringAfter('_', "").let { it.length in 13..20 && it.all { c -> c in ALPHA } }

    /** 경로로 써도 안전한지. */
    fun isSafe(id: String) = id.isNotEmpty() && id.length <= 64 && id.all { it in ALPHA || it == '_' || it == '-' }
}
