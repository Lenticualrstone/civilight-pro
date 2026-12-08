package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage

/** 이름 없는 화자. */
internal const val NoName = "이름 없음"

/** 표준 감속(링 한 번 퍼짐). 시안 6번 보드의 dec 곡선. */
internal val StandardDecelerate: Easing = CubicBezierEasing(0f, 0f, 0f, 1f)

/** 시안 모션 값 중 CvMotion에 없는 것(초 → 밀리초). */
internal object EditorMotion {
    /** 왼쪽 버튼이 가운데로 작아짐(시트 시간 0.2초). */
    const val ButtonScale = 200
    /** 입력란 너비 변화(크기 변화 0.24초). */
    const val Size = 240
    /** 너비가 버튼보다 늦게 시작(0.06초). */
    const val Lag = 60
    /** 내용 교체(0.2초). */
    const val Swap = 200
}

/** 동작 줄이기면 바로 바뀌는 tween. */
internal fun <T> cvTween(reduced: Boolean, duration: Int, delay: Int = 0, easing: Easing = CvMotion.Standard): FiniteAnimationSpec<T> =
    if (reduced) snap() else tween(duration, delay, easing)

/** 점선 테두리(지침 블록 · 지침 입력란). 모양으로 종류를 나눈다. */
internal fun Modifier.dashedBorder(width: Dp, color: Color, radius: Dp, dash: Dp = 6.dp, gap: Dp = 4.dp): Modifier = drawBehind {
    val w = width.toPx()
    val r = radius.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx()))),
    )
}

/** 스낵바: 반대 색 띠를 쓰지 않도록 일반 면 + 머리카락 선, 동작은 바이올렛. */
@Composable
internal fun CvSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier, padNavigationBar: Boolean = false) {
    SnackbarHost(state, modifier.then(if (padNavigationBar) Modifier.navigationBarsPadding() else Modifier)) { data ->
        val shape = MaterialTheme.shapes.small
        Snackbar(
            data,
            modifier = Modifier.padding(12.dp).border(BorderStroke(1.dp, Cv.colors.hairline), shape),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = shape,
        )
    }
}

/** 인물 문서만(보관 제외). */
internal fun List<WikiPage>.characters(): List<WikiPage> = filter { it.kind == Category.Character && !it.archived }

/**
 * 받침에 따라 조사를 붙인다: `"하늬".josa("으로", "로")` → 「하늬로」.
 * 「로」는 ㄹ 받침이어도 「로」.
 */
internal fun String.josa(withFinal: String, withoutFinal: String): String {
    val c = trim().lastOrNull() ?: return this + withoutFinal
    if (c !in '가'..'힣') return this + withoutFinal
    val jong = (c - '가') % 28
    val useFinal = jong != 0 && !(withoutFinal == "로" && jong == 8)
    return this + if (useFinal) withFinal else withoutFinal
}

/** 조사만: `"1장".particle("을", "를")` → 「을」. */
internal fun String.particle(withFinal: String, withoutFinal: String): String = josa(withFinal, withoutFinal).removePrefix(this)

internal fun BlockType.label(): String = when (this) {
    BlockType.Dialogue -> "대사"
    BlockType.Direction -> "지침"
    BlockType.Scene -> "장면"
}
