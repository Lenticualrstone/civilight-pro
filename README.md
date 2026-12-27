# Civilight Pro

안드로이드 폴더블 기기에 최적화된 **세계관 구축 / 시나리오 제작** 앱.

> 현재 단계: **1.0.1.0-Claude 프리릴리즈** (2026-12-27).

- 설계 문서·디자인 시안·리서치·기록: [`civilight-pro-artifact`](https://github.com/Lenticualrstone/civilight-pro-artifact)
- 에이전트 작업 지침: [`AGENTS.md`](AGENTS.md)
- 내려받기: [Releases](https://github.com/Lenticualrstone/civilight-pro/releases)

## 핵심 기능
1. 서재(진행 중 · 보관) · 프로젝트 개요 · 사이드 패널(넓은 화면은 늘 펼침, 좁은 화면은 서랍)
2. 채팅형 원고 편집기 (대사 / 지침 / 장면, 프로필로 화자 전환)
3. 노드 캔버스 (문서 · 장을 놓고 잇기, 관계 이름, 각주, 분기, 목록으로 보기)
4. 위키 (분류별 카드 + 문서: 인포박스 · 섹션 · 각주 · 관계)
5. `.cvlt` 묶음 파일로 가져오기 · 내보내기
6. 표지 · 프로필 그림 (사진 자르기 · 다듬기 또는 아이콘 + 바탕색)
7. 테마(데이터 파일 `.theme.json`) · 다크 모드 · 앱 아이콘 8종

## 버전 규칙
`a.b.c.d-에이전트` — a: 프리릴리즈 0 / 정식 1, b: 중대 기능 업데이트, c: 사소한 기능 추가 · 중대 버그 수정, d: 사소한 버그 수정. 뒤에 코드를 쓴 에이전트 이름(Claude · Antigravity · Codex · Cursor · Grok Build · Grok Bot)을 붙입니다.
버전은 `gradle.properties`의 `civilight.version` · `civilight.agent` 두 줄로 정합니다. versionCode는 a·10⁹ + b·10⁶ + c·10³ + d.

## 웹 갈래
이 브랜치는 웹 버전(Kotlin/Wasm)만 짓습니다. 화면 · 셈 파일은 안드로이드 앱(main)의 것을 **글자 그대로** 옮겨 쓰고, 여기서 고치지 않습니다.

- 옮기기: `python3 tools/sync-app.py <앱 저장소 폴더>` — 모듈마다 `src/app` 전체를 채웁니다(어디서 왔는지는 `SYNCED`). 웹에서 쓸 수 없는 코드가 남아 있으면 파일 · 줄을 적고 1로 끝납니다.
- 웹에만 있는 것: 모듈마다 `src/web`. 앱의 `…Android.kt`는 옮기지 않고, 같은 이름의 함수를 `…Web.kt`에 둡니다.
- 앱이 부르는 Compose 함수를 웹에서만 달리해야 할 때는 스크립트의 `WEB_TWIN`에 적습니다(지금은 둘: 누를 수 있는 것 위의 손가락 커서 `core/designsystem/src/web/…/HandCursor.kt`, 자판의 복사 · 붙이기를 앱의 규칙에 잇는 `core/ui/src/web/…/WebClipboard.kt`). 앱 파일의 글은 그대로 두고 import만 덧댑니다.
- 앱이 새 화면으로 옮겨 가는 동안: 스크립트의 `OLD`(곧 갈리는 옛 화면)는 잠시 뺍니다. 옛 화면에 기대는 모듈은 그것이 갈릴 때까지 지어지지 않습니다.
- 앱 밖의 화면(연결 전 · 연결 중 · 끊김)은 `web/…/LinkScreens.kt`, 이어진 뒤의 휴대폰 상태 · 「연결 끊기」는 `shell/src/web/…/LinkDoorWeb.kt`에 있습니다.
- 휴대폰에 닿지 않은 글은 `web/src/unsent/…/Unsent.kt`가 쥡니다. 다시 이으면 휴대폰의 지금 서재를 받아 견준 뒤에 보냅니다: 휴대폰이 그대로면 그대로, 양쪽이 고쳤으면 합치고(`JsonMerge.kt`), 같은 글이 부딪치면 휴대폰의 것을 두고 웹의 것은 「… (웹)」으로 따로 둡니다. 입력 칸에 쓰던 글은 `Drafts.kt`. 화면 · 전송을 모르는 셈이라 `:core:check`가 시험합니다(`UnsentCases.kt`).
- 「이 컴퓨터 기억」은 같은 폴더의 `Kept.kt`(순수한 장부)가 맡고, 이 브라우저의 localStorage 한 자리(`civilight-kept`)에 연결 열쇠만 적습니다. 글은 적지 않습니다. 휴대폰에서 켰을 때만 생기고 30일 안 쓰면 지웁니다. 쪽지 모양은 앱 `core/link/MODULE.md`.
- `:core:jvm` = 앱이 쓰는 `java.*`의 흉내(메모리 디스크 · zip · 해시 …), `:core:check` = 흉내와 앱 시험을 node로 돌려 보기.

## 빌드
- JDK 21
- 웹(배포용): `./gradlew :web:wasmJsBrowserDistribution`
- 시험: `./gradlew :core:check:wasmJsNodeDevelopmentRun`

## 모듈
`web`(웹 앱) · `shell`(앱 껍데기 = 안드로이드 `:app`의 화면 여섯) · `core:{jvm, check}`(웹에만) · `core:{model, format, plugin, data, designsystem, brand, ui, navigation, effects}` · `feature:{home, scenario, mindmap, wiki, settings}:{api, impl}`. 경계와 규칙은 artifact 저장소 `docs/02-architecture.md`.

## 기술 스택
Kotlin · Jetpack Compose · Material 3 · Navigation 3 · Jetpack WindowManager · kotlinx.serialization
