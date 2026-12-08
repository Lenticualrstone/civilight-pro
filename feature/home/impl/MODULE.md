# feature/home/impl — 서재 · 개요 · 분류 페이지 · 보관한 문서

패키지 `app.civilight.pro.feature.home.impl`. 범위: `docs/00-scope.md` 1절(artifact 저장소), 화면 구조: `design/features/gen/flow.py`의 `scr_library` · `scr_overview*` · `scr_category` · `add_sheet` · 과업 1 · 2.

## 역할

앱 첫 화면(서재)과 프로젝트 홈(개요), 개요에서 들어가는 분류 페이지와 보관한 문서 화면. 데이터는 모두 `ProjectRepository` / `ProjectStore` / `SettingsRepository`(core:data)로만 읽고 쓴다. 파일을 직접 만지지 않는다.

## 공개 화면 (`Screens.kt`, 이름 · 매개변수 고정)

| 함수 | 키 | 하는 일 |
| --- | --- | --- |
| `LibraryScreen()` | `LibraryKey` | 서재 |
| `OverviewScreen(key)` | `OverviewKey` | 개요(프로젝트 홈 = 문서 목차) |
| `CategoryScreen(key)` | `CategoryKey` | 분류 페이지(소속별 묶음) |
| `ArchiveScreen(key)` | `ArchiveKey` | 보관한 문서 |

## 화면별

### 서재 (`Library.kt`)
- 위 막대 「서재」, 오른쪽 **파일 열기**(시스템 파일 고르기 → `importCvlt` → 개요) · **설정**(`SettingsKey`). 사이드 패널 · 독 없음.
- 맨 위 **이어 쓰기** 카드: 보관하지 않은 프로젝트 중 마지막으로 연 것. 프로젝트 이름 · 마지막 장 제목 · 마지막 블록 두 줄. 누르면 개요를 쌓고 그 위에 장을 쌓는다(뒤로 → 개요). 연 시각 표시(`markOpened`) · 마지막 프로젝트 저장(`setLastProject`).
- **진행 중 | 보관** 탭과 프로젝트 목록(제목 · 한 줄 소개 · 고친 때). 누르면 개요.
- 행마다 ⋮ 메뉴: 이름 · 소개 바꾸기 / 파일로 내보내기(`<제목>.cvlt`) / 보관(되돌리기 알림 띠) · 되돌리기 / 지우기(보관 탭에서만, 영구 삭제 확인).
- 오른쪽 아래 **+ 새 프로젝트** → 시트(제목 · 한 줄 소개 선택) → 만들면 바로 개요.
- 처음 열면(프로젝트 0개) 안내와 「새 프로젝트」 · **「예시 세계 만들기」**(`Sample.kt`: 「유리등 항로」 — 국가 2 · 세력 2 · 인물 4 · 장소 2 · 용어 2, 장면 · 대사 · 지침 블록이 든 장 하나, 관계 4개).
- 펼친 화면: 이어 쓰기 카드가 가로로(글 + 오른쪽 버튼), 프로젝트 목록 두 칸.

### 개요 (`Overview.kt`)
- 위 막대: 프로젝트 제목, 왼쪽 `ProjectNavButton(root = true)`, 오른쪽 저장 상태.
- 제목 · 한 줄 소개: 눌러서 그 자리에서 고친다(완료 글쇠, 다른 입력 칸으로 옮기기, 화면을 떠나기 중 먼저 일어난 때 저장). 소개가 비면 점선 밑줄 「한 줄 소개 쓰기」.
- **찾기**(이름 · 본문, `store.search`): 결과를 누르면 위키 문서 / 장 / 그 블록(`focusBlockId`). `OverviewKey.focusSearch`면 들어오자마자 찾기 칸에 커서.
- **이어 쓰기** 카드 → 마지막 장. 장이 비었으면 「첫 장 쓰기」.
- **분류 목록**(설정 화면처럼): 원고(장 · 블록 수 → 원고 탭) · 분류마다(개수 · 예시 이름 → 분류 페이지) · 노드(노드 · 연결 수 → 노드 탭) · 「분류 추가」(이름 + 아이콘 10개 중 하나) · 「보관한 문서」(개수).
- 사용자가 만든 분류를 **길게 누르면** 이름 · 아이콘 고치기, 비어 있으면 지우기(확인 후). 문서가 있으면(보관한 것 포함) 지울 수 없다고 알려 준다.
- 오른쪽 아래 **+ 새 문서** → 새 문서 시트.
- 펼친 화면: 머리 · 찾기 · 이어 쓰기(글 왼쪽 · 단추 오른쪽)는 넓게 한 줄, 분류 목록은 두 칸 격자(시안 `scr_overview_wide`).
- 읽기 전용(새 형식 파일)이면 안내를 띄우고 고치기 · + 를 숨긴다.

