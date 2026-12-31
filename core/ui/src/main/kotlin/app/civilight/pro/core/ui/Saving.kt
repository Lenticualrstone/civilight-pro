package app.civilight.pro.core.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.data.SaveError
import app.civilight.pro.core.data.SaveState
import app.civilight.pro.core.designsystem.CvStrip
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.SaveLabel
import app.civilight.pro.core.designsystem.SaveMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 웹에서: 고친 것이 아직 휴대폰에 닿지 않았는지. 닿기 전에는 「저장됨」이라 하지 않는다. 휴대폰에서는 늘 false. */
val LocalInFlight = compositionLocalOf { false }

/** 저장 표시. 「저장 중」은 0.5초 넘게 걸릴 때만 — 빠른 저장마다 글이 깜빡이지 않게. */
@Composable
fun rememberSaveMark(store: ProjectStore): SaveMark {
    val state by store.saveState.collectAsState()
    var mark by remember(store) { mutableStateOf(if (state == SaveState.Failed) SaveMark.Failed else SaveMark.Saved) }
    val away = LocalInFlight.current
    LaunchedEffect(state, away) {
        when {
            state == SaveState.Failed -> mark = SaveMark.Failed
            state == SaveState.Saved && !away -> mark = SaveMark.Saved
            state == SaveState.Saved || mark != SaveMark.Failed -> { delay(500); mark = SaveMark.Saving }
        }
    }
    return mark
}

/** 위 막대의 「저장됨」. [prefix]는 앞에 붙일 글(「1,284자 · 」). 고칠 수 없는 프로젝트에서는 그리지 않는다. */
@Composable
fun SaveSlot(store: ProjectStore, modifier: Modifier = Modifier, prefix: String = "") {
    if (!rememberReadOnly(store)) SaveLabel(rememberSaveMark(store), modifier, prefix)
}

/**
 * 장과 페이지의 위 막대: 저장은 말하지 않는다(실패하면 [SaveStrip]이 알린다).
 * 웹에서만, 고친 것이 휴대폰에 닿지 않은 채 0.5초를 넘기면 「저장 중」 — 거기서는 창을 닫으면 잃을 수 있다.
 */
@Composable
fun FlightSlot(store: ProjectStore) {
    if (LocalInFlight.current && rememberSaveMark(store) == SaveMark.Saving) SaveLabel(SaveMark.Saving)
}

/**
 * 위 막대 바로 아래의 띠: 저장 실패. 모두 다시 저장될 때까지 남고, 「다시 저장」을 누르면 「저장 중」으로 바뀐다. 실패가 없으면 아무것도 없다.
 * 아래의 목록([list])을 주면 읽던 글은 제자리에 있고, 위로 넘기면 가려진 줄이 나온다.
 */
@Composable
fun SaveStrip(store: ProjectStore, modifier: Modifier = Modifier, list: ScrollableState? = null) {
    val state by store.saveState.collectAsState()
    val why by store.saveError.collectAsState()
    val scope = rememberCoroutineScope()
    var again by remember(store) { mutableStateOf(false) }
    val on = state == SaveState.Failed
    val label = when {
        again -> "저장 중"
        why == SaveError.NoSpace -> "저장 공간 부족 · 쓴 글은 화면에 그대로"
        else -> "저장 실패 · 쓴 글은 화면에 그대로"
    }
    // 띠가 자리를 차지하고 있는지. 나타날 때는 높이를 먼저 재고, 자리와 목록을 한 장면에 함께 바꾼다.
    var shown by remember(store) { mutableStateOf(on) }
    val height = remember { intArrayOf(0) }
    val seen by rememberUpdatedState(list)
    LaunchedEffect(on) {
        if (shown == on) return@LaunchedEffect
        if (on && height[0] == 0) withFrameNanos {}
        shown = on
        // 띠가 차지한 만큼 목록을 넘겨, 보던 글이 밀리지 않게 한다.
        seen?.dispatchRawDelta(if (on) height[0].toFloat() else -height[0].toFloat())
    }
    if (!on && !shown) return
    CvStrip(
        Ic.Download, label,
        Modifier.layout { m, c ->
            val box = m.measure(c)
            height[0] = box.height
            layout(box.width, if (shown) box.height else 0) { if (shown) box.place(0, 0) }
        }.then(modifier),
        action = "다시 저장", actionEnabled = !again,
        // 다 해 볼 때까지 「저장 중」. 또 실패하면 버튼을 되돌린다. 금세 끝나도 글이 깜빡이지 않게 조금 더 둔다.
        onAction = { again = true; val done = store.retrySave(); scope.launch { done.join(); delay(400); again = false } },
    )
}

/** 입력 막대가 있던 자리의 띠: 새 버전에서 만든 파일이라 읽기만 된다. 웹에서 편집 중인 것은 껍데기의 막대가 알린다. */
@Composable
fun ReadOnlyStrip(modifier: Modifier = Modifier) {
    val confirm = LocalConfirm.current
    CvStrip(Ic.Lock, "새 버전에서 만든 파일 · 읽기 전용", modifier, action = "자세히") {
        confirm.tell("읽기 전용", "이 앱보다 새 버전에서 만든 파일이라 고치지 않음 · 앱을 업데이트하면 편집 가능")
    }
}
