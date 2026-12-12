# Civilight Pro

안드로이드 폴더블 기기에 최적화된 **세계관 구축 / 시나리오 제작** 앱.

> 현재 단계: **0.5.0.0-Claude 프리릴리즈** (2026-12-12).

### 🔗 [웹에서 열기 → lenticualrstone.github.io/civilight-pro](https://lenticualrstone.github.io/civilight-pro/)
휴대폰 앱의 서재를 브라우저에서 고칩니다. 웹에 뜬 QR을 앱 **설정 › 웹에 연결**(또는 앱 패널 「웹에 연결」)로 찍으면 이어져요. 파일은 휴대폰에만 있고 브라우저에는 남지 않습니다.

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
8. QR 무선 연결 — [웹 버전](https://lenticualrstone.github.io/civilight-pro/)에서 휴대폰 파일 고치기(웹 코드는 브랜치 `claude/qr-wireless-web`, 배포는 Actions › 웹 배포)

## 버전 규칙
`a.b.c.d-에이전트` — a: 프리릴리즈 0 / 정식 1, b: 중대 기능 업데이트, c: 사소한 기능 추가 · 중대 버그 수정, d: 사소한 버그 수정. 뒤에 코드를 쓴 에이전트 이름(Claude · Antigravity · Codex · Cursor · Grok Build · Grok Bot)을 붙입니다.
버전은 `gradle.properties`의 `civilight.version` · `civilight.agent` 두 줄로 정합니다. versionCode는 a·10⁹ + b·10⁶ + c·10³ + d.

## 빌드
- JDK 21, Android SDK (compileSdk 37)
- 디버그: `./gradlew :app:assembleDebug`
- 릴리스: `./gradlew :app:assembleRelease` — 서명 정보는 저장소 밖에 둡니다. 환경 변수 `CIVILIGHT_SIGNING`에 `signing.properties` 경로를 주거나, 홈 폴더의 `.civilight-keys/signing.properties`를 씁니다(`storeFile` · `storePassword` · `keyAlias` · `keyPassword`). 없으면 서명되지 않은 APK가 나옵니다.
- 단위 테스트: `./gradlew testDebugUnitTest`

## 모듈
`app` · `core:{model, format, plugin, data, designsystem, brand, ui, navigation, effects, link}` · `feature:{home, scenario, mindmap, wiki, settings}:{api, impl}`. 경계와 규칙은 artifact 저장소 `docs/02-architecture.md`.

## 기술 스택
Kotlin · Jetpack Compose · Material 3 · Navigation 3 · Jetpack WindowManager · kotlinx.serialization
