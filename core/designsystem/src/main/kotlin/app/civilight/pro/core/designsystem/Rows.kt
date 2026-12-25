package app.civilight.pro.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 줄 · 고른 면의 둥글기. */
val RowShape = RoundedCornerShape(16.dp)
/** 카드 · 메뉴 · 여러 줄 입력란. */
val CardShape = RoundedCornerShape(24.dp)
/** 사이드바 · 시트 · 확인 창. */
val PanelShape = RoundedCornerShape(28.dp)

/** 본문의 한 단: 가운데에 폭 680까지, 좌우 여백은 창의 크기에 따라 24 · 36 · 48. */
@Composable
fun Modifier.page(max: Dp = Cv.readable): Modifier {
    val g = Cv.gutter
    return fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max + g * 2).fillMaxWidth().padding(horizontal = g)
}

/** 위쪽 옅은 선. 줄과 줄, 속성과 속성을 가른다. [inset]만큼 좌우를 뗀다. */
fun Modifier.lineAbove(color: Color, inset: Dp = 0.dp, width: Dp = 1.dp): Modifier = drawBehind {
    val i = inset.toPx()
    val h = width.toPx().coerceAtLeast(1f)
    drawRect(color, Offset(i, 0f), Size((size.width - i * 2).coerceAtLeast(0f), h))
}

/** [index]번째 줄 위에 선을 그을지. 첫 줄과 고른 줄의 위아래에는 긋지 않는다. */
fun rowLine(index: Int, selected: Int = -1): Boolean = index > 0 && index != selected && index - 1 != selected

/** 묶음 제목. 위에 짙은 선 하나로 앞 묶음과 가른다([line] = false면 선 없음: 메인 홈 · 맨 위). */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, line: Boolean = true, action: (@Composable RowScope.() -> Unit)? = null) {
    val c = Cv.colors
    Row(
        modifier.fillMaxWidth().then(if (line) Modifier.lineAbove(c.edge).padding(top = 8.dp) else Modifier).heightIn(min = if (action != null) 48.dp else 32.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = Cv.type.section, color = c.on)
        action?.invoke(this)
    }
}

/** 묶음 제목 오른쪽 끝의 아이콘 버튼. 그림이 칸의 끝에 맞는다. */
@Composable
fun SectionIcon(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) =
    IconBtn(icon, label, onClick, Modifier.bleed(0.dp, 14.dp), tint = Cv.colors.sub, size = 20.dp, enabled = enabled)

/**
 * 목록의 줄 하나. 홈 · 위키 · 메모 · 설정 · 검색이 모두 이 부품이다.
 * 글과 아이콘은 칸의 끝에 맞고, 고르거나 누른 면만 좌우 12 밖으로 나간다.
 * [line] = 이 줄 위의 선([rowLine]). 높이: 한 줄 56(설정 · 사이드바 밖의 짧은 목록 48), 두 줄 64.
 * [clickLabel] = 누르면 하는 일(읽어 주기). 여는 것이 아닐 때만 적는다. [marks] · [descMarks] = 검색에서 맞은 글자의 자리.
 * [titleModifier] = 이름 글에만(화면 사이로 이어지는 이름). [name] = 이름 글을 손수 그릴 때(장 번호의 교대). 글자 모양은 같게.
 */
@Composable
fun CvRow(
    title: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
    desc: String? = null,
    trail: String? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
    selected: Boolean = false,
    line: Boolean = false,
    minHeight: Dp = if (desc != null) 64.dp else 56.dp,
    onLongClick: (() -> Unit)? = null,
    longLabel: String? = null,
    enabled: Boolean = true,
    color: Color = Cv.colors.on,
    role: Role? = Role.Button,
    maxLines: Int = 1,
    bleed: Boolean = true,
    clickLabel: String? = null,
    marks: List<IntRange> = emptyList(),
    descMarks: List<IntRange> = emptyList(),
    titleModifier: Modifier = Modifier,
    source: MutableInteractionSource = remember { MutableInteractionSource() },
    name: (@Composable () -> Unit)? = null,
) {
    val c = Cv.colors
    val t = Cv.type
    Row(
        modifier.then(if (bleed) Modifier.bleed(12.dp) else Modifier).fillMaxWidth()
            .then(if (line) Modifier.lineAbove(c.line, 12.dp) else Modifier)
            .then(if (selected) Modifier.background(c.sel, RowShape) else Modifier)
            .then(if (onClick != null) Modifier.tap(RowShape, onClick, enabled, role, clickLabel, onLongClick = onLongClick, longLabel = longLabel, source = source) else Modifier)
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .alpha(if (enabled) 1f else 0.38f)
            .heightIn(min = minHeight).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            if (name != null) name() else MarkedText(title, marks, if (selected) t.strong else t.item, color, maxLines, titleModifier)
            if (!desc.isNullOrEmpty()) MarkedText(desc, descMarks, t.caption, c.sub, 1, Modifier)
        }
        if (!trail.isNullOrEmpty()) Text(trail, Modifier.widthIn(max = 160.dp), style = t.caption, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        end?.invoke(this)
    }
}

