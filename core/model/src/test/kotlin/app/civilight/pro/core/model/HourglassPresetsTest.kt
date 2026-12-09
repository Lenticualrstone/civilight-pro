package app.civilight.pro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 프리셋 값은 시안 생성기(`design/detective-motion/gen/home.py` `preset_swatch`)를 그대로 돌려 얻은 값과 같아야 한다.
 * 순서: ① 한 빛 · ② 여러 빛 · ③ 짙은 유리 · ④ 짙은 시계, 칸은 시계 · 유리 · 액체 · 광원.
 */
class HourglassPresetsTest {
    private fun hx(s: String) = ColorValues.parse(s)!!
    private fun photo(seed: String, dv: String, mu: String, vi: String, lv: String) =
        PhotoColors(source = hx(seed), darkVibrant = hx(dv), muted = hx(mu), vibrant = hx(vi), lightVibrant = hx(lv))
    private fun hexes(s: HourglassSet?) = s!!.all.map(ColorValues::toHex)

    private fun check(p: PhotoColors, golden: List<List<String>>) {
        val all = HourglassPresets.presets(p, 0)
        golden.forEachIndexed { i, g -> assertEquals(g, hexes(all[i]), "프리셋 ${i + 1}") }
    }

    @Test
    fun navyLighthouse() = check(
        photo("#8FB2F2", "#3A4A8C", "#ADB0B7", "#8FB2F2", "#C2AE98"),
        listOf(
            listOf("#687181", "#CAD2E1", "#79A2ED", "#82B7FF"),
            listOf("#656F95", "#D0D1D3", "#79A2ED", "#DBA1A3"),
            listOf("#687181", "#D0C3FF", "#79A2ED", "#82B7FF"),
            listOf("#566175", "#CAD2E1", "#8DA0C2", "#82B7FF"),
        ),
    )

    @Test
    fun violet() = check(
        photo("#8F72E6", "#3A4A8C", "#BDB6CF", "#8F72E6", "#C2AE98"),
        listOf(
            listOf("#73698F", "#D3CBED", "#A97DFF", "#C087FF"),
            listOf("#656F95", "#D2D0D5", "#A97DFF", "#D5A698"),
            listOf("#73698F", "#FFA4FF", "#A97DFF", "#C087FF"),
            listOf("#635787", "#D3CBED", "#A38FDE", "#C087FF"),
        ),
    )

    /** 회색 원천 색: 색조가 없어 ①③④가 회색, ②는 사진 갈래 그대로(당김은 갈래 쪽 크로마로 판단). */
    @Test
    fun greySeed() = check(
        photo("#808080", "#204060", "#A0A0A0", "#C04020", "#F0E080"),
        listOf(
            listOf("#707070", "#D1D1D1", "#9E9E9E", "#B2B2B2"),
            listOf("#676D99", "#D1D1D1", "#FF5613", "#CEBA44"),
            listOf("#707070", "#D1D1D1", "#9E9E9E", "#B2B2B2"),
            listOf("#606060", "#D1D1D1", "#9E9E9E", "#B2B2B2"),
        ),
    )

    @Test
    fun gold() = check(
        photo("#C2AE98", "#6D788C", "#ADB0B7", "#C2AE98", "#8FB2F2"),
        listOf(
            listOf("#746F6A", "#D5D0CB", "#B19A81", "#CBAD8C"),
            listOf("#716E7A", "#D0D1D3", "#B19A81", "#B997FF"),
            listOf("#746F6A", "#D5D5B5", "#B19A81", "#CBAD8C"),
            listOf("#655F58", "#D5D0CB", "#A79C91", "#CBAD8C"),
        ),
    )

    /** 사진이 없으면 표지 색 하나로 ①③④, ②는 없음. */
    @Test
    fun noPhotoUsesCoverColorAndNoManyLights() {
        val all = HourglassPresets.presets(null, hx("#8FB2F2"))
        assertNull(all[1])
        assertEquals(listOf("#687181", "#CAD2E1", "#79A2ED", "#82B7FF"), hexes(all[0]))
        assertEquals(listOf("#566175", "#CAD2E1", "#8DA0C2", "#82B7FF"), hexes(all[3]))
    }

    /** 갈래가 빠진 사진: 그 칸은 원천 색으로 채운다(②는 만들 수 있음). */
    @Test
    fun missingSwatchesFallBackToSeed() {
        val p = PhotoColors(source = hx("#8FB2F2"), vibrant = hx("#8FB2F2"))
        assertNotNull(HourglassPresets.preset(1, p, 0))
        assertEquals(hx("#8FB2F2"), HourglassPresets.seed(PhotoColors(vibrant = hx("#8FB2F2"), muted = hx("#000000")), 0))
    }

    @Test
    fun resolveOverlaysCustomSlotsAndFallsBack() {
        val cover = hx("#8FB2F2")
        val base = HourglassPresets.preset(0, null, cover)!!
        assertEquals(base, HourglassPresets.resolve(null, cover))
        // ②를 골랐지만 사진이 없으면 ①.
        assertEquals(base, HourglassPresets.resolve(HourglassColors(preset = 1), cover))
        assertEquals(base, HourglassPresets.resolve(HourglassColors(preset = 9), cover))
        val custom = HourglassPresets.resolve(HourglassColors(preset = 3, liquid = hx("#112233")), cover)
        assertEquals(hx("#112233"), custom.liquid)
        assertEquals(HourglassPresets.preset(3, null, cover)!!.metal, custom.metal)
    }
}
