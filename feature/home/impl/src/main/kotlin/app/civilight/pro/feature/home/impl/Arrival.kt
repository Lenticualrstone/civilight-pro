package app.civilight.pro.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.DpSize
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.effects.light.landingLight
import kotlinx.coroutines.delay

/** 방금 가져온 프로젝트. 화면이 메인 홈에서 목록으로 바뀌어도 이어지고, 제 줄이 한 번 빛나면 잊힌다. */
internal object Arrived { var id by mutableStateOf<String?>(null) }

/** 가져온 줄이 자리에 앉을 때(목록이 비켜 준 뒤) 테두리가 한 바퀴 빛난다. */
@Composable
internal fun Modifier.arriving(projectId: String, shape: Shape, pad: DpSize = DpSize.Zero): Modifier {
    var lights by remember { mutableIntStateOf(0) }
    val mine = Arrived.id == projectId
    val calm = Cv.reducedMotion
    LaunchedEffect(mine) { if (mine) { if (!calm) delay(360); lights++; Arrived.id = null } }
    return landingLight(lights, shape, pad = pad)
}
