package app.civilight.pro.core.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** 그림을 어디에 쓰는지: 틀의 모양과 저장 크기가 다르다. */
enum class PortraitUse(val outW: Int, val outH: Int, val maxEdge: Int) {
    /** 페이지의 얼굴: 동그란 틀, 512×512. */
    Profile(512, 512, 1024),
    /** 프로젝트 커버: 16:9 틀, 1200×675. 목록에는 가운데 네모가 보인다. */
    Cover(1200, 675, 1200);

    val aspect: Float get() = outW.toFloat() / outH
}

/** 화면에 보일 모양. */
fun PortraitUse.shape(): Shape = if (this == PortraitUse.Profile) CircleShape else RoundedCornerShape(12.dp)
