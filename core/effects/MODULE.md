# core:effects — 실시간 연출(탐정 시안 9판)

패키지 `app.civilight.pro.core.effects`. 범위는 탐정 시안의 실시간 셰이더 연출이에요. 시안은 artifact 저장소 `design/detective-motion/gen/`의 `liquid3d.py`, `liquid.py`, `card.py`, `gl.py`, `home.py`, `focus.py`이고, 모든 연출을 AGSL(API 33+)로 옮겼어요. 다른 모듈은 `core:designsystem`(테마 색 · 동작 줄이기)만 써요. 그 밖에는 Compose, 센서, Android 그래픽만 써요.

## light — 종이 둘레의 빛

패키지 `app.civilight.pro.core.effects.light`. 시안 `design/simple-system/gen/`의 `lux_field.js`(식) · `anim/light.js`(시간표) · `anim/kit.js`(테두리 빛) · `glow.py` · `weblink.py`(가림과 한도)를 옮긴 것. 아래의 옛 연출과 서로 기대지 않음.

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

## 공통 규칙

- **품질**: 모든 연출이 `quality: EffectQuality`(High · Medium · Low, 사용자 「연출 품질」)와 `reducedMotion: Boolean`(기본값 `rememberReducedMotion()` = 애니메이터 길이 배율 0)을 받아요.
- **주사율**(`EffectsPacing` · `LocalEffectsPacing`, 앱 뿌리에서 설정 값으로 넣음)
  - 「평소 무대 주사율」 30 · 60 · 120(처음 값 60): 늘 도는 무대가 그리는 횟수 상한이자 화면에 요청하는 값이에요.
  - 「전환 주사율」 60 · 120(처음 값 120): 전환 · 녹음 · 봉인 · 순간 효과가 **도는 동안만** 요청해요. 끝나면 요청을 없애요.
  - 요청은 `Modifier.preferredFrameRate(숫자)`(Android 15+ ARR)예요. 폴드8은 범주 high가 90이라 120은 숫자로 요청해요. 그 아래 API에서는 요청 없이 그리는 횟수 상한만 지켜요.
  - 그리는 횟수 상한: 직전에 그린 뒤 목표 간격의 0.9배(60fps = 15ms, 30fps = 30ms) 안이면 그리지 않아요.
- **늘 도는 무대**(모래시계 · 현상 액자 · 금 리본)
  - 화면이 안 보이면(STARTED 아님) 멈춰요.
  - 동작 줄이기면 사용자 품질 · 화면 밀도(최대 2배)로 또렷한 정지 그림 한 장이에요.
- **품질 사다리**(`StageLadder`, 늘 도는 무대에만 적용)
  - 칸: 밀도 1.34 → 1.0 → 0.8 → 0.67 px/dp, 그다음 0.67에서 그리는 횟수를 반씩 30까지(평소 60이면 0.67@30 한 칸, 120이면 0.67@60 · 0.67@30).
  - 칸마다 품질 칸(걸음 수 · 유리 안 걷기 · 바닥 되비침 · 먼지)을 짝지어요: 1.34 높음, 1.0 · 0.8 보통, 0.67 낮음.
  - 사용자 「연출 품질」은 시작 칸이에요. 높음 1.34, 보통 1.0, 낮음 0.67부터예요.
  - 칸 픽셀 상한 = 밀도² × 41만 dp²(잰 화면 = 폴드 커버 전체 화면). 펼친 화면도 같은 칸이면 커버와 같은 픽셀 수까지만 그려요.
  - 실기기(폴드8 커버 홈 무대): 0.67 → 60fps, 1.34 → 약 40fps, 2.0 → 19fps.
