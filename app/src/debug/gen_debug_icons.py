"""디버그(개발용) 빌드 아이콘: 회색 설계도. core:brand 전경을 흰 선 계열로 바꾸고 배경에 모눈을 깐다."""
import os, re, sys
root = sys.argv[1]
brand = os.path.join(root, 'core/brand/src/main/res')
out = os.path.join(root, 'app/src/debug/res')
BG = '#FF5E646C'      # 회색 바탕
GRID = '#33FFFFFF'    # 옅은 모눈
GRID_B = '#55FFFFFF'  # 굵은 모눈(27dp마다)
LINE = '#FFEEF0F3'    # 도면 선(어두운 칠 → 밝게)
os.makedirs(os.path.join(out, 'drawable'), exist_ok=True)
os.makedirs(os.path.join(out, 'mipmap-anydpi'), exist_ok=True)
# 모눈 배경(108dp, 9dp 간격)
paths = []
for i in range(0, 109, 9):
    col = GRID_B if i % 27 == 0 else GRID
    w = 0.8 if i % 27 == 0 else 0.5
    paths.append(f'    <path android:fillColor="{col}" android:pathData="M{i-w/2:.2f} 0H{i+w/2:.2f}V108H{i-w/2:.2f}Z" />')
    paths.append(f'    <path android:fillColor="{col}" android:pathData="M0 {i-w/2:.2f}H108V{i+w/2:.2f}H0Z" />')
open(os.path.join(out, 'drawable/ic_debug_blueprint_bg.xml'), 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n<!-- 개발용 빌드 아이콘 배경: 회색 설계도 모눈. 생성: app/src/debug/gen_debug_icons.py (사용자 요청 2026-12-12) -->\n'
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
    f'    <path android:fillColor="{BG}" android:pathData="M0 0H108V108H0Z" />\n' + '\n'.join(paths) + '\n</vector>\n')
def lum(hexc):
    h = hexc[-6:]
    r, g, b = (int(h[i:i+2], 16) / 255 for i in (0, 2, 4))
    return 0.2126*r + 0.7152*g + 0.0722*b
names = [f[:-4] for f in os.listdir(os.path.join(brand, 'mipmap-anydpi')) if f.endswith('.xml')]
for n in sorted(names):
    fg = open(os.path.join(brand, f'drawable/{n}_fg.xml')).read()
    fg = re.sub(r'android:fillColor="(#[0-9A-Fa-f]{6,8})"', lambda m: f'android:fillColor="{LINE if lum(m.group(1)) < 0.6 else BG}"', fg)
    fg = re.sub(r'android:strokeColor="(#[0-9A-Fa-f]{6,8})"', lambda m: f'android:strokeColor="{LINE if lum(m.group(1)) < 0.6 else BG}"', fg)
    fg = re.sub(r'<!--.*?-->', f'<!-- 개발용 빌드: {n} 전경을 설계도 색(흰 선)으로. 생성: gen_debug_icons.py -->', fg, count=1, flags=re.S)
    open(os.path.join(out, f'drawable/{n}_debug_fg.xml'), 'w').write(fg)
    open(os.path.join(out, f'mipmap-anydpi/{n}.xml'), 'w').write(
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- 개발용 빌드만: 정식 아이콘과 헷갈리지 않게 회색 설계도(사용자 요청 2026-12-12). 정식은 core:brand 같은 이름. -->\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_debug_blueprint_bg" />\n'
        f'    <foreground android:drawable="@drawable/{n}_debug_fg" />\n'
        f'    <monochrome android:drawable="@drawable/{n}_mono" />\n</adaptive-icon>\n')
print(sorted(names))
