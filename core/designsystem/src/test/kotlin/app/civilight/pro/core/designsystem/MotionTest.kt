package app.civilight.pro.core.designsystem

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class MotionTest {
    @Test fun `고무줄은 끝 안에서는 손가락 그대로 · 넘으면 정한 만큼까지만`() {
        assertEquals(0.4f, rubber(0.4f, 0f, 1f, 0.1f))
        val little = rubber(1.02f, 0f, 1f, 0.1f); val far = rubber(9f, 0f, 1f, 0.1f)
        assertTrue(little > 1f && little < 1.02f)
        assertTrue(far > little && far < 1.1f)
        assertEquals(-(far - 1f), rubber(-8f, 0f, 1f, 0.1f), 1e-5f)
    }

    @Test fun `세게 던져도 놓일 자리를 넘지 않는다`() {
        assertEquals(-900f, landing(-900f, 400f))
        val v = landing(-90_000f, -100f)
        // 감쇠 1의 스프링이 자리를 넘지 않는 한계: 빠르기 ≤ 거리 × √세기.
        assertTrue(v > -90_000f && -v <= 100f * kotlin.math.sqrt(CvMotion.SLOW) + 0.01f)
        assertEquals(0f, landing(500f, 0f), 0f)
    }

    @Test fun `되돌린 뒤의 글은 무엇을 되돌렸는지 남긴다`() {
        assertEquals("대사 되돌림", undone("대사 삭제됨"))
        assertEquals("속성 「나이」 되돌림", undone("속성 「나이」 삭제됨"))
        assertEquals("연결 되돌림", undone("연결 끊김"))
        assertEquals("이동 되돌림", undone("보관함으로 이동됨"))
        assertEquals("「여름 / 겨울」 이동 되돌림", undone("「여름 / 겨울」 보관함으로 이동됨"))
        assertEquals("이동 되돌림", undone("「둘째 장 끝」으로 이동됨"))
        assertEquals("보내기 되돌림", undone("원고로 보냄"))
        assertEquals("「가」 숨김 되돌림", undone("「가」 숨김"))
        assertEquals("「가」 숨김 해제 되돌림", undone("「가」 숨김 해제됨"))
        assertEquals("보관 해제 되돌림", undone("보관 해제됨"))
        assertEquals("자동 정렬 되돌림", undone("자동 정렬됨"))
        assertEquals("고친 대사 되돌림", undone("고친 대사 저장됨"))
        assertEquals("순서 되돌림", undone("순서 변경됨"))
        assertEquals("되돌림", undone("연도 변경됨 · 312년 → 320년"))
        assertEquals("되돌림", undone("연도 변경됨 · 312년 → 때 모름 · 대신 보일 글은 그대로"))
        assertEquals("블록 3개 되돌림", undone("블록 3개 삭제됨"))
        assertEquals("「등대지기」 되돌림", undone("「등대지기」 뺌"))
        assertEquals("되돌림", undone("삭제됨"))
    }

    // 높이 1000, 화면 1000인 시트: 절반에서 600이 보이므로 400만큼 내려가 있다.
    private fun sheet(halved: Boolean, at: Float? = null) = SheetRest().apply {
        room = 1000f
        measured(1000f, halved) { runBlocking { y.snapTo(it) } }
        if (at != null) runBlocking { y.snapTo(at) }
    }

    @Test fun `사이드 보기는 절반에서 열린다`() {
        assertEquals(400f, sheet(true).y.value)
        assertEquals(1f, sheet(true).shade)
        assertEquals(0f, sheet(false).y.value)
    }

    @Test fun `짧은 시트는 절반이 곧 전체`() {
        val r = SheetRest().apply { room = 1000f; measured(500f, true) { runBlocking { y.snapTo(it) } } }
        assertEquals(0f, r.y.value)
        assertEquals(500f, r.next(900f, 400f, true))
    }

    @Test fun `던지면 그쪽의 다음 자리`() {
        assertEquals(0f, sheet(true).next(-500f, 400f, true))
        assertEquals(1000f, sheet(true).next(500f, 400f, true))
        assertEquals(400f, sheet(true, 0f).next(500f, 400f, true))
        assertEquals(1000f, sheet(false).next(500f, 400f, true))
    }

    @Test fun `살며시 놓으면 가까운 자리`() {
        assertEquals(0f, sheet(true, 150f).next(0f, 400f, true))
        assertEquals(400f, sheet(true, 480f).next(0f, 400f, true))
        assertEquals(1000f, sheet(true, 800f).next(0f, 400f, true))
    }

    @Test fun `닫을 수 없는 시트는 던져도 남는다`() {
        assertEquals(400f, sheet(true, 700f).next(3000f, 400f, false))
        assertEquals(0f, sheet(false).next(3000f, 400f, false))
    }

    @Test fun `내려갈수록 막이 옅어진다`() {
        assertEquals(0.5f, sheet(false, 500f).shade)
        assertEquals(0.5f, sheet(true, 700f).shade)
    }

    @Test fun `내용이 길어져도 절반에서 보이는 만큼은 그대로`() {
        val r = sheet(true)
        r.measured(1400f, true) { runBlocking { r.y.snapTo(it) } }
        assertEquals(600f, r.height - r.y.value)
    }

    @Test fun `동작 줄이기에서는 놓은 자리로 바로`() = runBlocking {
        val r = sheet(true).apply { calm = true }
        r.go(0f, -900f)
        assertEquals(0f, r.y.value)
        assertEquals(false, r.low)
        r.go(r.halfAt, 0f)
        assertEquals(400f, r.y.value)
    }
}
