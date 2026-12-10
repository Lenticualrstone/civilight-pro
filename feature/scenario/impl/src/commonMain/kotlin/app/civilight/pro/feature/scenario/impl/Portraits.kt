package app.civilight.pro.feature.scenario.impl

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PortraitView
import app.civilight.pro.core.ui.accentRingColor

/**
 * 화자 프로필을 찾는 데 쓰는 저장소와 문서 목록(편집기가 한 번 깔아 둔다).
 * [showAccent] = 프로젝트 설정 「인물 대표색 보이기」(처음 꺼짐).
 */
@Stable
internal class SpeakerPortraits(val store: ProjectStore, val byId: Map<String, WikiPage>, val showAccent: Boolean = false)

internal val LocalSpeakerPortraits = compositionLocalOf<SpeakerPortraits?> { null }

/**
 * 화자 아바타: 인물 문서의 프로필(사진 · 아이콘), 없으면 이름 첫 글자.
 * [selected]면 바이올렛 고리(화자 고르기).
 *
 * 「인물 대표색 보이기」가 켜져 있고 그 인물에 대표색이 있으면(시안 19 8-2부, 규칙 예외) 머리카락 테 대신 대표색 2dp 테
 * (종이와 대비가 낮으면 회색 테). 이때 [selected]의 보라 고리는 테 바깥 2dp 틈 뒤에 둔다(지금 · 나의 동작 역할 그대로).
 * 꺼져 있거나 대표색이 없으면 지금과 똑같다.
 */
@Composable
internal fun SpeakerAvatar(speakerId: String?, name: String?, size: Dp, selected: Boolean = false) {
    val sp = LocalSpeakerPortraits.current
    val page = if (name == null) null else speakerId?.let { sp?.byId?.get(it) }
    val portrait = page?.portrait
    val accent = if (sp?.showAccent == true) page?.shownAccent else null
    if (accent == null) {
        PortraitView(portrait, name ?: "", sp?.store, size = size, selected = selected)
        return
    }
    val ring = accentRingColor(accent)
    val violet = Cv.colors.accent
    val outer = if (selected) Modifier.drawBehind {
        drawCircle(violet, radius = this.size.minDimension / 2 + 3.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
    } else Modifier
    PortraitView(
        portrait, name ?: "", sp?.store,
        modifier = outer.border(2.dp, ring, CircleShape),
        size = size, border = false,
    )
}
