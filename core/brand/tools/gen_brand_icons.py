"""앱 아이콘 8개(적응형 아이콘 리소스)와 스플래시용 그림 표(BrandGlyphs.kt)를 만든다.

원본: artifact 저장소 design/features/gen/icon_more.py 의 SHORTLIST(g2_* 그림 함수, 108dp 캔버스)와
motion.py 의 스플래시 장면(custom_svg · G() 움직임 묶음). 이 파일은 그 그림을 같은 좌표 그대로 옮긴다.
필요: fontTools(경로 경계 상자 계산).

쓰는 법 (모듈 폴더 core/brand 에서):
    python3 -B tools/gen_brand_icons.py <artifact 저장소>/design/features/gen [미리보기.html]
"""
import math
import os
import sys

from fontTools.pens.boundsPen import BoundsPen
from fontTools.svgLib.path import parse_path

sys.path.insert(0, sys.argv[1])
import icon_more as I  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "res")
KT = os.path.join(HERE, "..", "src", "main", "kotlin", "app", "civilight", "pro", "core", "brand", "BrandGlyphs.kt")


# ───────── 도형 → 경로 ─────────
def f(v):
    s = f"{v:.3f}".rstrip("0").rstrip(".")
    return "0" if s == "-0" else s


def circle(cx, cy, r):
    return f"M{f(cx - r)} {f(cy)}A{f(r)} {f(r)} 0 1 1 {f(cx + r)} {f(cy)}A{f(r)} {f(r)} 0 1 1 {f(cx - r)} {f(cy)}Z"


def rect(x, y, w, h):
    return f"M{f(x)} {f(y)}H{f(x + w)}V{f(y + h)}H{f(x)}Z"


def bounds(*ds):
    pen = BoundsPen(None)
    for d in ds:
        parse_path(d, pen)
    return pen.bounds  # (x0, y0, x1, y1)


def org(ds, px, py):
    """CSS transform-box: fill-box 의 transform-origin(px%, py%) → 캔버스 좌표."""
    x0, y0, x1, y1 = bounds(*ds)
    return (x0 + (x1 - x0) * px, y0 + (y1 - y0) * py)


def keyhole(cy, r, x_l, x_r, bottom):
    """숨구멍(원) + 틈(사각)을 한 윤곽으로. 원 위쪽을 돌아 오른쪽으로 간 뒤 bottom 점들을 따라 내려왔다 올라온다."""
    hw = (x_r - x_l) / 2
    yj = cy + math.sqrt(r * r - hw * hw)
    d = f"M{f(x_l)} {f(yj)}A{f(r)} {f(r)} 0 1 1 {f(x_r)} {f(yj)}"
    for x, y in bottom:
        d += f"L{f(x)} {f(y)}"
    return d + "Z"


# ───────── 그림 묶음 (스플래시 움직임 단위) ─────────
def S(d, color, clip=None):
    return dict(kind="shape", d=d, color=color, clip=clip)


def Grp(key, origin, items):
    return dict(kind="group", key=key, origin=origin, items=items)


def all_d(items):
    out = []
    for it in items:
        out += [it["d"]] if it["kind"] == "shape" else all_d(it["items"])
    return out


def G(key, items, px=.5, py=1.0):
    """icon_more.G(): transform-box fill-box, 기본 원점 50% 100%."""
    return Grp(key, org(all_d(items), px, py), items)


NIB_TRI = "M54 86L40.5 63.5H67.5Z"
NF_CORE = "M56 37C59.5 44 63 48.5 63 54.5A7 7 0 0 1 49 54.5C49 48.5 52.5 44 56 37Z"

