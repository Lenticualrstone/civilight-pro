// 생성 파일 — 고치지 말고 core/brand/tools/gen_brand_icons.py 를 다시 돌린다.
// 원본: artifact 저장소 design/features/gen/icon_more.py(SHORTLIST) · motion.py(스플래시 custom_svg · G 묶음).
package app.civilight.pro.core.brand

import app.civilight.pro.core.brand.res.Res
import app.civilight.pro.core.brand.res.*

/** 아이콘별 그림 표(108dp 캔버스 좌표). 묶음 원점 = CSS transform-origin을 캔버스 좌표로 푼 값. */
internal val BrandGlyphs: Map<String, Glyph> = mapOf(
    "nib-flame-mono" to Glyph(
        bg = 0xFFF1EEFB, drop = 0xFF4B3AA6, scale = 1f, fg = Res.drawable.ic_nib_flame_mono_fg,
        items = listOf(
            Gr(Part.FLAME, 54f, 64f, listOf(
                Sh("M54 86L40.5 63.5C39 56.5 41.5 49.5 46 43.5C47.5 49 50 51.5 52 52.5C50.5 41.5 52 31.5 57 22C62.5 32 69.5 40.5 68.5 53.5C68 57.5 67.5 60.5 67.5 63.5Z", 0xFF4B3AA6, clip = floatArrayOf(0f, 0f, 108f, 64.5f)),
            )),
            Gr(Part.NIB, 54f, 86f, listOf(
                Sh("M54 86L40.5 63.5C39 56.5 41.5 49.5 46 43.5C47.5 49 50 51.5 52 52.5C50.5 41.5 52 31.5 57 22C62.5 32 69.5 40.5 68.5 53.5C68 57.5 67.5 60.5 67.5 63.5Z", 0xFF4B3AA6, clip = floatArrayOf(0f, 63.5f, 108f, 108f)),
                Gr(Part.SLIT, 54f, 66f, listOf(
                    Sh("M51 69A3 3 0 1 1 57 69A3 3 0 1 1 51 69Z", 0xFFF1EEFB),
                    Sh("M52.6 69H55.4V86H52.6Z", 0xFFF1EEFB),
                )),
            )),
        ),
    ),
    "nib" to Glyph(
        bg = 0xFF16151F, drop = 0xFF16151F, scale = 1f, fg = Res.drawable.ic_nib_fg,
        items = listOf(
            Gr(Part.FLAME, 54f, 83f, listOf(
                Sh("M54 24C60 36 75 46 75 62C75 75 65.5 83 54 83C42.5 83 33 75 33 62C33 52 39 45 43.5 39C44.5 45 46.5 49.5 50 51C49.5 41 50.5 32 54 24Z", 0xFF6A4FE0),
                Sh("M54 24C60 36 75 46 75 62C75 75 65.5 83 54 83C61 79 66 72 66 63C66 50 58 40 54 24Z", 0xFF4A35B5),
            )),
            Gr(Part.CUT, 54f, 83f, listOf(
                Sh("M54 83L44.5 64.5C47.5 59 50.5 55.5 54 52C57.5 55.5 60.5 59 63.5 64.5Z", 0xFF16151F),
            )),
            Gr(Part.HOLE, 54f, 64f, listOf(
                Sh("M50.8 64A3.2 3.2 0 1 1 57.2 64A3.2 3.2 0 1 1 50.8 64Z", 0xFF6A4FE0),
            )),
            Gr(Part.SLIT, 54f, 64f, listOf(
                Sh("M52.6 64H55.4V82H52.6Z", 0xFF6A4FE0),
            )),
        ),
    ),
    "nib-flame" to Glyph(
        bg = 0xFFFCFCFC, drop = 0xFF6A4FE0, scale = 1f, fg = Res.drawable.ic_nib_flame_fg,
        items = listOf(
            Gr(Part.FLAME, 54.33f, 86f, listOf(
                Sh("M54 86L40.5 63.5C39 56.5 41.5 49.5 46 43.5C47.5 49 50 51.5 52 52.5C50.5 41.5 52 31.5 57 22C62.5 32 69.5 40.5 68.5 53.5C68 57.5 67.5 60.5 67.5 63.5Z", 0xFF6A4FE0),
                Gr(Part.CORE, 56f, 61.5f, listOf(
                    Sh("M56 37C59.5 44 63 48.5 63 54.5A7 7 0 0 1 49 54.5C49 48.5 52.5 44 56 37Z", 0xFF3E7BF2),
                )),
            )),
            Gr(Part.NIB, 54f, 86f, listOf(
                Sh("M54 86L40.5 63.5H67.5Z", 0xFF4B3AA6),
            )),
            Gr(Part.HOLE, 54f, 69f, listOf(
                Sh("M51 69A3 3 0 1 1 57 69A3 3 0 1 1 51 69Z", 0xFFFCFCFC),
            )),
            Gr(Part.SLIT, 54f, 69f, listOf(
                Sh("M52.6 69H55.4V86H52.6Z", 0xFFFCFCFC),
            )),
        ),
    ),
    "book" to Glyph(
        bg = 0xFFFCFCFC, drop = 0xFF6A4FE0, scale = 0.88f, fg = Res.drawable.ic_book_fg,
        items = listOf(
            Gr(Part.PAGE_L, 52f, 70.468f, listOf(
                Sh("M27 61C36 58.5 46 60.5 52 66V81C46 75.5 36 73.5 27 76Z", 0xFF202020),
            )),
            Gr(Part.PAGE_R, 56f, 70.468f, listOf(
                Sh("M81 61C72 58.5 62 60.5 56 66V81C62 75.5 72 73.5 81 76Z", 0xFF3A3A3A),
            )),
            Gr(Part.FLAME, 54f, 63.5f, listOf(
                Sh("M54 21C59 30 68 37.5 68 48.5C68 57.5 61.5 63.5 54 63.5C46.5 63.5 40 57.5 40 48.5C40 41.5 44.5 36.5 47.5 32C48.5 36.5 50.5 39.5 52.5 40.5C52 32.5 52.5 26.5 54 21Z", 0xFF6A4FE0),
                Gr(Part.CORE, 54.5f, 60.5f, listOf(
                    Sh("M54.5 41.5C58 46.5 61 50 61 54A6.5 6.5 0 0 1 48 54C48 50 51 46.5 54.5 41.5Z", 0xFF3E7BF2),
                )),
            )),
        ),
    ),
    "flame2" to Glyph(
        bg = 0xFFF1EEFB, drop = 0xFF4B3AA6, scale = 1f, fg = Res.drawable.ic_flame2_fg,
        items = listOf(
            Gr(Part.FLAME, 54f, 83f, listOf(
                Sh("M54 24C60 36 75 46 75 62C75 75 65.5 83 54 83C42.5 83 33 75 33 62C33 52 39 45 43.5 39C44.5 45 46.5 49.5 50 51C49.5 41 50.5 32 54 24Z", 0xFF4B3AA6),
            )),
            Gr(Part.CORE, 54f, 77.5f, listOf(
                Sh("M54.5 55C59 61 62 65 62 69.5A8 8 0 0 1 46 69.5C46 65 49.5 61 54.5 55Z", 0xFFF1EEFB),
            )),
        ),
    ),
    "flame-ink" to Glyph(
        bg = 0xFF202020, drop = 0xFF202020, scale = 1f, fg = Res.drawable.ic_flame_ink_fg,
        items = listOf(
            Gr(Part.FLAME, 54f, 83f, listOf(
                Sh("M54 24C60 36 75 46 75 62C75 75 65.5 83 54 83C42.5 83 33 75 33 62C33 52 39 45 43.5 39C44.5 45 46.5 49.5 50 51C49.5 41 50.5 32 54 24Z", 0xFFC4B8F4),
            )),
            Gr(Part.CORE, 54f, 77.5f, listOf(
                Sh("M54.5 55C59 61 62 65 62 69.5A8 8 0 0 1 46 69.5C46 65 49.5 61 54.5 55Z", 0xFF202020),
            )),
        ),
    ),
    "nib-ink" to Glyph(
        bg = 0xFF202020, drop = 0xFF202020, scale = 1f, fg = Res.drawable.ic_nib_ink_fg,
        items = listOf(
            Gr(Part.FLAME, 54f, 83f, listOf(
                Sh("M54 24C60 36 75 46 75 62C75 75 65.5 83 54 83C42.5 83 33 75 33 62C33 52 39 45 43.5 39C44.5 45 46.5 49.5 50 51C49.5 41 50.5 32 54 24Z", 0xFFC4B8F4),
            )),
            Gr(Part.CUT, 54f, 83f, listOf(
                Sh("M54 83L44.5 64.5C47.5 59 50.5 55.5 54 52C57.5 55.5 60.5 59 63.5 64.5Z", 0xFF202020),
            )),
            Gr(Part.HOLE, 54f, 64f, listOf(
                Sh("M50.8 64A3.2 3.2 0 1 1 57.2 64A3.2 3.2 0 1 1 50.8 64Z", 0xFFC4B8F4),
            )),
            Gr(Part.SLIT, 54f, 64f, listOf(
                Sh("M52.6 64H55.4V82H52.6Z", 0xFFC4B8F4),
            )),
        ),
    ),
    "book-ink" to Glyph(
        bg = 0xFF202020, drop = 0xFF202020, scale = 0.88f, fg = Res.drawable.ic_book_ink_fg,
        items = listOf(
            Gr(Part.PAGE_L, 52f, 70.468f, listOf(
                Sh("M27 61C36 58.5 46 60.5 52 66V81C46 75.5 36 73.5 27 76Z", 0xFFE6E3EF),
            )),
            Gr(Part.PAGE_R, 56f, 70.468f, listOf(
                Sh("M81 61C72 58.5 62 60.5 56 66V81C62 75.5 72 73.5 81 76Z", 0xFFC9C4D8),
            )),
            Gr(Part.FLAME, 54f, 63.5f, listOf(
                Sh("M54 21C59 30 68 37.5 68 48.5C68 57.5 61.5 63.5 54 63.5C46.5 63.5 40 57.5 40 48.5C40 41.5 44.5 36.5 47.5 32C48.5 36.5 50.5 39.5 52.5 40.5C52 32.5 52.5 26.5 54 21Z", 0xFFC4B8F4),
                Gr(Part.CORE, 54.5f, 60.5f, listOf(
                    Sh("M54.5 41.5C58 46.5 61 50 61 54A6.5 6.5 0 0 1 48 54C48 50 51 46.5 54.5 41.5Z", 0xFF202020),
                )),
            )),
        ),
    ),
)
