package app.civilight.pro.core.effects.light

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LightFieldTest {
    /** 시안의 식(lux_field.js)을 그대로 돌려 얻은 값. 색 묶음 · 어둡게 · 폭 · 높이 · 시각 · 키 · 솟음 · 솟은 자리 · 가로(폭의 배) · 바닥에서의 높이 · 빨강 · 초록 · 파랑 · 짙기. */
    private val golden = """
        0, 0, 475, 751, 12, 1, 0, 0.5, 0.05, 4, 0.89595, 0.41174, 0.38633, 0.64062
        0, 0, 475, 751, 12, 1, 0, 0.5, 0.31, 18, 0.74775, 0.28287, 0.62317, 0.59696
        0, 0, 475, 751, 12, 1, 0, 0.5, 0.5, 30, 0.3899, 0.43909, 0.79594, 0.4753
        0, 0, 475, 751, 12, 1, 0, 0.5, 0.72, 47, 0.27921, 0.36013, 0.8399, 0.10658
        0, 0, 475, 751, 12, 1, 0, 0.5, 0.93, 12, 0.49976, 0.29244, 0.80828, 0.29763
        0, 1, 475, 751, 12, 1, 0, 0.5, 0.05, 4, 1, 0.60873, 0.57388, 0.5622
        0, 1, 475, 751, 12, 1, 0, 0.5, 0.31, 18, 0.8906, 0.43008, 0.79608, 0.48715
        0, 1, 475, 751, 12, 1, 0, 0.5, 0.5, 30, 0.59407, 0.66332, 0.99723, 0.48671
        0, 1, 475, 751, 12, 1, 0, 0.5, 0.72, 47, 0.37826, 0.50683, 0.99972, 0.14921
        0, 1, 475, 751, 12, 1, 0, 0.5, 0.93, 12, 0.66839, 0.48243, 0.96424, 0.38955
        1, 0, 668, 688, 31.7, 1, 0, 0.5, 0.05, 4, 0.58309, 0.21591, 0.68932, 0.45392
        1, 0, 668, 688, 31.7, 1, 0, 0.5, 0.31, 18, 0.81097, 0.36924, 0.30771, 0.25085
        1, 0, 668, 688, 31.7, 1, 0, 0.5, 0.5, 30, 0.58083, 0.53825, 0.28112, 0.20004
        1, 0, 668, 688, 31.7, 1, 0, 0.5, 0.72, 47, 0.10943, 0.56581, 0.48423, 0.43092
        1, 0, 668, 688, 31.7, 1, 0, 0.5, 0.93, 12, 0.09875, 0.51518, 0.65467, 0.6651
        1, 1, 475, 751, 100.3, 1, 0, 0.5, 0.05, 4, 0.78174, 0.52606, 0.64952, 0.57513
        1, 1, 475, 751, 100.3, 1, 0, 0.5, 0.31, 18, 0.79647, 0.40499, 0.70687, 0.50215
        1, 1, 475, 751, 100.3, 1, 0, 0.5, 0.5, 30, 0.83339, 0.67992, 0.44953, 0.47245
        1, 1, 475, 751, 100.3, 1, 0, 0.5, 0.72, 47, 0.6249, 0.74275, 0.81103, 0.68898
        1, 1, 475, 751, 100.3, 1, 0, 0.5, 0.93, 12, 0.49982, 0.59231, 0.8458, 0.60703
        0, 0, 459, 240, 6, 0.9, 0.7, 0.72, 0.05, 4, 0.53543, 0.36413, 0.75929, 0.71439
        0, 0, 459, 240, 6, 0.9, 0.7, 0.72, 0.31, 18, 0.26727, 0.36758, 0.83723, 0.22603
        0, 0, 459, 240, 6, 0.9, 0.7, 0.72, 0.5, 30, 0.55067, 0.28878, 0.79085, 0.16298
        0, 0, 459, 240, 6, 0.9, 0.7, 0.72, 0.72, 47, 0.80799, 0.36306, 0.57979, 0.10298
        0, 0, 459, 240, 6, 0.9, 0.7, 0.72, 0.93, 12, 0.89713, 0.41197, 0.39748, 0.37911
        1, 1, 443, 64, 6, 0.5, 0, 0.5, 0.05, 4, 0.39443, 0.65053, 0.84276, 0.65828
        1, 1, 443, 64, 6, 0.5, 0, 0.5, 0.31, 18, 0.4378, 0.833, 0.66312, 0.43711
        1, 1, 443, 64, 6, 0.5, 0, 0.5, 0.5, 30, 0.48774, 0.77824, 0.83982, 0.27335
        1, 1, 443, 64, 6, 0.5, 0, 0.5, 0.72, 47, 0.80877, 0.45571, 0.65955, 0.04628
        1, 1, 443, 64, 6, 0.5, 0, 0.5, 0.93, 12, 0.71476, 0.40018, 0.80347, 0.49656
    """.trim().split(",", "\n").map { it.trim().toDouble() }

    @Test
    fun `멈춘 그림의 식이 시안과 같음`() {
        val f = LightField()
        val c = FloatArray(4)
        for (n in golden.indices step 14) {
            fun g(i: Int) = golden[n + i].toFloat()
            val pose = LightPose().apply { k = g(5); ba = g(6); bx = g(7); bw = .17f }
            f.frame(g(2), g(3), golden[n + 4], g(1) > 0, LightPalette.entries[golden[n].toInt()], pose)
            f.still(g(2) * g(8), g(3) - g(9), c)
            assertTrue(abs(c[3] - g(13)) < .002f, "짙기 ${n / 14}: ${c[3]} · ${g(13)}")
            if (g(13) > 0) for (i in 0..2) assertTrue(abs(c[i] - g(10 + i)) < .003f, "색 ${n / 14}/$i: ${c[i]} · ${g(10 + i)}")
        }
    }

    @Test
    fun `글 자리의 가림은 한도를 넘지 않음`() {
        val v = LightVeil(64f, .22f, 1f, link = false)
        assertEquals(1f, v.at(200f, 750f, 475f, 751f), .001f)
        assertEquals(.22f, v.at(200f, 400f, 475f, 751f), .001f)
        assertEquals(1f, v.at(2f, 400f, 475f, 751f), .001f)
        // 둘레를 타는 동안(가림을 내림)에도 네 변의 가장자리는 똑같이 온전하고, 글 자리(24 안쪽)는 한도
        v.z = -48f
        for (p in listOf(200f to 749f, 200f to 2f, 2f to 400f, 473f to 400f)) assertEquals(1f, v.at(p.first, p.second, 475f, 751f), .001f)
        for (p in listOf(200f to 727f, 200f to 24f, 24f to 400f, 451f to 400f)) assertEquals(.22f, v.at(p.first, p.second, 475f, 751f), .001f)
        val p = LightVeil(32f, .4f, .92f, link = true)
        assertEquals(.92f, p.at(200f, 220f, 459f, 240f), .001f)
        assertEquals(0f, p.at(200f, 40f, 459f, 240f), .001f)
        // 연결의 바닥에 고인 빛은 양끝도 가운데와 같은 가림(토막 없음), 둘레를 돌 때만 가장자리가 온전함
        assertEquals(.92f, p.at(2f, 215f, 459f, 240f), .001f)
        assertEquals(1f, p.at(2f, 215f, 459f, 240f, ring = 1f), .001f)
    }

    private fun run(light: PaperLight, seconds: Float, calm: Boolean = false, frame: () -> Unit = {}): Pace {
        var pace = Pace.Full
        repeat((seconds * 120).toInt()) { pace = light.step(1 / 120f, calm, still = false); frame() }
        return pace
    }

    @Test
    fun `메인 홈의 빛은 0점3초에 켜지고 쉬엄쉬엄 돎`() {
        val light = PaperLight()
        assertEquals(Pace.Stop, run(light, .1f))
        light.home = true
        run(light, .35f)
        assertEquals(1f, light.pose.a)
        assertEquals(Pace.Slow, run(light, 1f))
        light.home = false
        assertEquals(Pace.Stop, run(light, 1f))
        assertEquals(0f, light.pose.a)
    }

    @Test
    fun `켜지고 꺼지는 것은 짙기만 바뀌고 도중에 뒤집혀도 튀지 않음`() {
        val light = PaperLight()
        var was = 0f
        repeat(40) { n ->
            light.home = n % 2 == 0
            run(light, .1f) {
                val p = light.pose
                assertTrue(abs(p.a - was) < .06f)
                assertTrue(p.k == 1f && p.lv == 0f && p.ba == 0f && p.loc == 0f)
                was = p.a
            }
        }
    }

    @Test
    fun `동작 줄이기에서는 켜진 뒤 멈춤`() {
        val light = PaperLight()
        light.home = true
        assertEquals(Pace.Stop, run(light, 1f, calm = true))
        assertEquals(1f, light.pose.a)
    }

    @Test
    fun `웹 연결의 빛이 떠 있으면 메인 홈의 빛은 꺼짐`() {
        val light = PaperLight()
        light.home = true
        run(light, 1f)
        light.covered = true
        assertEquals(Pace.Stop, run(light, 1f))
        assertEquals(0f, light.pose.a)
        light.covered = false
        run(light, 1f)
        assertEquals(1f, light.pose.a)
    }

    @Test
    fun `시작 장면이 걷히면 처음부터 옅게 켜짐`() {
        val light = PaperLight()
        light.home = true
        run(light, 1f)
        light.pour()
        run(light, .02f)
        assertTrue(light.pose.a < .1f)
        run(light, .35f)
        assertEquals(1f, light.pose.a)
    }

    @Test
    fun `테두리의 색은 고리로 이어짐`() {
        val c = ringTint(LightPalette.Book, dark = false, sky = false, n = 96)
        for (i in c.indices) {
            val a = c[i]; val b = c[(i + 1) % c.size]
            assertTrue(abs(a.red - b.red) < .05f && abs(a.green - b.green) < .05f && abs(a.blue - b.blue) < .05f)
        }
    }
}