# 펜촉 불꽃(실루엣 아래 끝 54,86 · 양옆 기울기 0.6)의 숨구멍 + 틈 — 단색 층에서 끝을 넘지 않게 실루엣 안으로 자름
KEY_NF = keyhole(69, 3, 52.6, 55.4, [(55.4, 86 - 1.4 / .6), (54, 86), (52.6, 86 - 1.4 / .6)])
# 불꽃 펜촉: 펜촉 빈자리(54,83 끝 · 기울기 9.5/18.5) 안의 숨구멍 + 틈(54,64 ~ 82)
_k = 9.5 / 18.5
KEY_N = keyhole(64, 3.2, 52.6, 55.4, [(55.4, 83 - 1.4 / _k), (54 + _k, 82), (54 - _k, 82), (52.6, 83 - 1.4 / _k)])


def slit_parts(y_top, y_bot, r, color):
    """icon_more.slit(): 숨구멍(원점 50% 50%) + 틈(원점 50% 0%)."""
    return [Grp("HOLE", (54, y_top), [S(circle(54, y_top, r), color)]),
            Grp("SLIT", (54, y_top), [S(rect(54 - 1.4, y_top, 2.8, y_bot - y_top), color)])]


def nib(bg, outer, shade):
    fl = [S(I.FLAME, outer)] + ([S(I.FLAME_SHADE, shade)] if shade else [])
    return [G("FLAME", fl), G("CUT", [S(I.NIB_CUT, bg)])] + slit_parts(64, 82, 3.2, outer)


def nib_flame(bg):
    core = G("CORE", [S(NF_CORE, I.BLUE)])
    return [G("FLAME", [S(I.NIB_FLAME, I.V_OUT), core]), G("NIB", [S(NIB_TRI, I.V_DEEP)])] + slit_parts(69, 86, 3, bg)


def nib_flame_mono(bg):
    """기본 아이콘 = motion.py custom_svg: 한 실루엣을 y 64.5 위(불꽃) · 63.5 아래(펜촉)로 잘라 따로 움직인다."""
    sl = [S(circle(54, 69, 3), bg), S(rect(52.6, 69, 2.8, 17), bg)]
    return [Grp("FLAME", (54, 64), [S(I.NIB_FLAME, I.V_DEEP, (0, 0, 108, 64.5))]),
            Grp("NIB", (54, 86), [S(I.NIB_FLAME, I.V_DEEP, (0, 63.5, 108, 108)), Grp("SLIT", (54, 66), sl)])]


def book(page_l, page_r, flame, core):
    return [G("PAGE_L", [S(I.BOOK_L, page_l)], 1.0, .5), G("PAGE_R", [S(I.BOOK_R, page_r)], 0.0, .5),
            G("FLAME", [S(I.BOOK_FLAME, flame), G("CORE", [S(I.BOOK_CORE, core)])])]


def flame2(bg, col):
    return [G("FLAME", [S(I.FLAME, col)]), G("CORE", [S(I.CORE_CUT, bg)])]


