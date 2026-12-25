package app.civilight.pro.core.brand

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.civilight.pro.core.designsystem.Cv

/**
 * 「열리는 책」. 앱 아이콘 · 이름 옆 표식 · 시작 장면이 같은 그림이다.
 * 좌표는 적응형 아이콘의 108 캔버스. 같은 경로가 `res/drawable/ic_book_open_*.xml`에도 있다(tools/gen_book.py).
 */
private object BookShape {
    const val FRONT = "M42.5 23H67A6.5 6.5 0 0 1 73.5 29.5V53.5A6 6 0 0 1 68.5 59.4L45 63.2A4.7 4.7 0 0 0 40.5 68H33.5V32A9 9 0 0 1 42.5 23Z"
    const val BACK = "M33.5 67H40.5A7.5 7.5 0 0 0 48 74.5H69.25A4.3 4.3 0 0 1 69.25 83.1H46A12.5 12.5 0 0 1 33.5 70.6Z"
    /** 두 표지 뒤에 깔린다. 가장자리는 표지가 잘라 낸다. */
    const val PAGE = "M39 62L70.3 56V76H39Z"

    val front: Path by lazy { PathParser().parsePathString(FRONT).toPath() }
    val back: Path by lazy { PathParser().parsePathString(BACK).toPath() }
    val page: Path by lazy { PathParser().parsePathString(PAGE).toPath() }

    // 네 색을 OKLab에서 매끈하게 이은 띠의 마디(사이를 곧게 섞으면 탁해진다).
    private val Light = listOf(0xFF35ADE0, 0xFF4E97E8, 0xFF6477F0, 0xFF7A5FF0, 0xFF9B5BE2, 0xFFC45ECA, 0xFFE564B0, 0xFFF47793, 0xFFFB8F6D, 0xFFFF9F45)
    private val Dark = listOf(0xFF6CCBF2, 0xFF7CB9F7, 0xFF8E9EFB, 0xFFA08BFA, 0xFFBB85EF, 0xFFDC86DE, 0xFFF48CCB, 0xFFFD9CB3, 0xFFFFB096, 0xFFFFBE7D)
    val glow = Light.band()
    val glowDark = Dark.band()

    private fun List<Long>.band() = Brush.horizontalGradient(map { Color(it) }, startX = 40f, endX = 72f)
}

/** 표지의 먹. 밝은 바탕 · 어두운 바탕. */
internal fun bookInk(dark: Boolean) = if (dark) Color(0xFFF4F4F5) else Color(0xFF1F1F22)

/**
 * 책의 한 순간. 다 0이면 덮인 책, 다 1이면 아이콘의 모습.
 * [lean] = 세워 둔 책이 기대는 정도, [lift] = 표지가 들린 정도, [glow] = 책등에서 책장으로 번진 빛, [alpha] = 짙기.
 */
internal class BookPose(val lean: Float = 1f, val lift: Float = 1f, val glow: Float = 1f, val alpha: Float = 1f) {
    fun fade(by: Float) = if (by >= 1f) this else BookPose(lean, lift, glow, alpha * by)
}

private val Open = BookPose()

/** 108 캔버스 좌표에 책을 그린다. */
internal fun DrawScope.drawBook(dark: Boolean, ink: Color = bookInk(dark), pose: BookPose = Open) {
    val up = 1f - pose.lean
    withTransform({
        translate(0f, -8f * up)
        rotate(14f * up, Offset(47f, 86f))
        translate(0.3f, 0.5f)
        rotate(-11f, Offset(54f, 54f))
        scale(0.96f, 0.96f, Offset(54f, 54f))
    }) {
        if (pose.glow > 0.002f) withTransform({ scale(pose.glow, 1f, Offset(39f, 68f)) }) {
            drawPath(BookShape.page, if (dark) BookShape.glowDark else BookShape.glow, alpha = pose.alpha)
        }
        drawPath(BookShape.back, ink, alpha = pose.alpha)
        withTransform({ scale(1f, 1.1f - 0.1f * pose.lift, Offset(33.5f, 23f)) }) { drawPath(BookShape.front, ink, alpha = pose.alpha) }
    }
}

/** 이름 옆의 책 표식(바탕 없음). 크기는 부르는 쪽이 정하고, 밝기를 따라 먹과 빛이 바뀐다. 장식이라 읽을 이름은 없다. */
@Composable
fun BookMark(modifier: Modifier = Modifier) {
    val dark = Cv.colors.dark
    DisposableEffect(Unit) { onDispose { BookSeat.place = null } }
    Canvas(modifier.onGloballyPositioned { BookSeat.place = it.boundsInRoot() }) {
        // 시작 장면의 책이 와서 앉기 전에는 비워 둔다.
        if (BookSeat.at < SEATED) return@Canvas
        val unit = size.minDimension / 72f
        withTransform({
            translate((size.width - size.minDimension) / 2f, (size.height - size.minDimension) / 2f)
            scale(unit, unit, Offset.Zero)
            translate(-18f, -18f)
        }) { drawBook(dark) }
    }
}
