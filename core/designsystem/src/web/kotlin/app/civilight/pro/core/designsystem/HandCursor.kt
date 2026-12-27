package app.civilight.pro.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.combinedClickable as clickable

/**
 * 누를 수 있는 자리 위에서 손가락 커서. 앱의 `tap`이 부르는 것과 같은 이름 · 같은 인자이고 표시만 [CvIndication]으로 좁혀,
 * tools/sync-app.py가 `Press.kt`에 덧댄 import로 이쪽이 불린다. 누를 수 없을 때는 보통 커서 그대로다.
 */
internal fun Modifier.combinedClickable(
    interactionSource: MutableInteractionSource?,
    indication: CvIndication?,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    hapticFeedbackEnabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = (if (enabled) pointerHoverIcon(PointerIcon.Hand) else this).clickable(
    interactionSource = interactionSource, indication = indication, enabled = enabled, onClickLabel = onClickLabel, role = role,
    onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onDoubleClick = onDoubleClick,
    hapticFeedbackEnabled = hapticFeedbackEnabled, onClick = onClick,
)
