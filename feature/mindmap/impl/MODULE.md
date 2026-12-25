# feature/mindmap/impl — 관계도 · 메모 관계도

패키지 `app.civilight.pro.feature.mindmap.impl`. 화면 하나를 두 곳에서 쓴다.

| 함수 | 키 | 하는 일 |
| --- | --- | --- |
| `NodesScreen(key)` | `NodesKey(projectId, focusPageId?)` | 프로젝트의 관계도. 페이지 사이의 선 = 위키의 관계 |
| `NoteMapScreen(key)` | `NoteMapKey(mapId)` | 메모 저장소의 관계도 하나. 글 카드 · 메모 카드, 선은 그냥 선 |

시안: `cover · open · mid · dark-Nodes`, `GraphEmpty · GraphMenu · GraphList · GraphSorted · EdgePick · Connect · NodesPeek · AskEdge`, 규격 `graph-Spec`, 움직임 `anim-Rule`(Node · Edge · Pan · Tidy · GList).

## 화면

- 위 막대: 맞추기 · 리스트 · 더 보기. 600부터 저장 표시와 되돌리기. 쓸 수 없는 동안에는 흐려질 뿐 자리를 지킨다.
- 판: 카드는 높이 56 · 반지름 28 · 폭은 글에 맞춰 200까지. 선은 가장자리에서 가장자리까지, 이름은 가운데. 길이 다른 카드에 걸리면 휘어 돌아가고, 이름만 걸리면 이름만 비켜 앉는다.
- 손가락: 빈 곳 끌기 = 이동(던지면 미끄러짐), 두 손가락 = 25–200%, 두 번 누름 = 맞춤, 카드 끌기 = 그 카드(미리 고르지 않아도 됨, 정렬선 · 붙음), 카드 누름 = 고름, 선 누름 = 메뉴, 빈 곳 꾹 누름 = 글 카드.
- 고른 카드의 막대 「열기 · 연결 · 더 보기」: 접은 화면은 왼쪽 아래, 펼친 화면은 카드 곁. 「열기」 = `LocalShell.peek`(장은 `ChapterKey`, 메모는 `NoteKey`로 이동).
- 연결: 「연결」 → 다른 카드를 누르거나 점선을 끌어다 놓음(24 안에서 붙음) → 이름 · 방향 시트.
- 리스트: 관계마다 한 줄. 누르면 그 자리로 간다. 읽어 주기로 관계를 차례로 듣는 길이기도 하다.
- 키보드: 화살표 = 옮겨 다님, 시프트+화살표 = 카드 옮기기, Enter = 열기(글 카드는 편집), Delete = 빼기 확인 창, Esc = 풀기, Ctrl+Z = 되돌리기.
- 읽기 전용이면 열기 · 검색 · 맞추기만.

## 저장

- 형식은 그대로: JSON Canvas 1.0 + 사이드카. 카드의 저장 상자는 168 × 56이고 화면에서는 그 상자의 가운데에 맞춘다(글에 맞춘 폭은 적지 않는다).
- 고치는 길은 `GraphDesk.edit { Board → Board }` 하나. `Board` = 관계도 + 페이지들의 관계. 둘을 늘 함께 바꾼다.
- 「서로」는 같은 이름의 두 방향 선 · 두 페이지의 관계로 적고, 화면에는 화살촉 없는 선 하나로 보인다.
- 위키에서 바뀐 관계는 `Board.synced()`가 선에 맞춘다. 여러 번 불러도 같다.
- 되돌리기는 화면이 사는 동안의 기억이다(50걸음). 그 사이 다른 곳에서 바뀐 것은 건드리지 않는다(`Board.reverted`).
- 보던 자리와 배율: `app.session.mapView(projectId 또는 mapId)`에 판 가운데의 점과 배율.

## 파일

- 셈(순수 함수, 시험 있음): `Geometry`(보기 · 붙음 · 빈자리), `Routes`(선의 길 · 이름표 자리), `Arrange`(자동 정렬), `Board`(고치기 · 관계 맞추기 · 되돌리기), `CardInfo`(카드에 보일 것).
- 지금 모습: `GraphState`(카드 · 선의 자리와 움직임, 고리 하나), `ViewState`(판의 이동 · 배율), `Gestures`(손가락 전부).
- 그리기: `GraphPlate`(판), `LineArt`(선 · 정렬선 · 점선을 한 번에), `CardView`(카드 한 장 · 크기 재기).
- 일: `Graph`(버튼 · 손가락 · 키보드가 부르는 모든 일), `GraphDesk`(저장), `GraphKeep`(저장소 ↔ 판, 보던 자리, 키보드에 가리지 않게).
- 부품: `NodesScreen`(화면), `GraphTop`(위 막대 · 키), `GraphBars`(고른 카드의 막대 · 선 메뉴 · 이름칸), `GraphSheets`(연결 · 추가 · 검색), `GraphList`(리스트와 오가는 움직임).

## 성능

- 자리는 그리기 · 놓기 단계에서만 읽는다. 끌기 · 이동 · 확대로는 화면을 다시 짜지 않는다.
- 보이는 카드만 짜고(둘레 80), 보이는 선만 그린다. 끄는 동안에는 그 카드에 붙은 선과 걸리는 선만 길을 다시 찾는다.
- 카드 200 · 선 300의 셈 시간은 `RoutesTest` · `ArrangeTest`가 잰다. 자동 정렬은 뒤에서 돈다.

## 의존

`core:ui`, `feature:mindmap · wiki · scenario · home:api`. 안드로이드 전용 코드 없음.
