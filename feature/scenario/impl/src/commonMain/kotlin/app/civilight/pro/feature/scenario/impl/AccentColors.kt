package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import app.civilight.pro.core.designsystem.Cv

/*
 * 이 모듈에서 Material 부품이 colorScheme.primary(먹)를 저절로 끌어 쓰는 곳을 강조 역할로 돌린다(시안 10 「나」).
 * - 입력란: 커서 · 초점 테 · 초점 라벨 = 보라(지금 · 나의 동작).
 * 넓은 버튼은 먹 그대로 둔다.
 */

/** 초점이 보라인 입력란 색. */
@Composable
internal fun accentFieldColors(): TextFieldColors {
    val a = Cv.colors.accent
    return OutlinedTextFieldDefaults.colors(
        cursorColor = a,
        focusedBorderColor = a,
        focusedLabelColor = a,
        selectionColors = TextSelectionColors(handleColor = a, backgroundColor = a.copy(alpha = 0.3f)),
    )
}
