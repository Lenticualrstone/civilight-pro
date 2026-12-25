# core:brand — 책 표식 · 앱 아이콘 · 시작 장면

패키지 `app.civilight.pro.core.brand`. 시안: `design/simple-system` 12 앱 아이콘, 15 움직임(스플래시).

## 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `BookMark(modifier)` | 덮인 책 표식(홈 · 정보). 시작 장면이 이 자리로 날아와 앉는 동안에는 자리를 비운다 |
| `BookSplash(onDone, modifier, home, paper, corner, drop, onLand)` | 시작 장면. 끝까지 한 번 돌고(메인 홈까지 1.3초), 동작 줄이기면 그리지 않는다. `onLand` = 빛방울이 바닥에 닿은 순간 |
| `Modifier.introRise(i)` · `Modifier.introName()` | 시작 장면에서 차례로 올라오는 메인 홈의 묶음 · 책 뒤에서 나오는 앱 이름. 장면이 없으면 아무 일도 없다 |
| `AppIcon` · `AppIcons` | 아이콘 아홉의 id · 이름 · 별칭 이름. `DEFAULT_ID = "book"` |
| `AppIconImage(id, modifier)` | 홈 화면에 놓일 아이콘 그대로(실제 자원). 안드로이드 전용 |
| `AppIconSwitch.match / turn` | 별칭과 설정 맞추기 · 바꾸기. 안드로이드 전용 |

## 책 (`Book.kt`, `BookSplash.kt`)

- 그림은 경로 하나와 자세(`BookPose`: 기댐 · 표지 들림 · 빛)로 그린다. 아이콘 자원과 같은 경로이고, 자원은 `tools/gen_book.py`가 만든다(손으로 고치지 않는다).
- 시간표와 셈은 `Intro.kt`(순수 함수), 그리기는 `BookSplash.kt`. 시스템 스플래시는 빈 바탕만 보인다.
- 메인 홈으로 켤 때: 0 빈 바탕 → 책이 기대며 열리고 빛무리가 번짐 → 0.7초 빛 한 방울이 떨어지고 바탕이 종이 자리로 줄어듦 → 0.82초 책이 이름 옆 표식의 자리(`BookSeat`)로 → 1초 안팎에 방울이 바닥에 닿아 메인 홈의 빛이 되고 묶음이 차례로 올라옴.
- 쓰던 화면으로 켤 때: 책이 열린 뒤 0.2초에 옅어진다. 빛방울은 없다.
- 1.3초까지는 누름을 받지 않는다.

## 앱 아이콘 (`AppIcons.kt`, `AppIconsAndroid.kt`)

| id | 이름 | 별칭 |
| --- | --- | --- |
| `book` | 열리는 책 (기본) | `.Icon_NibFlameMono` |
| `nib-flame-mono` | 한 색 펜촉 불꽃 | `.Icon_NibFlameMonoOld` |
| `nib` | 불꽃 펜촉 | `.Icon_Nib` |
| `nib-flame` | 펜촉 불꽃 | `.Icon_NibFlame` |
| `book-flame` | 책에서 오르는 불 | `.Icon_Book` |
| `flame2` | 두 색 불꽃 | `.Icon_Flame2` |
| `flame-ink` | 검정 배경 한 색 불꽃 | `.Icon_FlameInk` |
| `nib-ink` | 검정 배경 불꽃 펜촉 | `.Icon_NibInk` |
| `book-ink` | 검정 배경 책 불꽃 | `.Icon_BookInk` |

- **별칭의 이름과 기본값은 바꾸지 않는다.** 홈 화면의 바로 가기는 별칭을 가리킨다. 새 책을 새 별칭에 넣고 기본을 옮기면, 업데이트한 사람의 바로 가기가 사라지거나 앱이 두 개로 보인다. 그래서 처음부터 켜져 있던 `.Icon_NibFlameMono`의 그림만 책으로 바꾸고, 옛 그림에 새 별칭을 주었다.
- 옛 설정의 `book`은 「책에서 오르는 불」이었다. 켜진 별칭을 믿으므로(`matchAliases`) 업데이트 뒤 첫 실행에서 `book-flame`으로 바로잡힌다.
- 바꾸기: Android 13부터는 한 번에, 그 전에는 새것을 켠 다음 옛것을 끈다. 하나도 안 켜진 순간을 만들지 않는다.
- 새 아이콘 = 자원(`mipmap-anydpi` · `drawable/…_fg` · `…_mono` · `values/…_bg`) + `AppIcons.All` + `AppIconsAndroid.kt`의 표 + 매니페스트의 별칭(`enabled="false"`).

옛 여덟의 자원은 `tools/gen_brand_icons.py <시안 저장소>/design/features/gen`으로 만든다.

## 시험

`AppIconsTest`: 손대지 않은 상태 · 고른 것 유지 · 옛 id 바로잡기 · 바꾸다 멈춘 상태 · 하나도 없는 상태 · 바꾸기 81가지. `IntroTest`: 시작 장면의 시간표 · 빛방울이 닿는 때 · 묶음의 차례.
