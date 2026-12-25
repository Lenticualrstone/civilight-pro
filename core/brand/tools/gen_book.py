"""기본 아이콘 「열리는 책」의 벡터 자원(적응형 아이콘의 앞 · 단색 층, 시스템 스플래시의 덮인 책)을 만든다.

경로와 색 마디는 Book.kt에서 읽는다(그림의 원본은 한 곳). Book.kt를 고친 뒤 모듈 폴더(core/brand)에서:
    python3 -B tools/gen_book.py
"""
import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "res")
KT = open(os.path.join(HERE, "..", "src", "main", "kotlin", "app", "civilight", "pro", "core", "brand", "Book.kt")).read()


def path(name):
    return re.search(rf'const val {name} = "([^"]+)"', KT).group(1)


FRONT, BACK, PAGE = path("FRONT"), path("BACK"), path("PAGE")
BAND = re.findall(r"0x(FF[0-9A-F]{6})", re.search(r"val Light = listOf\((.*?)\)", KT).group(1))
INK, PAPER = "#FF1F1F22", "#FFFCFCFC"
HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n<!-- {note} 생성: core/brand/tools/gen_book.py -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"{aapt}\n'
        '    android:width="{size}dp" android:height="{size}dp" android:viewportWidth="108" android:viewportHeight="108">\n')
SEAT = ('<group android:pivotX="54" android:pivotY="54" android:rotation="-11" android:scaleX="0.96" android:scaleY="0.96" '
        'android:translateX="0.3" android:translateY="0.5">')


def fill(d, color, ind):
    return f'{ind}<path android:fillColor="{color}" android:pathData="{d}" />\n'


def page(ind):
    stops = "".join(f'{ind}            <item android:offset="{i / (len(BAND) - 1):.3f}" android:color="#{c}" />\n' for i, c in enumerate(BAND))
    return (f'{ind}<path android:pathData="{PAGE}">\n{ind}    <aapt:attr name="android:fillColor">\n'
            f'{ind}        <gradient android:type="linear" android:startX="40" android:startY="0" android:endX="72" android:endY="0">\n{stops}'
            f'{ind}        </gradient>\n{ind}    </aapt:attr>\n{ind}</path>\n')


def write(name, text):
    p = os.path.join(RES, name)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as fh:
        fh.write(text)


AAPT = '\n    xmlns:aapt="http://schemas.android.com/aapt"'
I = "        "
write("drawable/ic_book_open_fg.xml", HEAD.format(note="「열리는 책」 전경.", aapt=AAPT, size=108)
      + f"    {SEAT}\n" + page(I) + fill(BACK, INK, I) + fill(FRONT, INK, I) + "    </group>\n</vector>\n")
write("drawable/ic_book_open_mono.xml", HEAD.format(note="「열리는 책」 단색(테마 아이콘) 층. 표지 사이의 틈이 곧 빛.", aapt="", size=108)
      + f"    {SEAT}\n" + fill(BACK, "#FF000000", I) + fill(FRONT, "#FF000000", I) + "    </group>\n</vector>\n")
write("mipmap-anydpi/ic_book_open.xml",
      '<?xml version="1.0" encoding="utf-8"?>\n<!-- 앱 아이콘 「열리는 책」(기본). 생성: core/brand/tools/gen_book.py -->\n'
      '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
      '    <background android:drawable="@color/ic_book_open_bg" />\n'
      '    <foreground android:drawable="@drawable/ic_book_open_fg" />\n'
      '    <monochrome android:drawable="@drawable/ic_book_open_mono" />\n</adaptive-icon>\n')
# 덮인 책 = BookPose(0, 0, 0). 앱의 첫 그림(BookSplash)이 여기서 이어진다.
write("drawable/splash_book.xml", HEAD.format(note="시스템 스플래시의 덮인 책. BookSplash의 첫 순간과 같은 그림.", aapt="", size=288)
      + '    <group android:pivotX="47" android:pivotY="86" android:rotation="14" android:translateX="-6" android:translateY="-2.8">\n        ' + SEAT + "\n"
      + fill(BACK, "@color/book_ink", I + "    ")
      + f'{I}    <group android:pivotX="33.5" android:pivotY="23" android:scaleY="1.1">\n' + fill(FRONT, "@color/book_ink", I + "        ") + f"{I}    </group>\n"
      + "        </group>\n    </group>\n</vector>\n")
for folder, ink in (("values", INK), ("values-night", "#FFF4F4F5")):
    bg = f'    <color name="ic_book_open_bg">{PAPER}</color>\n' if folder == "values" else ""
    write(f"{folder}/book_colors.xml", '<?xml version="1.0" encoding="utf-8"?>\n<!-- 「열리는 책」의 색. 생성: core/brand/tools/gen_book.py -->\n'
          f'<resources>\n{bg}    <color name="book_ink">{ink}</color>\n</resources>\n')