- **자동 품질 내리기**
  - 무대가 시작되고 0.3초 뒤부터 1.5초 동안, 그린 프레임 사이 간격을 재요.
  - 가운데값이 기대 간격(목표 fps · 화면 주사율로 정함)의 1.2배를 넘으면 그 화면에서만 한 칸 내려요. 내린 뒤에는 다시 재요.
  - 맨 아래 칸에서도 넘으면 그 칸 그대로 계속 돌아요. 정지 그림으로 가지 않아요(정지 그림은 「큰 연출」 끔 · 동작 줄이기일 때만).
  - 한 번 내리면 다시 올리지 않아요. 화면을 나갔다 와도 같은 맥락(사용자 품질 · 평소 주사율 · 화면 크기)이면 자리 잡은 칸(발열로 내린 칸 포함)부터 재요. 재기는 계속하되 내려가기만 해요.
  - 올려 보는 것은 「연출 품질」 · 평소 주사율을 바꿨을 때, 커버 ↔ 펼침으로 화면 크기가 바뀌었을 때, 앱을 새로 시작했을 때뿐이에요.
  - 사용자 설정값은 바꾸지 않아요.
- **자리 잡은 칸 나눠 쓰기**(`StageShare`, 앱 전체 하나)
  - 홈 무대(또는 처음 도는 무대)가 자리 잡은 칸을 기억해요.
  - 「열기」 녹음 · 전환 · 봉인(도는 동안) · 액자 카드는 그 칸의 밀도 · 품질 칸을 이어받아요. 녹음은 중간에 재지 않아요.
  - 순간 효과(스플래시 · 저장 등)는 밀도를 이어받지 않고 예전 식(화면 밀도 최대 2배 × 품질)이에요. 주사율 요청만 따라요.
  - 작은 무대(설정 미리보기 · 색 고치기)는 칸을 올려 나눠 주지 못해요. 칸 픽셀 상한의 40% 이상을 그린 무대만 올릴 수 있고, 내리는 것은 늘 돼요.
  - 금 리본은 그 칸에서 시작해 다시 재요.
  - 아직 아무도 재지 않았으면 사용자 설정의 한 칸 아래로 시작해요.
- **발열**(ADPF `PowerManager.getThermalHeadroom(10초)`, API 30+)
  - 재는 무대가 도는 동안만, 앱 전체에서 10초에 한 번까지 읽어요(더 자주 부르면 NaN).
  - 0.85 이상이면 한 칸, 0.95 이상이면 맨 아래 칸으로 내려요. 읽을 때마다 다시 판단해요.
  - 여유가 돌아와도 올리지 않아요. NaN · 미지원은 무시해요.
- **셰이더 실패 대체**
  - API 29–32, 셰이더 만들기 실패, 그리기 중 예외가 생기면 앱이 죽지 않고 Canvas 대체 그림으로 내려가요.
  - 오류는 로그 태그 `CivEffects`에 남아요.

