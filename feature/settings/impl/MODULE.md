# feature:settings:impl — 설정 · 앱 아이콘

패키지 `app.civilight.pro.feature.settings.impl`. 범위: `docs/00-scope.md` 「설정 > 테마」(앱 아이콘 포함). 프로젝트 밖 화면이라 사이드 패널이 없고, 위 막대 왼쪽은 늘 ←(`BackButton`).

## 공개 화면 (`Screens.kt`, 이름 · 인자 고정 — `app/Root.kt`가 부름)

| 함수 | 키 | 하는 일 |
| --- | --- | --- |
| `SettingsScreen()` | `SettingsKey` | 밝기 · 테마 · 파일에서 테마 불러오기 · 앱 아이콘 행 · 정보 |
| `AppIconScreen()` | `AppIconKey` | 아이콘 8개 격자, 확인 대화상자, 별칭 전환 |

## 설정 (`SettingsContent.kt`, `ThemeCards.kt`)

- **밝기**: 시스템 · 라이트 · 다크 분할 버튼 → `settings.setDarkMode`. 바로 적용.
- **테마**: `themes.themes`의 테마마다 카드. 카드에는 이름(`nameKo`, 데이터에서 읽음 — 기본 테마 「탐정」도 하드코딩 안 함)과 토큰 색으로 그린 작은 미리보기(라이트 | 다크 각각 바탕 · 면 · 동작 색 · 표식 색 · 반대 색 띠). 고른 카드 = 바이올렛 2dp 테 + 체크. 누르면 `settings.setTheme(id)`로 바로 적용. 좁은 화면 2열, 넓은 화면 3열.
  - 불러온 테마에만 「지우기」(휴지통) → 확인 대화상자 → `themes.remove(id)`. 지금 쓰는 테마면 먼저 기본 테마로 바꾼다.
- **파일에서 테마 불러오기**: SAF `OpenDocument`(`*/*`) → `themes.import(uri)`. 성공하면 그 테마를 고르고 알림 띠. 실패하면 「테마를 불러오지 못했어요 · <이유>」 알림 띠(이유가 한글이 아니면 일반 문구). 아래에 「테마는 데이터 파일(.theme.json)」 안내와 문서 링크(`ACTION_VIEW`, artifact 저장소 `docs/04-theme-plugin.md`).
- **앱 아이콘 행**: 지금 아이콘 그림(`AppIconImage`) + 이름 → `AppIconKey`.
- **정보**: 앱 이름, 버전(`versionName`), 「오픈소스 라이선스」 → 정적 목록 대화상자(`Common.kt`).
- 넓은 화면: 가운데 640dp 한 줄.
- 알림 띠는 `surfaceContainer` 면(반대 색 띠를 쓰지 않음, home 모듈과 같은 모양).

## 앱 아이콘 (`AppIconContent.kt`, `AppIconSwitcher.kt`)

- 안내 한 줄 + 8개 격자(`AppIcons.All` 순서, 첫 칸 = 기본). 좁은 화면 3열, 넓은 화면 4열. 칸마다 원 아이콘 64dp + 아래 이름. 지금 아이콘 = 바이올렛 바깥 테 + 체크 + 굵은 이름. 읽기 이름 = 「<이름>」 또는 「<이름> · 지금 아이콘」.
- 다른 아이콘을 누르면 확인 대화상자: 미리보기 · 「○○(으)로 바꿀까요?」 · 앱이 닫힐 수 있음 · 런처에 따라 홈 화면 바로가기가 사라지거나 늦게 보일 수 있음 · 「바꾸기」/「취소」.
- 바꾸는 순서: `settings.setAppIcon(새 id)` 저장 → 새 별칭 `ENABLED` → 나머지 별칭 `DISABLED`(이전 별칭은 맨 마지막, 이것을 끄면 시스템이 앱 화면을 닫음). 모두 `DONT_KILL_APP`. 컴포넌트 = `ComponentName(context.packageName, AppIcons.aliasName(icon))` — 디버그 빌드(`app.civilight.pro.debug`)에서도 클래스 이름은 `app.civilight.pro.Icon_*`.
- 예외가 나면: 이전 별칭을 다시 켜고, 새 별칭을 끄고, 설정도 이전 값으로 되돌린 뒤 실패 대화상자(「다시 시도」/「닫기」). 진입점이 하나도 없는 상태는 만들지 않는다.
- 맞추기(`AppIconSwitcher.reconcile`, 설정 · 앱 아이콘 두 화면을 열 때): PackageManager를 믿는다. 켜진 별칭이 하나면 설정을 그것으로, 하나도 없으면 기본을 다시 켜고 설정도 기본으로, 여럿이면 설정값(없으면 첫 것)만 남기고 끈다. `COMPONENT_ENABLED_STATE_DEFAULT`는 매니페스트 값(기본 아이콘만 켜짐)으로 본다.

근거: artifact 저장소 `research/app-icon-picker.md`(Signal · DuckDuckGo · Firefox 참고안, 전환 순서 · 복구 루틴), 시안 `design/features/gen/appicon.py` · `flow.py`(과업 5 · 6) · `color.py`(5번 페이지).

## 의존

`feature:settings:api`(키), `core:ui`(→ `core:data` 설정 · 테마 저장소, `core:designsystem`, `core:navigation`, activity-compose), `core:brand`(`AppIcons`, `AppIconImage`), Compose UI · foundation · material3 · material-icons-extended.

## 원안과 다른 점

- 시안은 「설정 → 테마 → 앱 아이콘」 세 화면이지만 키가 둘(`SettingsKey`, `AppIconKey`)이라 설정 한 화면에 밝기 · 테마 · 불러오기 · 앱 아이콘 행 · 정보를 묶었다(리드 지시).
- 밝기 순서는 시안 「라이트 · 다크 · 시스템」 대신 「시스템 · 라이트 · 다크」, 확인 버튼은 「아이콘 바꾸기」 대신 「바꾸기」, 실패는 스낵바 대신 대화상자(리드 지시).
- 「글꼴」 행은 없다 — core에 글꼴 프리셋 기능이 아직 없다.
- 확인 대화상자의 시작 화면 미리보기(「한 번 더」 재생)는 정지 아이콘 그림으로 줄였다.
- 테마 카드 미리보기에 반대 색 띠 견본이 들어간다. 띠는 원래 장면 블록 · 사이드 패널에만 쓰지만, 이것은 그 테마의 색을 보여 주는 견본이라 예외(리드 지시). 색은 `Cv.colors`가 아니라 그 테마 토큰에서 바로 읽는다.

## 남은 일

- 실기기 확인: Pixel · Samsung에서 별칭 전환 뒤 앱 닫힘, 홈 화면 아이콘 자리 유지, 반영 시간.
- 맞추기는 지금 설정 화면을 열 때만 돈다. 앱 시작 때(`app/`) 한 번 부르는 것이 맞다 — `AppIconSwitcher`가 `internal`이라 공개 API로 내보내야 한다(리드에게 제안).
- API 33+ `setComponentEnabledSettings`(한꺼번에 바꾸기)는 쓰지 않았다(minSdk 29).
