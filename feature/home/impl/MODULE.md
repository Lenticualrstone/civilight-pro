# feature/home/impl — 홈 · 모든 프로젝트 · 프로젝트 홈 · 설정

패키지 `app.civilight.pro.feature.home.impl`. 데이터는 `ProjectRepository` / `ProjectStore` / `SettingsRepository`(core:data)로만 읽고 쓴다.

## 공개 화면 (`Screens.kt`, 이름 · 매개변수 고정)

| 함수 | 키 | 하는 일 |
| --- | --- | --- |
| `HomeScreen()` | `HomeKey` | 메인 홈(앱 첫 화면) |
| `LibraryScreen()` | `LibraryKey` | 모든 프로젝트 |
| `OverviewScreen(key)` | `OverviewKey` | 프로젝트 홈 |
| `ProjectSettingsScreen(key)` | `ProjectSettingsKey` | 프로젝트 설정 |
| `UnreadScreen(key)` | `UnreadKey` | 읽지 못한 부분 |
| `ImportSheet(doc, onDone)` | — | 가져오기 시트. 껍데기(밖에서 연 파일)와 홈이 함께 쓴다 |
| `SearchScreen` · `TrashScreen` · `HiddenScreen` · `ArchiveScreen` · `NotesScreen` | 같은 이름의 키 | 검색 · 휴지통 · 숨긴 프로젝트 · 보관함 · 메모 |

`Retired.kt`에는 껍데기의 등록에서 빠질 때까지 남겨 둔 빈 함수만 있다.

## 파일

- `ProjectShelf.kt`: 무엇을 보일지의 셈(순수). **숨긴 프로젝트를 거르는 곳은 `shelfOf` 하나** — 홈 · 최근 · 이어 쓰기 · 목록 · 보관함 묶음 · 열 수 없는 줄이 모두 이것만 본다. 보고 있는 동안 차례는 바뀌지 않는다(`rememberStill`).
- `HomeScreen.kt` · `AppName.kt` · `ResumeCard.kt`: 메인 홈. 구분선이 없다(이 화면만). 이어 쓰기 카드는 아직 세지 않았으면 자리만 비워 둔다.
- `ProjectList.kt` · `BrokenSheet.kt`: 모든 프로젝트와 열 수 없는 프로젝트.
- `ProjectDoor.kt`: 프로젝트 하나에 하는 일(메뉴 · 이름 · 별 · 보관 · 그 밖의 칸). 바꾸지 못했으면 까닭을 알린다 — 화면에서 저장소의 `Boolean`을 버리지 말고 이것을 거친다.
- `ProjectSheets.kt`: 새 프로젝트 · 이름과 소개.
- `ProjectHome.kt` · `ProjectHomeParts.kt`: 프로젝트 홈. 600부터 원고와 위키가 두 칸(글자 150%부터는 다시 한 칸).
- `ProjectSetup.kt` · `KindsSheet.kt`: 프로젝트 설정 · 페이지 종류. 종류를 지우면 남은 페이지는 보통 종류 「종류 없음」(id `none`)으로 옮긴다.
- `UnreadScreen.kt` · `ImportSheet.kt` · `Sample.kt`(예시 프로젝트).

내보내기는 core:ui `rememberExporter`, 삭제 · 숨기기 · 복원은 `rememberTrasher`, 커버는 `PortraitEditorSheet`.

## 의존

core:ui · core:brand(표식) · feature:home:api, 이동용 키만 feature:scenario · wiki · mindmap · settings의 api.
