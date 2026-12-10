package app.civilight.pro.core.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.Portrait

/** 그림을 어디에 쓰는지: 모양과 저장 크기가 다르다. */
enum class PortraitUse(val outW: Int, val outH: Int, val maxEdge: Int) {
    /** 인물 · 문서 프로필: 원 틀, 512×512. */
    Profile(512, 512, 1024),
    /** 프로젝트 표지: 16:9 네모 틀, 1200×675. */
    Cover(1200, 675, 1200);

    val aspect: Float get() = outW.toFloat() / outH
}

/** 표지 · 프로필이 화면에 보일 모양. */
fun PortraitUse.shape(): Shape = if (this == PortraitUse.Profile) CircleShape else RoundedCornerShape(12.dp)

/**
 * 표지 · 프로필 고르기(전체 화면 대화상자). 「사진 | 아이콘」 두 갈래와 「지우기」(기본 모양으로).
 * - 사진: 사진 고르기 → 자르기 · 다듬기 → 완료하면 바로 저장하고 닫힌다.
 * - 아이콘: 아이콘 + 바탕색 → 위 막대 「완료」.
 * [onSave]에 null이 오면 지운 것(이름 첫 글자로 돌아감).
 * 안드로이드: 사진 고르기(Photo Picker) + 자르기(android.graphics). 웹: 아직 자르기가 없어 안내만(다음 단계).
 */
@Composable
expect fun PortraitEditorSheet(
    current: Portrait?,
    fallbackName: String,
    store: ProjectStore,
    use: PortraitUse,
    onDismiss: () -> Unit,
    onSave: (Portrait?) -> Unit,
    defaultIcon: String = if (use == PortraitUse.Profile) CategoryIcon.Person else CategoryIcon.Book,
    /** 처음 열 갈래(true = 아이콘). null이면 지금 표지대로. 표지 하위 화면 「아이콘 · 바탕색」 줄이 씀. */
    startWithIcon: Boolean? = null,
)

/**
 * 이미지 블록 그림 고르기 · 자르기. [recropPath]가 있으면 그 그림을 다시 자른다. 완료하면 `media/`에 저장하고 [onSaved].
 * 안드로이드: 사진 고르기 + 자르기. 웹: 아직 안내만(다음 단계).
 */
@Composable
expect fun ImageCropDialog(
    store: ProjectStore,
    outW: Int,
    outH: Int,
    recropPath: String? = null,
    maxEdge: Int = 1600,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
)
