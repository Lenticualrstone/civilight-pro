package app.civilight.pro.feature.wiki.impl

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv

/*
 * 이 모듈에서 Material 부품이 colorScheme.primary(먹)를 저절로 끌어 쓰는 곳을 강조 역할로 돌린다(시안 10 「나」).
 * - 입력란: 커서 · 초점 테 · 초점 라벨 = 보라(지금 · 나의 동작).
 * - 고른 칩: 라일락 글자 · 테 + 라일락 옅은 면.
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

/** 고르면 라일락 옅은 면 + 라일락 글자 · 아이콘. */
@Composable
internal fun subtleChipColors(): SelectableChipColors {
    val c = Cv.colors
    return FilterChipDefaults.filterChipColors(
        selectedContainerColor = c.subtleContainer,
        selectedLabelColor = c.subtle,
        selectedLeadingIconColor = c.subtle,
        selectedTrailingIconColor = c.subtle,
    )
}

/** 고른 칩은 라일락 1dp 테, 안 고른 칩은 기본 테. */
@Composable
internal fun subtleChipBorder(selected: Boolean): BorderStroke =
    FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        selectedBorderColor = Cv.colors.subtle,
        selectedBorderWidth = 1.dp,
    )

/**
 * 다른 문서로 가는 낱말 링크(나무위키식): 평소엔 남보라 글자 + 밑줄만, 누르거나 초점이 있는 동안에만 낱말 뒤에 옅은 남보라 면.
 * 행 전체를 누르게 두되 회색 물결 대신 이 표시를 쓴다: `clickable(interactionSource = src, indication = null)` + `Modifier.linkTint(active)`.
 */
@Composable
internal fun linkActive(src: MutableInteractionSource): Boolean {
    val pressed by src.collectIsPressedAsState()
    val focused by src.collectIsFocusedAsState()
    return pressed || focused
}

@Composable
internal fun Modifier.linkTint(active: Boolean): Modifier =
    background(if (active) Cv.colors.linkContainer else Color.Transparent, RoundedCornerShape(3.dp)).padding(horizontal = 2.dp)
