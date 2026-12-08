package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.PortraitView

/** 화자 프로필을 찾는 데 쓰는 저장소와 문서 목록(편집기가 한 번 깔아 둔다). */
@Stable
internal class SpeakerPortraits(val store: ProjectStore, val byId: Map<String, WikiPage>)

internal val LocalSpeakerPortraits = compositionLocalOf<SpeakerPortraits?> { null }

/**
 * 화자 아바타: 인물 문서의 프로필(사진 · 아이콘), 없으면 이름 첫 글자.
 * [selected]면 바이올렛 고리(화자 고르기).
 */
@Composable
internal fun SpeakerAvatar(speakerId: String?, name: String?, size: Dp, selected: Boolean = false) {
    val sp = LocalSpeakerPortraits.current
    val portrait = if (name == null) null else speakerId?.let { sp?.byId?.get(it)?.portrait }
    PortraitView(portrait, name ?: "", sp?.store, size = size, selected = selected)
}
