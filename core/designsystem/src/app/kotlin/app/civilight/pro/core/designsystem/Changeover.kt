package app.civilight.pro.core.designsystem

import androidx.compose.runtime.Composable

/** 화면 전체의 모양(테마 · 밝기 · 글꼴)이 바뀌는 자리. 한 번에 바로 바뀐다. */
@Composable
fun <T> CvChangeover(target: T, content: @Composable (T) -> Unit) = content(target)
