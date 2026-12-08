# core:ui

화면 여러 곳이 함께 쓰는 Compose 부품. 기능 모듈은 이 모듈의 공개 함수만 쓴다.

## Chrome.kt
- `LocalAppContainer`, `rememberProjectStore(projectId)`
- `ProjectNavButton(root)`: 위 막대 왼쪽 버튼(≡ / ← / 없음)
- `WidthAware`, `rememberWidthClass()`: 폴더블 너비 구분

## 표지 · 프로필 그림 (Portrait)
모델은 `core:model`의 `Portrait(image, icon, color)`. 사진 또는 아이콘 + 바탕색, 없으면 이름 첫 글자.

- `PortraitView(portrait, fallbackName, store, modifier, size, shape, selected, border, contentDescription)`
  - 그리는 순서: 사진 → 아이콘(바탕색 위) → 이름 첫 글자(`Avatar`와 같은 모양).
  - 사진은 IO 스레드에서 읽고 LRU 메모리 캐시(24MB, 키 = 프로젝트 id + 경로)에 둔다. 파일 이름이 내용 해시라 키가 바뀌지 않는다.
  - `selected`면 바이올렛 고리(화자 고르기 등 선택에만).
- `PortraitIcons`: 분류 아이콘(`CategoryIcon.All`) + 성 · 숲 · 닻 · 해 · 달 · 불꽃 · 음표 · 열쇠. TalkBack 이름 포함.
- `PortraitPalette`: `PortraitColor.All` 8색. 채도 낮은 옅은 톤(라이트) / 짙은 톤(다크). 먹(ink) = 테마 `inverseSurface`. 띠 색(`Cv.colors.band`)은 쓰지 않는다.
- `PortraitEditorSheet(current, fallbackName, store, use, onDismiss, onSave, defaultIcon)`
  - 전체 화면 대화상자. 「사진 | 아이콘」 + 「지우기 · 기본 모양으로」(확인 대화상자).
  - 사진: Photo Picker(`PickVisualMedia(ImageOnly)`, 저장소 권한 없음) → 자르기 화면 → 「완료」하면 저장하고 닫힌다.
  - 아이콘: 아이콘 격자 + 바탕색 8개 + 미리 보기 → 위 막대 「완료」.
  - `onSave(null)` = 지움.
- `PortraitUse`: `Profile`(원 틀, 512×512) · `Cover`(16:9 틀, 1200×675). `PortraitUse.shape()` = 보일 모양.
- 자르기 화면(`CropScreen.kt`, 내부): 두 손가락 확대 · 끌어 옮기기 · 90° 돌리기 · 기울기 ±15° · 확대 슬라이더 · 「다듬기」(밝기 · 대비) · 「원래대로」.
  - 미리보기와 저장이 같은 `android.graphics.Matrix`를 쓴다(보이는 그대로 저장). 원 틀이어도 네모로 저장하고 보여 줄 때 자른다.
  - TalkBack: 자르기 영역에 확대 · 축소 · 위/아래/왼쪽/오른쪽 옮기기 동작, 슬라이더마다 이름과 값.
  - 넓은 화면(600dp 이상)은 왼쪽 그림 · 오른쪽 조절 두 칸.
- 사진 읽기(`PhotoDecode.kt`, 내부): 크기만 먼저 읽고 `inSampleSize`로 긴 변 ≤ 2048, EXIF 방향 반영. 50MP 사진도 약 12MB.

## 저장 (core:data)
- `ProjectStore.saveImage(bitmap, maxEdge = 1024)`: WEBP(손실, 85) → `media/<sha256>.webp`, 임시 파일 → 교체. 읽기 전용 프로젝트는 거절.
  표지는 `maxEdge = 1200`으로 불러 1200×675를 그대로 둔다.
- `ProjectStore.imageFile(path)`: `media/<안전한 이름>`만 파일로 바꿔 준다.

## 남은 문제
- 쓰지 않게 된 옛 그림(`media/`)을 지우는 정리 기능이 없다. 다시 자르면 옛 파일이 남고 `.cvlt` 내보내기에도 들어간다.
- 안드로이드 10(API 29)에서 Photo Picker 백포트를 쓰려면 `app` 매니페스트에 모듈 선언이 필요하다(없으면 시스템 파일 고르기로 열린다).
- 고른 사진의 자르기 값(확대 · 위치)은 화면이 다시 만들어지면 처음으로 돌아간다(고른 사진은 남는다).
