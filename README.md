# Civilight Pro

안드로이드 폴더블 기기에 최적화된 **세계관 구축 / 시나리오 제작** 앱.

> 현재 단계: **0.6.0.0-Claude 프리릴리즈** (2026-12-25).

### 🔗 [웹에서 열기 → lenticualrstone.github.io/civilight-pro](https://lenticualrstone.github.io/civilight-pro/)
휴대폰의 글을 컴퓨터 브라우저에서 고칩니다. 웹에 뜬 QR을 앱의 **웹 연결**(메인 홈 위 막대, 프로젝트 안에서는 더 보기)로 스캔하면 이어집니다. 파일은 휴대폰에만 있고 브라우저에는 남지 않습니다.

- 설계 문서·디자인 시안·리서치·기록: [`civilight-pro-artifact`](https://github.com/Lenticualrstone/civilight-pro-artifact)
- 에이전트 작업 지침: [`AGENTS.md`](AGENTS.md)
- 내려받기: [Releases](https://github.com/Lenticualrstone/civilight-pro/releases)

## 핵심 기능
1. 메인 홈: 검색 · 새로 만들기 · 이어 쓰기 · 최근 프로젝트. 접은 화면은 서랍, 펼친 화면은 사이드바
2. 원고: 대화하듯 쓰는 편집기(대사 / 지침 / 장면, 얼굴로 화자 전환), 쓰던 글과 보던 자리 이어 쓰기
3. 위키: 종류별 문서(속성 · 글 · 각주 · 관계 · 백링크)와 타임라인
4. 관계도: 문서와 장을 놓고 잇기, 관계 이름, 자동 정렬, 리스트로 보기
5. 메모와 메모 관계도, 다른 앱의 「공유하기」로 받기
6. 전체 검색, 휴지통(30일), 숨긴 프로젝트(기기 잠금)
7. `.cvlt` 파일로 가져오기 · 내보내기, 모두 내보내기. 못 읽은 부분은 원본을 남기고 알림
8. 테마(데이터 파일 `.theme.json`) · 어두운 화면 · 글꼴 · 배경 빛 · 용어 · 앱 아이콘 9종
9. 웹 연결: [웹 버전](https://lenticualrstone.github.io/civilight-pro/)에서 휴대폰의 글 고치기(웹 코드는 브랜치 `claude/qr-wireless-web`, 배포는 Actions › 웹 배포)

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
