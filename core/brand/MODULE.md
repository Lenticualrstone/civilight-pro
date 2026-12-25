# core:brand — 책 표식 · 앱 아이콘 · 시작 장면

패키지 `app.civilight.pro.core.brand`. 시안: `design/simple-system` 12 앱 아이콘, 15 움직임(스플래시).

## 공개 API

| 이름 | 하는 일 |
| --- | --- |
| `BookMark(modifier)` | 덮인 책 표식(홈 · 정보). 시작 장면이 이 자리로 날아와 앉는 동안에는 자리를 비운다 |
| `BookSplash(onDone, modifier)` | 시작 장면 0.6초. 누르면 바로 끝나고, 동작 줄이기면 그리지 않는다 |
| `AppIcon` · `AppIcons` | 아이콘 아홉의 id · 이름 · 별칭 이름. `DEFAULT_ID = "book"` |
| `AppIconImage(id, modifier)` | 홈 화면에 놓일 아이콘 그대로(실제 자원). 안드로이드 전용 |
| `AppIconSwitch.match / turn` | 별칭과 설정 맞추기 · 바꾸기. 안드로이드 전용 |

## 책 (`Book.kt`, `BookSplash.kt`)

- 그림은 경로 하나와 자세(`BookPose`: 기댐 · 표지 들림 · 빛)로 그린다. 아이콘 자원과 같은 경로이고, 자원은 `tools/gen_book.py`가 만든다(손으로 고치지 않는다).
- 이어지는 차례: 시스템 스플래시(`drawable/splash_book`, 덮인 책) → 기대며 열림 → 빛이 번짐 → 화면의 책 표식 자리(`BookSeat`)로 옮겨 앉음. 표식이 없는 화면이면 그 자리에서 옅어진다.
- 시스템 스플래시는 가운데 지름 2/3만 보인다. 덮인 책은 그 안에 들도록 조금 왼쪽 위로 옮겨 그린다(두 그림이 같은 셈을 쓴다).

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

`AppIconsTest`: 손대지 않은 상태 · 고른 것 유지 · 옛 id 바로잡기 · 바꾸다 멈춘 상태 · 하나도 없는 상태 · 바꾸기 81가지.
