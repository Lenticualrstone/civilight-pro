package app.civilight.pro.feature.home.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import kotlinx.coroutines.delay

/** 방금 가져온 프로젝트. 화면이 메인 홈에서 목록으로 바뀌어도 이어지고, 제 줄을 한 번 짚으면 잊힌다. */
internal object Arrived { var id by mutableStateOf<String?>(null) }

/** 가져온 프로젝트의 자리를 한 번 짚는다. 놓이지 않은 자리(메인 홈에 다 들어가지 않은 타일)는 짚지 않는다. */
@Composable
internal fun Modifier.arriving(projectId: String, corner: Dp, out: Dp = 0.dp): Modifier {
    var times by remember { mutableIntStateOf(0) }
    var placed by remember { mutableStateOf(false) }
    val mine = placed && Arrived.id == projectId
    LaunchedEffect(mine) { if (mine) { times++; Arrived.id = null } }
    return onPlaced { placed = true }.pointed(times, corner, out)
}

/** [times]가 늘 때마다 옅은 바탕색으로 한 번 짚는다. [corner] = 둥글기, [out] = 좌우로 넘치는 폭. */
@Composable
internal fun Modifier.pointed(times: Int, corner: Dp, out: Dp = 0.dp): Modifier {
    val ink = remember { Animatable(0f) }
    val first = remember { times }
    val color = Cv.colors.press
    LaunchedEffect(times) { if (times != first) { ink.snapTo(1f); delay(CvMotion.POINT); ink.animateTo(0f, CvMotion.vanish()) } }
    return drawBehind {
        if (ink.value > 0f) { val x = out.toPx(); drawRoundRect(color, Offset(-x, 0f), Size(size.width + x * 2, size.height), CornerRadius(corner.toPx()), alpha = ink.value) }
    }
}
