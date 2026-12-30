package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.CvTone
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.portraitContent

/** 말하는 사람의 겉모습: 이름, 색, 얼굴 그림. 화자가 없으면 [known]이 false(사람 아이콘). */
internal class Speaker(val name: String, val known: Boolean, val tone: CvTone, val photo: (@Composable () -> Unit)?)

/** 화자 id → 겉모습. 대사 블록과 입력 막대, 화자 메뉴가 함께 쓴다. */
@Stable
internal class Cast(private val links: Links, private val store: ProjectStore, private val tones: Tones) {
    /** 열어 볼 페이지가 있는 화자인지(지운 인물의 대사에는 없다). */
    fun has(id: String): Boolean = links.page(id) != null
    fun name(id: String?): String = links.page(id)?.title?.ifBlank { null } ?: "이름 없음"

    @Composable
    fun of(id: String?, size: Dp = 36.dp): Speaker {
        val p = links.page(id)
        val tone = tones.of(p?.id)
        return Speaker(name(id), p != null && p.title.isNotBlank(), tone, portraitContent(p?.portrait, store, tone, size))
    }
}

@Composable
internal fun SpeakerFace(s: Speaker, size: Dp = 36.dp, modifier: Modifier = Modifier) = Face(if (s.known) s.name else "", s.tone, modifier, size, photo = s.photo)