### 새 문서 시트 (`NewDocSheet.kt`)
- 개요에서: 맨 위 분류 막대(장 · 인물 · 국가 · 세력 · 장소 · 용어 + 사용자 분류). 분류 페이지에서: 막대 없이 그 분류로.
- 이름 한 칸(열리면 바로 글쇠판). 인물이면 **소속**(선택: 국가 · 세력 문서, 「북해 연합 › 등불조합」처럼).
- 만들면 새 장(`ChapterKey`) 또는 새 문서(`PageKey`)로 간다. 장 제목을 비우면 「N장」.

### 분류 페이지 (`Category.kt`)
- 위 막대: 분류 이름(+ 개수), 왼쪽 ←.
- 분류 안 찾기(이름 · 한 줄 설명 · 꼬리표).
- **소속으로 묶기**: 1단 = 국가(깃발) 또는 국가에 속하지 않은 세력(방패 + 「세력」 꼬리표), 2단 = 그 국가에 속한 세력. 소속이 없으면 맨 뒤 「소속 없음」. 모두 소속이 없으면 머리 없이 목록만. 가나다 색인은 없다. 묶음 머리를 누르면 그 국가 · 세력 문서.
- 오른쪽 아래 **+ 새 ○○** → 그 분류로 바로(인물이면 소속 선택).
- 펼친 화면: 묶음을 두 칸에 나눠 담는다(소속 없는 목록이면 문서를 두 칸으로). 찾기 칸은 목록 위에 고정.

### 보관한 문서 (`Archive.kt`)
- 보관한 장 · 위키 문서. 행마다 **되돌리기**(알림 띠에서 「열기」) · **영구 삭제**(확인 대화상자). 행을 누르면 열어 볼 수 있다.
- 펼친 화면: 칸이 680dp 이상이면 원고 | 위키 두 칸.

### 공통 (`Common.kt`, `DocLauncher.kt`)
- `PaneWidth`: 프로젝트 안 화면의 두 칸 기준. 넓은 화면은 사이드 패널(300dp)이 늘 보여 내용 칸이 400–600dp라서, core의 `WidthAware`(600dp) 대신 받은 칸 너비 520dp로 자른다.
- 프로젝트를 다 읽기 전(`store.loaded`가 false)에는 비었다고 그리거나 + 를 보이지 않는다(읽기가 끝나면 메모리를 덮어쓰기 때문).
- 알림 띠는 일반 면(반대 색 띠를 쓰지 않음), 확인 대화상자, 첫 글자 표(인물 = 원, 위키 문서 = 둥근 네모, 장 = 세로 네모), 시각 · 개수 글.
- `DocLauncher.kt`: 시스템 파일 열기 · 만들기. 이 모듈에는 activity-compose가 없어서 프레임워크 Fragment로 `startActivityForResult`를 부르고, 결과는 모듈 전역 보관함으로 받는다(파일 고르는 중에 접고 펼쳐 화면이 다시 만들어져도 결과를 잃지 않음).

## 의존

core:ui(→ core:data · core:designsystem · core:navigation), feature:home:api, 그리고 이동용 키만: feature:scenario:api(`ManuscriptKey` · `ChapterKey`), feature:wiki:api(`PageKey`), feature:mindmap:api(`NodesKey`), feature:settings:api(`SettingsKey`).

## 남은 문제

- **activity-compose**: `feature/home/impl/build.gradle.kts`에 `implementation(libs.androidx.activity.compose)`를 넣으면 `DocLauncher.kt`를 `rememberLauncherForActivityResult`로 바꿀 수 있다(지금 것은 지원 중단된 프레임워크 Fragment API).
- **서재 목록이 다 읽혔는지** 알 길이 없어(`ProjectRepository`에 loaded 없음) 처음 0.4초는 첫 실행 안내를 그리지 않는다.
- 목록의 「고친 때」는 `ProjectMeta.updatedAt`인데, 프로젝트를 열기만 해도(`markOpened`) 바뀐다.
- 세력의 소속(국가)은 이 모듈에서 고르지 않는다(새 문서 시트는 인물만 소속을 고름). 세력을 국가 아래 2단으로 묶으려면 위키 문서에서 소속을 정해야 한다.
- 실기기 · 에뮬레이터 확인 전(컴파일만 확인).
