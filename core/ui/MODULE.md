# core:ui

화면 여러 곳이 함께 쓰는 Compose 부품. 기능 모듈은 이 모듈의 공개 함수만 쓴다.

## Chrome.kt
- `LocalAppContainer`, `rememberProjectStore(projectId)`
- `ProjectNavButton(root)`: 위 막대 왼쪽 버튼(≡ / ← / 없음)
- `WidthAware`, `rememberWidthClass()`: 폴더블 너비 구분

## 프로필 · 커버 (Portrait)
모델은 `core:model`의 `Portrait(image, icon, color, shelf)`. 사진이나 아이콘 하나, 그리고 대표색.
`color`는 네 색의 열쇠(`violet` · `slate` · `amber` · `teal`, 옛 여덟 열쇠도 읽는다)나 직접 고른 「#RRGGBB」 → `portraitTone(key, colors)`.

- `PortraitEditorSheet(current, fallbackName, store, use, onDismiss, onSave, defaultIcon, startWithIcon, tone, open)`
  - 시트 하나: 사진 선택 · 아이콘 · 대표색 넷 + 직접 고르기 · 지우기. 「완료」를 눌러야 `onSave`가 온다. `onSave(null)` = 아무것도 고르지 않음.
  - `tone` = 색을 정하지 않았을 때 보이는 색(페이지는 `rememberTones(store).of(page.id)`). `open`으로 여닫으면 닫히는 움직임까지 보인다.
  - 페이지에 저장할 때는 `page.withPortrait(it)` — 색을 새로 고르면 색상 블록에서 정한 대표색이 물러난다.
- `ImageCropDialog(store, recropPath, maxEdge, onDismiss, onSaved, open)`: 이미지 블록의 사진. 고른 사진은 원본의 비율 그대로 저장한다. `recropPath`를 주면 자르기 화면 — 비율을 정하지 않고 틀의 모서리와 변을 끈다(`FreeCrop.kt`, 내부).
- 프로필 · 커버 자르기(`CropScreen.kt` · `CropState.kt`, 내부): 끌기 · 두 손가락 · 두 번 두드림 · 마우스 휠. 끝에서는 고무줄, 놓으면 틀 안으로. 보이는 그대로 저장하고, 동그란 틀이어도 네모로 저장한다.
- `PortraitView(...)`: 그림만. 페이지의 얼굴은 `PageFace`, 프로젝트는 `ProjectFace`. `PortraitIcons`: 아이콘 열쇠 → 그림 · 읽어 주는 이름.
- `rememberProjectImage(store, path)`: 프로젝트 안의 그림(24MB까지 담아 둔다). `rememberImageRatio(store, path)`: 그림을 푸는 동안 같은 높이를 비워 두기 위한 비율.

## 색 고르기 (`ColorPicker.kt` · `ColorChips.kt` · `ColorBars.kt` · `Eyedropper.kt`)
- `ColorPickerSheet(state, onCancel, onDone, title, revertLabel, onRevert, chipGroups, showBaseSwatches, onPhoto, onChange, open)`, 시트 없이 쓰려면 `ColorPicker(...)`. 상태는 `rememberColorPickerState(initial, minValue)`.
- `EyedropperScreen(image, onUse, onCancel, minValue)`: 사진에서 고르기. 사진은 `EyedropperImages`(안드로이드)로 읽는다.
- 색 칸: `ColorSwatchChip` · `SelectableColorChip` · `ColorChipGrid` · `accentRingColor`.

안드로이드에만 있는 것은 `PortraitAndroid.kt`(그림 파일 읽고 쓰기)와 `PhotoDecode.kt`뿐이다.

## 저장 (core:data)
- `ProjectStore.saveImage(bitmap, maxEdge = 1024)`: WEBP(손실, 85) → `media/<sha256>.webp`, 임시 파일 → 교체. 읽기 전용 프로젝트는 거절.
  커버는 `maxEdge = 1200`으로 불러 1200×675를 그대로 둔다.
- `ProjectStore.imageFile(path)`: `media/<안전한 이름>`만 파일로 바꿔 준다.

## 남은 문제
- 쓰지 않게 된 옛 그림(`media/`)을 지우는 정리 기능이 없다. 다시 자르면 옛 파일이 남고 `.cvlt` 내보내기에도 들어간다.
- 안드로이드 10(API 29)에서 Photo Picker 백포트를 쓰려면 `app` 매니페스트에 모듈 선언이 필요하다(없으면 시스템 파일 고르기로 열린다).
- 자르는 도중에 앱이 꺼지면 고른 사진부터 다시 고른다.
