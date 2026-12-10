package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ClipEntry

/**
 * 뒤로(안드로이드 뒤로 제스처 · 웹 Esc 키). 위에 있는(나중에 그려진) 켜진 것 하나만 불린다.
 * 기능 모듈은 `androidx.activity.compose.BackHandler` 대신 이것을 쓴다.
 */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/**
 * 사진 고르기. 돌려준 함수를 부르면 고르는 창이 뜨고, 고른 사진의 바이트(JPEG · PNG · WEBP 등)가 [onPicked]로 온다(안 고르면 null).
 * 안드로이드: 시스템 사진 선택기(저장소 권한 없음). 웹: 파일 고르기(이미지만).
 */
@Composable
expect fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): () -> Unit

/** 그림 바이트 → 화면 그림. 긴 변이 [maxEdge]를 넘으면 줄인다. 안드로이드는 EXIF 방향도 반영. 못 읽으면 null. 메인 스레드에서 부르지 않는다. */
expect fun decodePhoto(bytes: ByteArray, maxEdge: Int = 2048): ImageBitmap?

/** 글쇠판(IME)이 보이는지. */
@Composable
expect fun imeVisible(): Boolean

/** 글쇠판이 열리거나 닫히며 가는 목표 높이(px). 안드로이드: imeAnimationTarget. 웹: 지금 높이. */
@Composable
expect fun imeTargetBottom(): Int

/** 클립보드에 넣을 글 한 조각. [label]은 안드로이드 클립 설명(화면에 보이지 않음). */
expect fun plainTextClip(label: String, text: String): ClipEntry
