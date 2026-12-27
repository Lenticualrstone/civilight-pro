package app.civilight.pro.core.check

import app.civilight.pro.web.KeptPhones
import app.civilight.pro.web.KeptPhones.Key
import kotlin.random.Random

private const val DAY = 24 * 60 * 60 * 1000L
private const val PHONE = "phone-one-1"

private fun Random.text(n: Int) = (1..n).map { "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"[nextInt(64)] }.joinToString("")
private fun Random.key() = KeptPhones.key(text(16), text(22))!!

/** 「이 컴퓨터 기억」의 장부(`web/src/unsent` Kept.kt). 휴대폰 쪽 짝은 앱의 `core/link` KeptTest. */
internal val KeptCases: List<Case> = listOf(
    Case("기억: 적고 읽으면 그대로, 깨진 것은 빈 장부") {
        val r = Random(1)
        val b = KeptPhones().keep(PHONE, "갤럭시 \"폴드\"", r.key(), 5 * DAY, "browser-1").keep("phone-two-2", "둘째", r.key(), 6 * DAY, "browser-x")
        assertEquals("browser-1", b.me)
        assertEquals(listOf("phone-two-2", PHONE), b.phones.map { it.id })
        assertEquals(b, KeptPhones.read(b.write()))
        for (bad in listOf(null, "", "망가짐", "[]", """{"v":1}""", """{"v":1,"me":"browser-1","phones":[{"id":"x"}]}""")) assertEquals(KeptPhones(), KeptPhones.read(bad))
        assertNull(KeptPhones.key("짧음", r.text(22)))
        assertNull(KeptPhones.key(r.text(16), r.text(21)))
        assertNull(KeptPhones().write(), "적을 것이 없으면 자리째 지운다")
    },
    Case("기억: 새 열쇠를 적어도 앞의 것을 버리지 않고, 들어온 것만 남긴다") {
        val r = Random(2)
        val (a, b, c) = List(3) { r.key() }
        var w = KeptPhones().keep(PHONE, "폴드", a, 1, "browser-1").entered(a.room, 2).keep(PHONE, "폴드", b, 3, "browser-x")
        assertEquals(listOf(b, a), w.rooms)
        // 답이 휴대폰에 닿지 않아 앞의 열쇠로 다시 왔다.
        w = w.entered(a.room, 4)
        assertEquals(listOf(a), w.rooms)
        w = w.keep(PHONE, "폴드", c, 5, "browser-x")
        assertEquals(listOf(c, a), w.rooms)
        // 새 열쇠로 왔으면 앞의 것은 다시 쓸 수 없다.
        w = w.entered(c.room, 6)
        assertEquals(listOf(c), w.rooms)
        assertEquals(6L, w.phones.single().lastUsed)
        assertNull(w.of(a.room))
        assertEquals(w, w.entered(a.room, 7), "모르는 방")
    },
    Case("기억: 30일 안 쓰면 지우고, 지운 뒤에는 이름도 남기지 않는다") {
        val r = Random(3)
        val w = KeptPhones().keep(PHONE, "폴드", r.key(), 100 * DAY, "browser-1").keep("phone-two-2", "둘째", r.key(), 101 * DAY, "browser-x")
        assertEquals(2, w.fresh(130 * DAY - 1).phones.size)
        assertEquals(listOf("phone-two-2"), w.fresh(130 * DAY).phones.map { it.id })
        assertEquals(KeptPhones(), w.fresh(131 * DAY))
        assertEquals(50 * DAY, w.fresh(50 * DAY).phones[0].lastUsed, "시계를 되돌리면 지금 쓴 것으로")
        assertEquals(1, w.forget(PHONE).phones.size)
        assertEquals(KeptPhones(), w.forget(PHONE).forget("phone-two-2"))
    },
    Case("기억: 휴대폰은 셋까지, 오래된 것부터 빠진다") {
        val r = Random(4)
        var w = KeptPhones()
        for (i in 1..5) w = w.keep("phone-number-$i", "$i", r.key(), i.toLong(), "browser-1")
        assertEquals(listOf("5", "4", "3"), w.phones.map { it.device })
    },
    Case("기억: 어느 쪽지에서 끊겨도 휴대폰의 열쇠는 웹이 기다리는 것 가운데 있다") {
        val t = Tally()
        for (seed in 1..3000) assertNull(walk(seed, t), "씨앗 $seed")
        assertTrue(t.entered > 10_000 && t.lostAnswers > 5_000, "시험이 비어 있음: ${t.entered} · ${t.lostAnswers}")
        // 앞의 열쇠를 바로 버리는 장부라면 같은 되풀이가 어긋남을 찾아낸다.
        assertTrue((1..200).any { walk(it, Tally(), dropOld = true) != null }, "시험이 어긋남을 찾지 못함")
    },
)

private class Tally(var entered: Int = 0, var lostAnswers: Int = 0)

/**
 * 25번 이어 보며 쪽지를 아무 데서나 잃고 웹의 저장도 가끔 실패하게 한다. 휴대폰의 열쇠를 웹이 모르게 되면 몇 번째인지, 끝까지 맞으면 null.
 * 휴대폰의 규칙(앱 KeptBook): 열쇠는 하나, 웹의 답을 받은 뒤에만 바꾼다.
 */
private fun walk(seed: Int, t: Tally, dropOld: Boolean = false): Int? {
    val r = Random(seed)
    var phone: Key? = null
    var web: KeptPhones
    var disk: String? = null
    var now = 0L
    var piled = 0 // 휴대폰의 열쇠 뒤로 쌓인 새 열쇠
    for (turn in 1..25) {
        now += r.nextLong(3 * DAY)
        web = KeptPhones.read(disk).fresh(now) // 창을 새로 열었다
        val full = r.nextInt(10) == 0 // 저장소가 꽉 참
        fun save(next: KeptPhones): Boolean { if (!full) { web = next; disk = next.write() }; return !full }
        val mine = phone
        if (mine != null && mine !in web.rooms) return turn
        if (mine != null && (piled >= 3 || r.nextInt(5) > 0)) {
            if (r.nextInt(6) == 0) continue // 채널이 열리기 전에 그만둠
            if (save(web.entered(mine.room, now))) piled = 0
            t.entered++
        } // 아니면 QR로 다시 이음: 휴대폰의 열쇠가 무엇인지 웹은 모른다
        val fresh = r.key()
        if (r.nextInt(4) == 0) continue // keep이 닿지 않음
        val before = if (dropOld) web.forget(PHONE) else web
        if (!save(before.keep(PHONE, "폴드", fresh, now, "browser-1"))) continue // 적지 못하면 답하지 않는다
        piled++
        if (r.nextInt(3) == 0) { t.lostAnswers++; continue } // kept가 닿지 않음
        phone = fresh
        piled = 0
    }
    return null
}
