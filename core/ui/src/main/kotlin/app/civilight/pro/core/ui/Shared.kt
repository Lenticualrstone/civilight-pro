package app.civilight.pro.core.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion

/** 화면 사이에 남는 것(얼굴 · 이름)을 잇는 자리. 껍데기가 넣는다. 사이드 보기 · 목록 옆 칸에서는 null. */
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * 목록의 얼굴과 이름이 자리를 옮겨 페이지의 제목이 된다. 두 화면에서 같은 [key]를 단다(예: `"face-$pageId"`, `"name-$pageId"`).
 * 한 화면에 같은 [key]를 둘 두지 않는다. 동작 줄이기에서는 아무 일도 없다.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.shared(key: Any): Modifier {
    val scope = LocalShared.current ?: return this
    if (Cv.reducedMotion || LocalInPane.current) return this
    val visibility = LocalNavAnimatedContentScope.current
    return with(scope) {
        this@shared.sharedBounds(rememberSharedContentState(key), visibility, boundsTransform = { _, _ -> CvMotion.normal<Rect>() }, resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds)
    }
}