## 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `EffectQuality` | High · Medium · Low (사다리 시작 칸 · 걸음 수 · 유리 굴절 · 바닥 되비침 · 먼지 · 봉인 해상도 · 그림자 표본) |
| `EffectsPacing(stageFps, transitionFps)` · `LocalEffectsPacing` | 평소 무대 · 전환 주사율(처음 값 60 · 120) |
| `rememberReducedMotion()` | 시스템 「애니메이션 삭제」 |
| `HourglassStage(modifier, colors, tilt, quality, lit, reducedMotion, state, layout, focus)` | 홈 모래시계 무대. 누르면 `state.nudge()`가 340ms 기울며 출렁여요. `lit`은 Boolean(420ms로 바뀜) 또는 Float(넘기는 손가락을 따라감). `focus: HourglassSlot?`는 1.25초 주기로 숨 쉬듯 강조해요 |
| `HourglassColors(clock, glass, liquid, light)` · `HourglassColors.lerp` | 색 네 칸. 넘기는 동안 섞어요 |
| `HourglassLayout` (`Cover` · `WideSideSummary` · `WideFull`) | 무대 안 영역 · 크기 · 픽셀 상한 · 카드 크기 |
| `DevelopFrameStage(modifier, cover, colors, tilt, quality, lit, reducedMotion, state, layout, icon, coverNext, coverMix)` | 현상 액자예요. 맑은 아크릴 두 장(네 모서리 45°)과 옅은 무지개, 금 먼지 일곱 점으로 이뤄져요. 표지는 긴 변 1024px로 줄여요. 표지가 없으면 각인이에요. `state.press()`는 320ms 눌림과 무지개 한 번이에요 |
| `HomeStage(view, …)` | 두 보기를 한 무대로 그려요. `view`가 바뀌면 「녹아 다시 굳음」이에요(1000ms = 녹기 420 · 퍼짐 260 · 굳음 320, 반대 800ms) |
| `HomeOpenMelt(state, modifier, quality, reducedMotion, onCovered, onFinished)` · `rememberHomeOpenMeltState()` | 홈 「열기」 녹음이에요. `state.open(snapshot)`은 1800ms, `close`는 1500ms예요. `uiAlpha`는 홈 글자 투명도, `hurry()`는 녹기를 3배로 빠르게 해요. 품질이 낮으면 물결 세 박자로 바뀌어요. `HomeOpenSnapshot.stage`(무대 사각형 px)를 주면 그 안에서 녹기 시작해 화면 전체로 넓어져요 |
| `GoldRibbonStage(modifier, quality, reducedMotion, state)` | 큰 연출인 금 액체 리본이에요. `state.windIn()`은 1800ms 동안 감아요 |
| `WaxSeal(modifier, state, paper, quality, reducedMotion)` | 큰 연출인 진홍 밀랍 봉인이에요. `lock()`은 1500ms, `unlock()`은 1100ms예요 |
| `LiquidTransition(state, kind, modifier, dark, quality, reducedMotion, outgoing, incoming)` | 화면 전환이에요. 장 넘기기 물결(960/700), 검은 태양(900/650), 수은 막(760/570)이 있어요. 동작 줄이기에서는 150ms 페이드예요 |
| `SplashMoment` · `SaveMoment(line)` · `SolveMoment(from, to, thickness)` · `LinkMoment(from, to, thickness)` · `ClueMoment(badge)` | 순간 효과예요. `MomentState.play()`로 시작하고, `done`이 되면 부르는 쪽이 끝 상태를 보여요. 좌표는 덮개 안의 px예요 |
| `LinkThickness` | 얇게 .4 · 보통 1 · 굵게 2.1 |
| `rememberDeviceTilt(enabled)` | 회전 벡터 센서로 기울기를 읽어 -1‥1 Offset으로 돌려줘요. 꺼져 있거나 센서가 없으면 (0, 0)이에요 |
| `BackdropMode` · `FrostStrength` · `Modifier.backdropBehind/backdropScrim/frostSource/frostedPanel` · `TextStyle.withFrostHalo` | 뒤 배경 처리예요. 어둡게만 32%, 배경 블러 16dp(API 31 미만에서는 40%), 서리유리 셋(44%·10px / 34%·6px / 24%·4px) |
| `EffectsDebug` · `compileAllEffectShaders()` | 디버그용이에요. 대체 그림 강제, 셰이더 일부러 실패, 자동 내리기(발열 포함) 끄기, 진행 멈춤을 할 수 있어요. 무대별 칸 · 잰 값 · 나눠 쓰는 칸 · 열 여유를 글로 남겨요 |

## 출처

- 기법 조각(MIT): Inigo Quilez의 smooth min, 거리 함수, 사면체 법선, 코사인 팔레트, 타원체 거리예요.
- 공개 글의 수식: ACES 근사(Narkowicz), Schlick 프레넬, Felzenszwalb · Huttenlocher 거리 변환이에요.
- 그 밖의 코드는 옮기지 않았어요.
- 디버그 화면: `app/src/debug`의 `EffectsLabActivity`(라벨 「연출 확인」)예요.
