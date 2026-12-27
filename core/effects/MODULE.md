# core:effects — 빛

> 웹 갈래: 앱 파일을 그대로 옮기고 셰이더의 짝(`src/web/…/light/LightShaderWeb.kt`, Skia RuntimeEffect)만 웹 것.

## light — 종이 둘레의 빛

패키지 `app.civilight.pro.core.effects.light`. 시안 `design/simple-system/gen/`의 `lux_field.js`(식) · `anim/light.js`(시간표) · `anim/kit.js`(테두리 빛) · `glow.py` · `weblink.py`(가림과 한도)를 옮긴 것.

### 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `LightPalette` (`Book` · `Spectrum`) · `LocalLightPalette` | 색 두 벌. `null`이면 빛 없음 |
| `rememberPaperLight()` · `LocalPaperLight` · `PaperLight` | 종이 한 장의 빛. `home` = 메인 홈의 바닥 빛, `enter(x)` = 누른 자리(가로 0–1)에서 둘레를 타고 위로, `back()` = 온 길로 내려옴, `pull(progress)` · `stay()` = 뒤로 밀기를 따라감 · 그만둠, `scroll(velocity)` = 초당 화소(아래로 읽으면 +) |
| `PaperLightLayer(light, corner, modifier)` | 종이 바탕과 글 사이에 까는 층 |
| `ScrollLight(state)` | 목록의 빠르기를 `LocalPaperLight`에 전함. 자판이 올라온 동안은 전하지 않음 |
| `Modifier.searchLight(on, shape)` | 검색을 여는 순간 테두리 한 바퀴 |
| `Modifier.landingLight(key, shape, from, pad, power)` | 놓은 자리의 테두리 한 바퀴. `key`가 바뀔 때만 돌고, 처음 값과 `null`로 바뀔 때는 돌지 않음(놓은 것만 값을 주고 나머지는 `null`). 면이 없는 부품은 `pad`만큼 바깥으로 |
| `LinkGlow` (`Off` · `Find` · `Ask` · `Join` · `Live` · `Fail`) · `LinkLight(glow, shape, modifier)` | 웹 연결 판 · 막대의 바탕 빛. `Join` → `Live`에서 둘레 한 바퀴 |
| `LightDebug` | 시각 · 진입 · 스크롤 · 테두리를 멈춰 보는 값, 대체 그림 · 동작 줄이기 강제. 디버그 화면 전용 |

들어갈 때는 `enter(x)` 다음에 `home = false`, 돌아올 때는 `back()` 다음에 `home = true`. `home`만 바꾸면 제자리에서 켜지고 꺼짐.

### 규칙

- 부품의 자리: 종이 바탕 → `PaperLightLayer` → 글. 가운데는 짙기 한도(책의 색 .22 / .40, 일곱 색 .18 / .32)까지만 비쳐 글자 대비 4.5:1을 지킴. 연결 막대(높이 64)에서는 빛이 글 밑까지 오므로 본문 색 글만.
- 가장자리 24 안쪽은 네 변 모두 온전하고 매끈하게 옅어짐. 글은 그 안쪽에만 둠.
- 그리는 자리: 빛이 닿는 바닥 · 위 · 양옆의 띠만. 쉴 때는 바닥 띠 하나를 초당 30장, 움직이는 동안만 120 요청. 화면이 RESUMED가 아니거나 빛이 없으면 멈춤. 절전 모드면 흐르지 않음.
- 동작 줄이기: 메인 홈 · 연결은 멈춘 한 장, 진입 · 스크롤 · 검색은 없음, 놓기는 테두리가 옅게 켜졌다 꺼짐. 셰이더를 못 쓰는 기기(API 33 미만)도 같으며, 그림은 같은 식을 CPU로 한 번 셈한 것.
- 상태는 이어짐: 도중에 되돌아가도 지금 값에서 출발. 빛을 껐거나 동작 줄이기인 동안의 `enter` · `back` · `pull`은 흘려보내므로 나중에 되살아나지 않음.
- 파일: 장면마다의 셈과 셰이더 글 `LightField.kt`, `android.*`를 쓰는 곳은 `LightShaderAndroid.kt` 하나. 셰이더 글은 AGSL과 SkSL의 공통 문법만.

### 출처

- 빛의 짜임: voice-glow(MIT, Copyright (c) 2026 Jakub Antalik, https://github.com/Jakubantalik/Libraries.dev). 전문 `src/main/assets/licenses/voice-glow.txt`.
- 디버그 화면: `app/src/debug`의 `LightLabActivity`(라벨 「빛 확인」).
