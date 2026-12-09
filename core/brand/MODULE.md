# core:brand — 앱 아이콘 · 시작 장면

패키지 `app.civilight.pro.core.brand`. 범위: 「설정 › 테마 › 앱 아이콘」의 후보 8개와, 고른 아이콘을 따라가는 시작 장면 「먹 한 방울」.

## 공개 API (`AppIcons.kt`)

| 이름 | 하는 일 |
| --- | --- |
| `AppIcon(id, label, aliasSuffix)` | 아이콘 하나. `label` = 한국어 이름, `aliasSuffix` = 매니페스트 별칭 `.Icon_<aliasSuffix>` |
| `AppIcons.DEFAULT_ID` | `"nib-flame-mono"` (기본 아이콘 「한 색 펜촉 불꽃」) |
| `AppIcons.All` | 8개, 시안 추린 후보(SHORTLIST) 순서 = 설정 격자 순서 |
| `AppIcons.byId(id)` | 없는 id면 기본 아이콘 |
| `AppIcons.aliasName(icon)` | `app.civilight.pro.Icon_<접미어>` — `PackageManager.setComponentEnabledSetting`에 쓴다 |
| `AppIconImage(id, modifier)` | 설정 격자용 그림. 바탕색 + 런처 전경 벡터, 원 마스크. 장식용(읽기 이름은 부르는 쪽이 붙임). 크기를 안 주면 48dp |
| `InkDropSplash(iconId, onFinished, modifier)` | 시작 장면. 1.6초 + 퇴장 0.25초 뒤 `onFinished` 한 번 |

## 아이콘 8개

| id | 이름 | 별칭 | 바탕 |
| --- | --- | --- | --- |
| `nib-flame-mono` | 한 색 펜촉 불꽃 (기본) | `.Icon_NibFlameMono` | 옅은 라일락 |
| `nib` | 불꽃 펜촉 | `.Icon_Nib` | 밤 먹색 |
| `nib-flame` | 펜촉 불꽃 | `.Icon_NibFlame` | 흰 종이 |
| `book` | 책에서 오르는 불 | `.Icon_Book` | 흰 종이 |
| `flame2` | 두 색 불꽃 | `.Icon_Flame2` | 옅은 라일락 |
| `flame-ink` | 검정 배경 한 색 불꽃 | `.Icon_FlameInk` | 먹색 |
| `nib-ink` | 검정 배경 불꽃 펜촉 | `.Icon_NibInk` | 먹색 |
| `book-ink` | 검정 배경 책 불꽃 | `.Icon_BookInk` | 먹색 |

리소스(`src/main/res`, 앱에 합쳐짐). `<r>` = `ic_` + id의 `-`를 `_`로:
- `mipmap-anydpi/<r>.xml` — 적응형 아이콘(바탕 · 전경 · 단색)
- `drawable/<r>_fg.xml` — 전경 벡터(108×108, 시안 SVG 경로 그대로, 원 · 사각은 호 · 선으로 바꿈, 안전 영역 지름 66dp 안)
- `drawable/<r>_mono.xml` — 단색(테마 아이콘) 층. 바탕색으로 칠하던 빈자리는 `evenOdd`로 실제로 뚫었다(단색 층은 알파만 쓰므로)
- `values/brand_icon_colors.xml` — `<r>_bg` 바탕색

주의: `mipmap/ic_nib_flame_mono`(기본 아이콘)와 `drawable/ic_nib_flame_mono`(「펜촉 불꽃」의 단색 층)는 이름이 같지만 종류가 다르다.

매니페스트(`app/src/main/AndroidManifest.xml`): 아이콘마다 `activity-alias` 하나, 기본만 `enabled="true"`. `<application android:icon>`도 기본 아이콘.

## 시작 장면 「먹 한 방울」

- 시간표는 시안 `design/features/gen/motion.py` Splash 절을 그대로 옮김(`InkDropScene.kt`). 방울이 떨어지며 늘어남 → 닿아 납작 → 바탕 원 번짐(0 → 1.03 → 1) → 불꽃이 솟음 → 속불 · 펜촉 · 빈자리 · 숨구멍 · 틈 · 책장이 뒤따름. 바탕이 어두운 아이콘은 먹 방울이 그대로 바탕 원이 된다.
- 시계 하나(`Animatable`, 선형 1.85초). 묶음마다 키 시간표 + 구간 곡선(M3 표준 · 강조 감속, 떨어짐은 가속 곡선).
- 바탕 = `MaterialTheme.colorScheme.background`(시스템 스플래시 바탕과 같음). 원 지름 160dp, 가운데.
- 강제 재생(누름 무시), 반복 · 섬광 · 글로우 없음. `Cv.reducedMotion`이면 그리지 않고 바로 `onFinished`.
- `onFinished`는 한 번만(`LaunchedEffect(Unit)` + 한 번 표시). 아이콘 id가 바뀌어도 다시 시작하지 않는다.
- 묶음 투명도는 층 하나로 합성(CSS `opacity`와 같게): 바탕색 빈자리 아래로 불꽃이 비치지 않는다.

## 그림 데이터 만들기

`BrandGlyphs.kt`와 위 리소스는 손으로 고치지 않는다. 시안이 바뀌면:

```
cd core/brand
python3 -B tools/gen_brand_icons.py <artifact 저장소>/design/features/gen [미리보기.html]
```

(fontTools 필요 — 움직임 묶음의 원점을 경로 경계 상자에서 계산.) 미리보기 HTML은 원본 SVG · 옮긴 경로 · 단색 층을 나란히 보여 준다.

## 의존

`core:designsystem`(`Cv.reducedMotion`, `CvMotion` 곡선), Compose UI · foundation · material3 · animation.

## 남은 일 · 원안과 다른 점

- 「펜촉 불꽃」(`nib-flame`) 장면: 원안에는 숨구멍 움직임이 없어 첫 프레임부터 흰 점이 보인다(다크 바탕에서 특히). 빈 바탕에서 시작하도록 숨구멍 열림(HOLE)을 더했다.
- 변형 목록이 다른 키 사이(예: `scale(.98) rotate(2deg)` → `rotate(-1.5deg)`)는 CSS의 행렬 보간 대신 성분별로 잇는다. 눈으로는 차이가 없다.
- 퇴장은 아이콘 0.9배 + 사라짐 0.25초(강조 가속). 원안의 0.05초 멈춤과 바탕 페이드(0.25초)는 앱 껍데기가 같은 바탕색이라 뺐다.
- 실기기 확인 전: 시스템 스플래시(아이콘 투명) → 장면 이어받기, 런처별 별칭 전환, 테마 아이콘(단색) 모양.
