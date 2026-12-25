package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 위 막대의 경로 한 칸. [onClick]이 있으면 그 화면으로 올라간다. 마지막 칸은 지금 화면. */
class Crumb(val label: String, val onClick: (() -> Unit)? = null)

/** 저장 상태. 글은 셋뿐: 「저장됨」 · 「저장 중」 · 「저장 안 됨」. */
enum class SaveMark(val label: String) { Saved("저장됨"), Saving("저장 중"), Failed("저장 안 됨") }

@Composable
fun SaveLabel(state: SaveMark, modifier: Modifier = Modifier, prefix: String = "") {
    val c = Cv.colors
    CvSwap(state, modifier.padding(horizontal = 8.dp).semantics { if (state == SaveMark.Failed) liveRegion = LiveRegionMode.Polite }, Alignment.CenterEnd) {
        Text(prefix + it.label, style = if (it == SaveMark.Failed) Cv.type.caption.copy(fontWeight = Cv.type.strong.fontWeight) else Cv.type.caption, color = if (it == SaveMark.Failed) c.danger else c.sub, maxLines = 1)
    }
}

/**
 * 위 막대: 높이 64, 위아래 8. 상태 표시줄의 자리는 화면 틀이 따로 더한다.
 * 접은 화면은 ≡ 또는 ← 와 [title], 펼친 화면은 경로([crumbs])를 눌러 위로 간다.
 * 오른쪽([actions])은 아이콘 셋까지, 나머지는 「더 보기」 안에.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    crumbs: List<Crumb> = emptyList(),
    onMenu: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onTitle: (() -> Unit)? = null,
    titleLabel: String? = null,
    line: Boolean = true,
    /** 이름을 눌러 여는 메뉴가 열려 있는지: 화살표가 뒤집힌다. */
    titleOpen: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = Cv.colors
    val wide = Cv.frame.wide
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (line) Modifier.drawBehind { val h = 1.dp.toPx(); drawRect(c.line, Offset(0f, size.height - h), Size(size.width, h)) } else Modifier)
            .padding(start = if (wide) 12.dp else 8.dp, end = if (wide) 12.dp else 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (wide) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                // 경로가 두 칸 이상이면 앞 칸이 돌아가는 길이다.
                if (onBack != null && crumbs.size <= 1) IconBtn(Ic.Back, "뒤로", onBack)
                crumbs.forEachIndexed { i, x ->
                    val last = i == crumbs.lastIndex
                    if (i > 0) Text("/", style = Cv.type.plain, color = c.sub)
                    val text = @Composable { Text(x.label, Modifier.padding(horizontal = 8.dp).then(if (last) Modifier.semantics { heading() } else Modifier), style = Cv.type.plain, color = if (last) c.on else c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    if (x.onClick != null && !last) Box(Modifier.heightIn(min = 48.dp).tap(RoundedCornerShape(12.dp), x.onClick), contentAlignment = Alignment.Center) { text() }
                    else Box(Modifier.weight(1f, fill = false).heightIn(min = 48.dp).then(if (last && onTitle != null) Modifier.tap(RoundedCornerShape(12.dp), onTitle, label = titleLabel) else Modifier), contentAlignment = Alignment.Center) { text() }
                }
            }
        } else {
            if (onBack != null) IconBtn(Ic.Back, "뒤로", onBack) else if (onMenu != null) IconBtn(Ic.Menu, "사이드바 열기", onMenu)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (title.isNotEmpty()) Row(
                    Modifier.heightIn(min = 48.dp).then(if (onTitle != null) Modifier.tap(CircleShape, onTitle, label = titleLabel) else Modifier).padding(start = 16.dp, end = if (onTitle != null) 12.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = Cv.type.section, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (onTitle != null) {
                        val turn = animateFloatAsState(if (titleOpen) 180f else 0f, CvMotion.quick<Float>().orSnap(), label = "이름 메뉴")
                        Icon(Ic.Down, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn.value }, tint = c.sub)
                    }
                }
            }
        }
        actions()
    }
}

/** 띠: 계속 알려 줄 것(읽기 전용 · 저장 실패). 화면 안에 자리를 차지한다. */
@Composable
fun CvStrip(icon: ImageVector, text: String, modifier: Modifier = Modifier, action: String? = null, actionEnabled: Boolean = true, onAction: () -> Unit = {}) {
    val c = Cv.colors
    Row(
        modifier.fillMaxWidth().background(c.fill, CardShape).heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowIcon(icon)
        CvSwap(text, Modifier.weight(1f).padding(vertical = 8.dp), Alignment.CenterStart) { Text(it, Modifier.fillMaxWidth(), style = Cv.type.plain, color = c.on) }
        val seen = animateFloatAsState(if (actionEnabled) 1f else 0.4f, CvMotion.vanish(), label = "띠의 버튼")
        if (action != null) Box(Modifier.graphicsLayer { alpha = seen.value }.heightIn(min = 48.dp).tap(RoundedCornerShape(20.dp), onAction, actionEnabled).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(action, style = Cv.type.strong.copy(textDecoration = TextDecoration.Underline), color = c.on, maxLines = 1)
        } else Spacer(Modifier.size(8.dp))
    }
}

// ── 사이드바의 줄 ──

