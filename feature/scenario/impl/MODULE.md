# feature/scenario/impl — 원고

패키지 `app.civilight.pro.feature.scenario.impl`. 프로젝트 안 목적지 「원고」의 화면 둘.
모든 변경은 `ProjectStore`를 거쳐 바로 화면에 보이고 뒤에서 저장된다. 쓰던 글과 보던 자리는 `app.session`(SessionStore)에 남긴다. 파일을 직접 만지지 않는다.

## 공개 화면 (`Screens.kt`, 이름 · 인자 고정)

| 함수 | 키 | 하는 일 |
| --- | --- | --- |
| `ManuscriptScreen(key)` | `ManuscriptKey(projectId)` | 장 목록 · 순서 변경 |
| `ChapterScreen(key)` | `ChapterKey(projectId, chapterId, focusBlockId?)` | 한 장을 쓰는 화면 |

## 파일

| 파일 | 맡은 것 |
| --- | --- |
| `Lines.kt` · `Voices.kt` | 셈만(그림 · 저장소 모름): 줄의 얼굴과 빈칸, 끄는 동안의 차례, 글자 수, 링크 조각, 화자의 차례와 얼굴 셋, 기본 화자 |
| `ComposerState.kt` | 입력 막대가 든 것: 쓰던 글 · 모드 · 화자 · 편집 중인 블록 · 끼울 자리, 쓰던 글로 남기고 되살리기 |
| `Writer.kt` | 보내기 · 편집 저장 · 전환 · 옮기기(되돌리기 알림까지) |
| `Follow.kt` | 목록의 자리 지키기(키보드 · 입력란 높이 · 처음 놓을 자리) |
| `ChapterScreen.kt` | 원고 화면의 틀, 위 막대와 메뉴 |
| `BlockList.kt` · `BlockItem.kt` · `BlockText.kt` | 블록 목록 · 세 종류의 그림 · 글 속 링크 |
| `Composer.kt` | 입력 막대, 옮기기 막대 |
| `Pickers.kt` · `Cast.kt` | 장 메뉴 · 화자 메뉴와 시트 · 페이지 고르기 · 이름 변경, 화자의 겉모습 |
| `ManuscriptScreen.kt` | 장 목록, 순서 변경(화면 · 시트) |

## 지키는 것

- **글을 잃지 않는다.** 글자마다 쓰던 글을 남긴다(편집 중이면 옆에 둔 새 글도 `<장 id>+new`에). 편집하다 뒤로 가기 · 다른 블록 편집 · 화면 떠남이면 고친 글로 저장하고 알림에 「되돌리기」. 앱이 뒤로 갈 때는 저장만 하고 편집은 이어진다(「취소」가 처음 글로 돌린다). 비워서 끝내면 원래 글. 저장하지 못하면 편집을 끝내지 않는다.
- **쓰기는 다 읽은 뒤에.** `store.blocksLoaded(장)`가 true가 된 뒤에만 화면을 연다. 빈 원고 파일이어도 true이므로 쓰기가 막히지 않는다.
- **목록은 입력란의 글을 읽지 않는다.** 글자마다 목록이 다시 그려지지 않게, `pen.input`은 입력 막대만 읽는다.
- **자리.** 맨 아래를 보고 있을 때만 새 블록과 키보드를 따라간다. 높이가 바뀌는 바로 그 측정에서 자리를 정한다(`Modifier.follow`) — 한 박자 늦게 따라가지 않는다. 목록은 위에서 아래로(정방향) 쌓고, 접은 화면만 아래에 붙인다.
- **이웃을 흔들지 않는다.** 끄는 동안에는 얼굴을 넣고 빼지 않는다(`arranged`). 표시(「여기에 추가」 · 「여기로」)와 고른 면은 자리를 차지하지 않는다. 화자의 차례는 처음 나온 차례 — 저장된 `Chapter.speakers`의 차례는 쓸 때마다 바뀌므로 쓰지 않는다.
- **종류를 바꿔도 화자는 남는다.** 지침 · 장면이 된 블록도 `speaker`를 든 채로 있다. 화자를 셀 때는 종류를 함께 본다.
- 글 속 문법은 페이지 링크(`[[page:id]]`, 옛 `[[제목]]`)뿐. `**` 같은 기호는 글 그대로 보인다.

## 의존
`core:ui`(→ `core:data` · `core:designsystem` · `core:navigation` · `core:effects`), `feature:scenario:api`, `feature:home:api`(`SearchKey`), `feature:wiki:api`(`PageKey`: 사이드 보기). 안드로이드 전용 코드는 없다.
