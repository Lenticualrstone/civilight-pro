# feature:settings:impl — 설정

패키지 `app.civilight.pro.feature.settings.impl`. 시안: `design/simple-system` 14 설정 · 11 테마 · 12 앱 아이콘(`gen/net.py` · `gen/extra.py`).

## 공개 화면 (`Screens.kt`)

모두 [Settings](src/main/kotlin/app/civilight/pro/feature/settings/impl/Settings.kt) 하나를 부른다. `SettingsScreen()`은 목록부터, 나머지(`ThemeScreen` · `FontScreen` · `TermsScreen` · `AppIconScreen` · `LinkSettingsScreen` · `AboutScreen` · `LicenseScreen`)는 그 자리부터.

## 짜임

- **무엇을 보고 있는지는 `Place` 하나**(`rememberSaveable`). 좁으면 목록과 속 화면이 번갈아, 넓으면(840 이상) 목록 300 | 세로선 | 속. 속은 폭과 상관없이 같은 자리에서 그려서 접고 펴도 보던 항목 · 열린 시트가 남는다.
- 설정 안에서는 화면을 쌓지 않는다. 쌓으면 넓은 화면에서 왼쪽 목록까지 함께 바뀌며 깜빡인다. 뒤로 가기는 라이선스 → 정보 → 목록 → 온 곳.
- 「밝기」와 「테마」는 목록에서 두 줄이지만 같은 화면(`ThemeContent`)이다.
- 「휴지통」은 홈 모듈의 화면이다. 넓으면 `LocalDetailPane`으로 옆 칸에 열고, 좁으면 그 화면(`TrashKey`)으로 간다. 옆 칸에 연 채 접으면 같은 화면으로 옮겨 준다. 목록의 개수에는 숨긴 프로젝트의 것을 세지 않는다.

| 파일 | 하는 일 |
| --- | --- |
| `Settings.kt` | 뿌리 · 목록 · 뒤로 가기 |
| `ThemeContent.kt` | 밝기 · 테마 · 테마 가져오기와 삭제 · 배경 빛 · 흐린 글자 알림 |
| `ThemeContrast.kt` | 흐린 글자 셈(대비 4.5 미만), 테마 줄의 색 셋 |
| `FontContent.kt` | 글꼴 셋과 미리 보기(칸의 높이는 세 글꼴 가운데 가장 큰 것). 고르는 줄 `ChoiceRow` |
| `TermsContent.kt` | 용어 셋과 미리 보기. 이름은 모두 `AppCopy`에서 |
| `AppIconContent.kt` | 아이콘 아홉, 바꾸기 전 확인 |
| `AboutContent.kt` · `Licenses.kt` | 정보 · 라이선스 목록 · 저작권 표시와 전문 |
| `EvenRow.kt` | 같은 폭의 칩 줄. 글이 커서 안 들어가면 위아래로 |
| `SettingsAndroid.kt` | 안드로이드에만 있는 것: 버전, 아이콘 바꾸기, 전문 읽기 |

## 테마 가져오기

`themes.read(uri)`(읽기만) → 흐린 글자가 없으면 바로 `themes.add`, 있으면 시트로 알리고 「그대로 적용」에서 넣는다. 막지 않는다. 대비는 파일에 적힌 색으로 잰다(그릴 때는 `core:designsystem`이 보조 글자 · 링크 · 강조를 4.5까지 고쳐 그린다 — 본문은 그대로).

## 앱 아이콘

확인 → 쓰던 글 넘기기(`LocalFlusher`) → 설정 저장 → `AppIconSwitch.turn`. 별칭을 바꾸는 순간 시스템이 앱 화면을 닫으므로 이 차례를 지킨다. 못 바꾸면 설정도 되돌린다.

## 라이선스

- `Licenses.kt`의 목록은 실제로 앱에 드는 것만. 의존성이나 옮겨 온 코드가 바뀌면 함께 고친다. 확인: `:app:dependencies --configuration releaseRuntimeClasspath`와 코드의 출처 주석.
- 전문은 `src/main/assets/licenses/`(Apache-2.0 · MIT · BSD-3-Clause · OFL-1.1). 저작권 표시는 목록에.
- 시험 `SettingsTest`: 전문이 모두 있는지, 줄바꿈만 고치고 글은 그대로인지, 앱에 든 테마에 흐린 글자가 없는지.

## 의존

`feature:settings:api` · `feature:home:api`(휴지통 열쇠) · `core:ui` · `core:brand` · `core:plugin`(테마 파일 오류 구분).