/** 사이드바의 한 줄. 높이 48, 고른 줄은 바닥색 면 + 굵게. [fold]가 있으면 오른쪽 화살표가 따로 눌린다. */
@Composable
fun SideRow(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    count: String? = null,
    indent: Boolean = false,
    fold: Boolean? = null,
    onFold: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    slide: PickSlide? = null,
    slideKey: Any = text,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = Cv.colors
    if (slide != null) DisposableEffect(slide, slideKey) { onDispose { slide.forget(slideKey) } }
    val pick = when {
        slide != null -> Modifier.onPlaced { slide.place(slideKey, it) }
        selected -> Modifier.background(c.pick, RowShape)
        else -> Modifier
    }
    Row(modifier.fillMaxWidth().then(pick), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).tap(RowShape, onClick, onLongClick = onLongClick).semantics { if (selected) this.selected = true }
                .heightIn(min = 48.dp).padding(start = if (indent) 44.dp else 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) RowIcon(icon)
            Text(text, Modifier.weight(1f), style = if (selected) Cv.type.strong else Cv.type.plain, color = c.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) Text(count, style = Cv.type.caption, color = c.sub, maxLines = 1)
            end?.invoke(this)
        }
        if (fold != null) {
            val turn by animateFloatAsState(if (fold) 90f else 0f, CvMotion.quick<Float>().orSnap(), label = "펼침")
            Box(Modifier.size(44.dp, 48.dp).tap(RowShape, onFold).semantics { contentDescription = if (fold) "$text 접기" else "$text 펼치기"; stateDescription = if (fold) "펼쳐짐" else "접힘" }, contentAlignment = Alignment.Center) {
                Icon(Ic.Right, null, Modifier.size(18.dp).rotate(turn), tint = c.sub)
            }
        }
    }
}

/**
 * 고른 표시 하나가 줄 사이를 미끄러져 옮겨 간다(사이드바). 목록이 펼쳐져 고른 줄이 밀릴 때는 그 줄에 붙어 간다.
 * [pickSlide]를 줄들을 담은 칸에 달고, 같은 것을 [SideRow]의 `slide`에 준다.
 */
@Stable
class PickSlide internal constructor() {
    internal var box: LayoutCoordinates? = null
    private val rows = HashMap<Any, LayoutCoordinates>()
    private var key: Any? = null
    internal var target by mutableStateOf<Rect?>(null)
    internal var moves by mutableIntStateOf(0)
    /** 지금 그려진 자리(그리기 단계에서만 씀). */
    internal var shown: Rect? = null

    internal fun place(row: Any, at: LayoutCoordinates) { rows[row] = at; if (row == key) measure() }
    internal fun forget(row: Any) { rows.remove(row) }
    internal fun select(row: Any?) {
        if (row == key) return
        val had = key != null && target != null
        key = row
        if (row == null) return
        measure()
        if (had) moves++
    }

    private fun measure() {
        val b = box?.takeIf { it.isAttached } ?: return
        val at = rows[key]?.takeIf { it.isAttached } ?: return
        val r = b.localBoundingBoxOf(at, clipBounds = false)
        if (target != r) target = r
    }
}

@Composable
fun rememberPickSlide(): PickSlide = remember { PickSlide() }

/** [selected] = 고른 줄의 열쇠([SideRow]의 `slideKey`). null이면 표시가 옅어져 사라진다. */
@Composable
fun Modifier.pickSlide(slide: PickSlide, selected: Any?): Modifier {
    val color = Cv.colors.pick
    return slideMark(slide, selected) { r, a -> drawRoundRect(color, r.topLeft, r.size, CornerRadius(16.dp.toPx()), alpha = a) }
}

/** 고른 칸을 따라 미끄러지는 표시 하나. [mark]가 지금 자리와 짙기로 그린다. */
@Composable
internal fun Modifier.slideMark(slide: PickSlide, selected: Any?, mark: DrawScope.(Rect, Float) -> Unit): Modifier {
    // 앞자리와의 차이만 0으로 줄인다 — 옮겨 가는 동안 줄이 밀려도 어긋나지 않게.
    val gap = remember { Animatable(0f) }
    val from = remember { arrayOfNulls<Rect>(1) }
    val spec = CvMotion.normal<Float>().orSnap()
    SideEffect { slide.select(selected) }
    LaunchedEffect(slide.moves) { if (slide.moves > 0) { from[0] = slide.shown; gap.snapTo(1f); gap.animateTo(0f, spec) } }
    val alpha by animateFloatAsState(if (selected != null) 1f else 0f, CvMotion.appear<Float>().orSnap(), label = "고른 줄")
    return this.onPlaced { slide.box = it }.drawBehind {
        val t = slide.target ?: return@drawBehind
        val f = from[0]
        val g = gap.value
        val r = if (f == null || g == 0f) t else lerp(t, f, g)
        slide.shown = r
        if (alpha > 0f) mark(r, alpha)
    }
}

/** 사이드바 맨 위의 이름(프로젝트 전환). */
@Composable
fun SideTitle(text: String, onClick: () -> Unit, label: String, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().tap(RowShape, onClick, label = label).heightIn(min = 48.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(text, Modifier.weight(1f), style = Cv.type.section, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Icon(Ic.Down, null, Modifier.size(18.dp), tint = Cv.colors.sub)
}

/** 떠 있는 둥근 막대(관계도의 「열기 · 연결 · 더 보기」). */
@Composable
fun FloatBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = Cv.colors
    Row(modifier.floating(CircleShape, c.menu).padding(4.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
fun FloatAction(text: String, icon: ImageVector, onClick: () -> Unit, enabled: Boolean = true) = Row(
    Modifier.heightIn(min = 48.dp).tap(CircleShape, onClick, enabled).padding(start = 16.dp, end = 20.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Icon(icon, null, Modifier.size(iconSize()), tint = Cv.colors.on)
    Text(text, Modifier.widthIn(min = 28.dp), style = Cv.type.item, color = Cv.colors.on, maxLines = 1)
}