/** 맞은 글자([marks])에 바탕을 깐 글. 새로 맞은 것은 글의 앞에서부터 번지고, 이어 친 글자는 그대로 늘어난다. */
@Composable
private fun MarkedText(text: String, marks: List<IntRange>, style: TextStyle, color: Color, maxLines: Int, modifier: Modifier) {
    if (marks.isEmpty()) { Text(text, modifier, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis); return }
    val ink = Cv.colors.tone(0).container
    val still = Cv.reducedMotion
    val grow = remember(text, marks.first().first) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(grow) { grow.animateTo(1f, tween(300, 80)) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val l = layout?.takeIf { it.layoutInput.text.text == text } ?: return@drawBehind
            // 말줄임표 뒤로 넘어간 글자에는 칠하지 않는다.
            val end = l.getLineEnd(l.lineCount - 1, visibleEnd = true)
            for (m in marks) {
                if (m.first >= end) break
                val path = l.getPathForRange(m.first, minOf(m.last + 1, end))
                val box = path.getBounds()
                clipRect(box.left, box.top, box.left + box.width * grow.value, box.bottom) { drawPath(path, ink) }
            }
        },
    )
}

/** 줄 앞의 아이콘(20, 보조색). */
@Composable
fun RowIcon(icon: ImageVector, tint: Color = Cv.colors.sub) = Icon(icon, null, Modifier.size(iconSize()), tint = tint)

/** 줄 끝의 글자 버튼(휴지통의 「복원」). 글의 끝이 칸의 끝에 맞는다. */
@Composable
fun RowAction(text: String, onClick: () -> Unit, enabled: Boolean = true, description: String? = null) =
    QuietButton(text, onClick, edge = EdgeAlign.End, strong = true, enabled = enabled, description = description)

/** 줄 끝의 아이콘 버튼(즐겨찾기 별 · 더 보기). */
@Composable
fun RowIconAction(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Cv.colors.sub, modifier: Modifier = Modifier) =
    IconBtn(icon, label, onClick, modifier.bleed(0.dp, 14.dp), tint = tint, size = 20.dp)

/** 옅은 면 카드(설정의 묶음 · 콜아웃 · 이어 쓰기). 안의 줄은 `CvRow(bleed = false)`로. */
@Composable
fun FillCard(modifier: Modifier = Modifier, shape: Shape = CardShape, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(shape).background(Cv.colors.fill), content = content)

/** 이름에서 얼굴에 적을 첫 글자. 묶인 글자(이모지 등)를 반으로 가르지 않는다. */
fun initialOf(name: String): String {
    val s = name.trim()
    if (s.isEmpty()) return ""
    val pair = s.length > 1 && s[0].isHighSurrogate() && s[1].isLowSurrogate()
    return s.substring(0, if (pair) 2 else 1).uppercase()
}

/**
 * 얼굴: 사진([photo]), 없으면 이름 첫 글자, 이름도 없으면 사람 아이콘.
 * [ring] = 지금 화자(테두리 2, 틈 2). 테두리는 얼굴 밖에 그려 자리를 차지하지 않는다.
 * 이름을 옆에 함께 적으므로 읽어 주기에서는 뺀다.
 */