INK, PALE, PAPER, NIGHT = I.INK, I.PALE, I.PAPER, I.NIGHT
# (id, 바탕, 방울 색(motion.py SPLASH), 줄임 배율, 움직임 그림, 정지 아이콘 그림(None = 움직임 그림과 같음), 단색 층 [경로 묶음 → evenOdd])
ICONS = [
    ("nib-flame-mono", PALE, I.V_DEEP, 1, nib_flame_mono(PALE),
     [S(I.NIB_FLAME, I.V_DEEP), S(circle(54, 69, 3), PALE), S(rect(52.6, 69, 2.8, 17), PALE)],
     [[I.NIB_FLAME, KEY_NF]]),
    ("nib", NIGHT, NIGHT, 1, nib(NIGHT, I.V_OUT, I.V_SHADE), None, [[I.FLAME, I.NIB_CUT, KEY_N]]),
    ("nib-flame", PAPER, I.V_OUT, 1, nib_flame(PAPER), None, [[I.NIB_FLAME, KEY_NF]]),
    ("book", PAPER, I.V_OUT, .88, book(INK, "#3A3A3A", I.V_OUT, I.BLUE), None,
     [[I.BOOK_L], [I.BOOK_R], [I.BOOK_FLAME, I.BOOK_CORE]]),
    ("flame2", PALE, I.V_DEEP, 1, flame2(PALE, I.V_DEEP), None, [[I.FLAME, I.CORE_CUT]]),
    ("flame-ink", INK, INK, 1, flame2(INK, I.V_LIGHT), None, [[I.FLAME, I.CORE_CUT]]),
    ("nib-ink", INK, INK, 1, nib(INK, I.V_LIGHT, None), None, [[I.FLAME, I.NIB_CUT, KEY_N]]),
    ("book-ink", INK, INK, .88, book("#E6E3EF", "#C9C4D8", I.V_LIGHT, INK), None,
     [[I.BOOK_L], [I.BOOK_R], [I.BOOK_FLAME, I.BOOK_CORE]]),
]
SHORT = {x["id"][2:]: x for x in I.SHORTLIST}
assert [x["id"][2:] for x in I.SHORTLIST] == [i[0] for i in ICONS], "SHORTLIST 순서가 바뀜"
for _i in ICONS:
    assert SHORT[_i[0]]["c"]["bg"] == _i[1], _i[0]


def res(id_):
    return "ic_" + id_.replace("-", "_")


def flat(items):
    out = []
    for it in items:
        out += [it] if it["kind"] == "shape" else flat(it["items"])
    return out


def hexc(c):
    c = c.lstrip("#").upper()
    return "#FF" + c if len(c) == 6 else "#" + c


def wrap_open(scale):
    return "" if scale == 1 else f'    <group android:pivotX="54" android:pivotY="54" android:scaleX="{scale}" android:scaleY="{scale}">\n'


def wrap_close(scale):
    return "" if scale == 1 else "    </group>\n"


VD_HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n<!-- {note} 생성: core/brand/tools/gen_brand_icons.py -->\n'
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
           '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n')


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as fh:
        fh.write(text)


colors = ['<?xml version="1.0" encoding="utf-8"?>\n<!-- 앱 아이콘 바탕색. 생성: core/brand/tools/gen_brand_icons.py -->\n<resources>\n']
for id_, bg, drop, scale, items, static, mono in ICONS:
    r = res(id_)
    name = SHORT[id_]["name"]
    shapes = static or flat(items)
    ind = "        " if scale != 1 else "    "
    body = "".join(f'{ind}<path android:fillColor="{hexc(s["color"])}" android:pathData="{s["d"]}" />\n' for s in shapes)
    write(f"{RES}/drawable/{r}_fg.xml", VD_HEAD.format(note=f"「{name}」 전경.") + wrap_open(scale) + body + wrap_close(scale) + "</vector>\n")
    mbody = ""
    for ds in mono:
        ft = ' android:fillType="evenOdd"' if len(ds) > 1 else ""
        mbody += f'{ind}<path android:fillColor="#FF000000"{ft} android:pathData="{"".join(ds)}" />\n'
    write(f"{RES}/drawable/{r}_mono.xml",
          VD_HEAD.format(note=f"「{name}」 단색(테마 아이콘) 층. 빈자리는 evenOdd로 뚫음.") + wrap_open(scale) + mbody + wrap_close(scale) + "</vector>\n")
    write(f"{RES}/mipmap-anydpi/{r}.xml",
          '<?xml version="1.0" encoding="utf-8"?>\n'
          f'<!-- 앱 아이콘 「{name}」. 생성: core/brand/tools/gen_brand_icons.py -->\n'
          '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
          f'    <background android:drawable="@color/{r}_bg" />\n'
          f'    <foreground android:drawable="@drawable/{r}_fg" />\n'
          f'    <monochrome android:drawable="@drawable/{r}_mono" />\n'
          '</adaptive-icon>\n')
    colors.append(f'    <color name="{r}_bg">{hexc(bg)}</color>\n')
