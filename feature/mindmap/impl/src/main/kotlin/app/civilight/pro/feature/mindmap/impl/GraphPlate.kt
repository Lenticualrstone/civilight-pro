package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.PanelShape
import app.civilight.pro.core.ui.Tones

/**
 * 관계도 판. 아래부터 선, 카드. 화면에 보이는 카드만 짠다.
 * 카드는 하나하나 진짜 부품이라 읽어 주기가 차례로 읽고, 손가락은 판이 한꺼번에 맡는다([graphTouches]).
 */
@Composable
internal fun GraphPlate(
    state: GraphState, sizer: CardSizer, store: ProjectStore, tones: Tones, touches: Touches,
    picked: String?, writing: String?, draft: Draft?, describe: String, deeds: (CardInfo) -> List<CardDeed>, focus: FocusRequester,
    onKey: (KeyEvent) -> Boolean, modifier: Modifier = Modifier,
) {
    val c = Cv.colors
    val ink = remember(c) { LineInk(c.edge, c.accent, c.on, c.side) }
    val brush = remember { LineBrush() }
    val key by rememberUpdatedState(onKey)
    val view = state.view
    val seen by remember(state) { derivedStateOf { if (!view.ready) emptyList() else { val s = view.seen(80f); state.order.filter { it.held || it.now().overlaps(s, 0f) } } } }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val ring = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    Box(
        modifier.clip(PanelShape).background(c.side).onSizeChanged { view.resize(it.width.toFloat(), it.height.toFloat()) }
            .then(if (ring) Modifier.border(2.dp, c.accent, PanelShape) else Modifier)
            .focusRequester(focus).onPreviewKeyEvent { key(it) }.focusable(interactionSource = source)
            .semantics { contentDescription = describe; isTraversalGroup = true }
            .pointerInput(state, touches) { graphTouches(state, touches) }
            .pointerInput(state) { graphWheel(view) },
    ) {
        Box(Modifier.fillMaxSize().drawBehind { drawLines(state, ink, brush) })
        Box(Modifier.graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = view.zoom; scaleY = view.zoom; translationX = view.x; translationY = view.y }) {
            for (n in state.fading) key(n) { CardView(n, false, sizer, store, tones, {}, { emptyList() }, null) }
            for (n in seen) key(n) {
                CardView(n, n.id == picked, sizer, store, tones, touches::tapCard, deeds, draft.takeIf { n.id == writing })
            }
        }
    }
}