@Composable
fun Face(name: String, tone: CvTone, modifier: Modifier = Modifier, size: Dp = 36.dp, ring: Boolean = false, shape: Shape = CircleShape, photo: (@Composable () -> Unit)? = null) {
    val c = Cv.colors
    val r by animateFloatAsState(if (ring) 1f else 0f, CvMotion.quick<Float>().orSnap(), label = "지금 화자")
    Box(
        modifier.size(size).drawBehind {
            if (r > 0f) drawCircle(c.accent, this.size.minDimension / 2 + 3.dp.toPx(), alpha = r, style = Stroke(2.dp.toPx()))
        }.clip(shape).background(if (name.isBlank()) c.fill else tone.container).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val initial = initialOf(name)
        if (photo != null) photo()
        else if (initial.isEmpty()) Icon(Ic.User, null, Modifier.size(size * 0.55f), tint = c.sub)
        // 얼굴의 크기는 그대로이므로 글자도 기기 글자 크기를 따르지 않는다.
        else Text(initial, style = Cv.type.strong.copy(fontSize = with(LocalDensity.current) { (size * 0.4f).toSp() }, lineHeight = with(LocalDensity.current) { (size * 0.55f).toSp() }, letterSpacing = 0.sp), color = c.on, maxLines = 1)
    }
}

/** 프로젝트의 표지: 둥근 네모(폭의 3분의 1)와 첫 글자. */
@Composable
fun ProjectMark(name: String, tone: CvTone, modifier: Modifier = Modifier, size: Dp = 36.dp, photo: (@Composable () -> Unit)? = null) =
    Face(name.ifBlank { "이" }, tone, modifier, size, shape = RoundedCornerShape(size / 3), photo = photo)

/** 알림이 이 요소를 가리지 않고 그 위에 뜬다. 화면 아래쪽에 놓이는 것(빈 화면의 글 · 입력 막대)에 붙인다. */
@Composable
fun Modifier.noticeAbove(): Modifier {
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing.union(WindowInsets.ime)
    var room by remember { mutableStateOf(0.dp) }
    NoticeRoom(room)
    return onGloballyPositioned { at ->
        val all = at.findRootCoordinates().size.height
        val up = all - at.positionInRoot().y - safe.getBottom(density)
        // 화면의 반보다 높이 올라가면 아래쪽에 놓인 것이 아니다.
        room = if (up > 0f && up < all / 2f) with(density) { up.toDp() } else 0.dp
    }
}

/**
 * 빈 화면: 무엇이 없는지 한 줄, 무엇을 할 수 있는지 한 줄, 그 일을 하는 버튼.
 * 접은 화면에서는 손이 닿는 아래쪽에, 펼친 화면에서는 위쪽에 놓는다.
 */
@Composable
fun ColumnScope.CvEmpty(title: String, desc: String, modifier: Modifier = Modifier, fill: Boolean = true, actions: (@Composable ColumnScope.() -> Unit)? = null) {
    val wide = Cv.frame.wide
    Column(modifier.then(if (fill && !wide) Modifier.weight(1f) else Modifier).fillMaxWidth(), verticalArrangement = if (wide) Arrangement.Top else Arrangement.Bottom) {
        Text(title, (if (fill && !wide) Modifier.noticeAbove() else Modifier).semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
        Spacer(Modifier.size(8.dp))
        Text(desc, style = Cv.type.input, color = Cv.colors.sub)
        if (actions != null) {
            Spacer(Modifier.size(20.dp))
            Column(if (wide) Modifier.widthIn(max = 320.dp) else Modifier, verticalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
        if (!wide) Spacer(Modifier.size(24.dp))
    }
}

/** 이름 – 값 한 줄(속성). 이름의 폭은 글자의 4.8배, 줄의 높이 40 이상. */
@Composable
fun PropRow(name: String, modifier: Modifier = Modifier, line: Boolean = false, onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null, value: @Composable RowScope.() -> Unit) {
    val c = Cv.colors
    val label = with(LocalDensity.current) { (15.sp * 4.8f).toDp() }
    Row(
        modifier.bleed(12.dp).fillMaxWidth().then(if (line) Modifier.lineAbove(c.line, 12.dp) else Modifier)
            .then(if (onClick != null) Modifier.tap(RowShape, onClick, onLongClick = onLongClick) else Modifier)
            .heightIn(min = if (onClick != null) 48.dp else 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(name, Modifier.widthIn(min = label, max = label), style = Cv.type.plain, color = c.sub)
        Row(Modifier.weight(1f), content = value)
    }
}