colors.append("</resources>\n")
write(f"{RES}/values/brand_icon_colors.xml", "".join(colors))


# ───────── Kotlin 표 ─────────
def kc(c):
    return "0x" + hexc(c)[1:]


def kt_items(items, ind):
    out = []
    for it in items:
        if it["kind"] == "shape":
            clip = "" if not it["clip"] else ", clip = floatArrayOf(" + ", ".join(f(v) + "f" for v in it["clip"]) + ")"
            out.append(f'{ind}Sh("{it["d"]}", {kc(it["color"])}{clip}),')
        else:
            ox, oy = it["origin"]
            out.append(f'{ind}Gr(Part.{it["key"]}, {f(ox)}f, {f(oy)}f, listOf(')
            out += kt_items(it["items"], ind + "    ")
            out.append(f"{ind})),")
    return out


kt = ["// 생성 파일 — 고치지 말고 core/brand/tools/gen_brand_icons.py 를 다시 돌린다.",
      "// 원본: artifact 저장소 design/features/gen/icon_more.py(SHORTLIST) · motion.py(스플래시 custom_svg · G 묶음).",
      "package app.civilight.pro.core.brand", "",
      "/** 아이콘별 그림 표(108dp 캔버스 좌표). 묶음 원점 = CSS transform-origin을 캔버스 좌표로 푼 값. */",
      "internal val BrandGlyphs: Map<String, Glyph> = mapOf("]
for id_, bg, drop, scale, items, static, mono in ICONS:
    r = res(id_)
    kt.append(f'    "{id_}" to Glyph(')
    kt.append(f"        bg = {kc(bg)}, drop = {kc(drop)}, scale = {f(scale)}f, fg = R.drawable.{r}_fg,")
    kt.append("        items = listOf(")
    kt += kt_items(items, "            ")
    kt.append("        ),")
    kt.append("    ),")
kt.append(")")
write(KT, "\n".join(kt) + "\n")


# ───────── 미리보기(원본 SVG · 옮긴 경로 · 단색) ─────────
if len(sys.argv) > 2:
    def wrap(scale, s):
        return s if scale == 1 else f'<g transform="translate(54 54) scale({scale}) translate(-54 -54)">{s}</g>'

    def cell(inner, b):
        return (f'<svg width="84" height="84" viewBox="0 0 108 108"><rect width="108" height="108" fill="{b}"/>'
                f'<circle cx="54" cy="54" r="33" fill="none" stroke="#f00" stroke-width=".3"/>{inner}</svg>')

    rows = ""
    for id_, bg, drop, scale, items, static, mono in ICONS:
        c = SHORT[id_]["c"]
        orig = SHORT[id_]["glyph"](dict(c))
        mine = wrap(scale, "".join(f'<path d="{s["d"]}" fill="{s["color"]}"/>' for s in (static or flat(items))))
        anim = wrap(scale, "".join(f'<path d="{s["d"]}" fill="{s["color"]}"/>' for s in flat(items)))
        mo = wrap(scale, "".join(f'<path d="{"".join(ds)}" fill="#222" fill-rule="evenodd"/>' for ds in mono))
        omono = SHORT[id_]["glyph"](dict(c, mono=True))
        rows += (f"<tr><td>{id_}</td><td>{cell(orig, bg)}</td><td>{cell(mine, bg)}</td><td>{cell(anim, bg)}</td>"
                 f"<td>{cell(omono, bg)}</td><td>{cell(mo, '#ddd')}</td></tr>")
    write(sys.argv[2], "<html><head><meta charset=utf-8></head><body style=\"margin:0;font-size:10px\"><table><tr><th>id</th><th>원본</th><th>정지 아이콘</th><th>스플래시 끝(자르기 없음)</th>"
          f"<th>원본 mono</th><th>단색 층</th></tr>{rows}</table></body></html>")
