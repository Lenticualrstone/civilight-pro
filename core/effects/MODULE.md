# core:effects — 실시간 연출(탐정 시안 9판)

패키지 `app.civilight.pro.core.effects`. 범위는 탐정 시안의 실시간 셰이더 연출이에요. 시안은 artifact 저장소 `design/detective-motion/gen/`의 `liquid3d.py`, `liquid.py`, `card.py`, `gl.py`, `home.py`, `focus.py`이고, 모든 연출을 AGSL(API 33+)로 옮겼어요. 다른 모듈에 의존하지 않아요. Compose, 센서, Android 그래픽만 써요.

## 공통 규칙

- **품질**: 모든 연출이 `quality: EffectQuality`(High · Medium · Low)와 `reducedMotion: Boolean`(기본값 `rememberReducedMotion()` = 애니메이터 길이 배율 0)을 받아요.
- **늘 도는 무대**(모래시계 · 현상 액자 · 금 리본)
  - 60fps 상한이에요.
  - 화면이 안 보이면(STARTED 아님) 멈춰요.
  - 픽셀 상한이 있어요. 홈 표지는 16만, 넓은 화면은 23만, 리본은 30만 dp²이고, 여기에 품질 배율을 곱해요.
- **자동 품질 내리기**(늘 도는 무대에만 적용)
  - 무대가 시작되고 0.3초 뒤부터 1.5초 동안, 그린 프레임 사이 간격을 재요.
  - 가운데값이 20ms(60fps 예산 16.7ms의 1.2배)를 넘으면 그 화면에서만 한 단계 내려요(높음 → 보통 → 낮음). 내린 뒤에는 다시 재요.
  - 낮음에서도 넘으면 움직이지 않는 정지 그림 한 장으로 바꿔요.
  - 한 번 내리면 그 화면에 있는 동안 다시 올리지 않아요. 화면을 나갔다 오면 처음 품질부터 다시 재요.
  - 사용자 설정값은 바꾸지 않아요.
- **셰이더 실패 대체**
  - API 29–32, 셰이더 만들기 실패, 그리기 중 예외가 생기면 앱이 죽지 않고 Canvas 대체 그림으로 내려가요.
  - 오류는 로그 태그 `CivEffects`에 남아요.

## 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `EffectQuality` | High · Medium · Low (해상도 배율 · 걸음 수 · 유리 굴절 · 바닥 되비침 · 먼지 · 봉인 해상도 · 그림자 표본) |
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
| `EffectsDebug` · `compileAllEffectShaders()` | 디버그용이에요. 대체 그림 강제, 셰이더 일부러 실패, 자동 내리기 끄기, 진행 멈춤을 할 수 있어요 |

## 출처

- 기법 조각(MIT): Inigo Quilez의 smooth min, 거리 함수, 사면체 법선, 코사인 팔레트, 타원체 거리예요.
- 공개 글의 수식: ACES 근사(Narkowicz), Schlick 프레넬, Felzenszwalb · Huttenlocher 거리 변환이에요.
- 그 밖의 코드는 옮기지 않았어요.
- 디버그 화면: `app/src/debug`의 `EffectsLabActivity`(라벨 「연출 확인」)예요.
