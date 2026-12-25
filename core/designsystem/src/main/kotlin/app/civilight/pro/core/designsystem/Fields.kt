package app.civilight.pro.core.designsystem

import androidx.compose.material3.Icon
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 입력란(시안 2쪽). 테두리 1, 쓰는 중이면 2와 강조색, 오류면 빨강 + 아래에 이유.
 * 다섯 줄까지 늘어나고 그 뒤로는 안에서 스크롤한다. [name]은 읽어 주기에 쓰는 이름.
 * [bare]면 테두리도 여백도 없다(제목 · 본문을 그 자리에서 고칠 때).
 */
@Composable
fun CvField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    name: String,
    modifier: Modifier = Modifier,
    placeholder: String = name,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 5,
    minHeight: Dp = 48.dp,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    error: String? = null,
    bare: Boolean = false,
    style: TextStyle = Cv.type.input,
    lead: (@Composable () -> Unit)? = null,
    trail: (@Composable () -> Unit)? = null,
    options: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    transform: VisualTransformation = VisualTransformation.None,
    source: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val c = Cv.colors
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (error != null) c.danger else if (focused) c.accent else c.edge, tween(CvMotion.OUT), label = "입력란 테두리")
    val shape = if (singleLine) CircleShape else CardShape
    Column(modifier.alpha(if (enabled) 1f else 0.38f)) {
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().semantics { contentDescription = name; if (error != null) error(error) },
            enabled = enabled, readOnly = readOnly, textStyle = style.copy(color = if (bare) style.color.takeOrElse { c.on } else c.on), keyboardOptions = options, keyboardActions = actions,
            singleLine = singleLine, maxLines = maxLines, visualTransformation = transform, interactionSource = source, cursorBrush = SolidColor(c.accent),
        ) { inner ->
            Row(
                if (bare) Modifier else Modifier.heightIn(min = minHeight).background(c.bg, shape).border(if (focused || error != null) 2.dp else 1.dp, edge, shape)
                    .padding(start = if (lead != null) 16.dp else 20.dp, end = if (trail != null) 0.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                lead?.invoke()
                Box(Modifier.weight(1f).then(if (bare) Modifier else Modifier.padding(vertical = 10.dp)), contentAlignment = Alignment.CenterStart) {
                    if (value.text.isEmpty()) Text(placeholder, Modifier.clearAndSetSemantics {}, style = style, color = c.sub, maxLines = if (singleLine || !bare) 1 else 2, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                trail?.invoke()
            }
        }
        if (error != null) Text(error, Modifier.padding(start = 20.dp, top = 4.dp), style = Cv.type.caption, color = c.danger)
    }
}

/** 글만 다루는 입력란. 커서 자리는 부품이 기억한다. */
@Composable
fun CvField(
    value: String, onChange: (String) -> Unit, name: String, modifier: Modifier = Modifier, placeholder: String = name, singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5, minHeight: Dp = 48.dp, enabled: Boolean = true, error: String? = null, bare: Boolean = false, style: TextStyle = Cv.type.input,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, options: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default,
) {
    var held by remember { mutableStateOf(TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    val shown = if (held.text == value) held else TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    CvField(
        shown, { held = it; if (it.text != value) onChange(it.text) }, name, modifier, placeholder, singleLine, maxLines, minHeight, enabled, false, error, bare, style, lead, trail, options, actions,
    )
}

/** 고르는 칸: 입력란과 같은 모양, 오른쪽에 화살표. 누르면 메뉴나 시트를 연다. [value]가 null이면 [placeholder]를 옅게. */
@Composable
fun PickField(value: String?, placeholder: String, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Cv.colors
    Row(
        modifier.alpha(if (enabled) 1f else 0.38f).fillMaxWidth().heightIn(min = 48.dp).border(1.dp, c.edge, CircleShape)
            .tap(CircleShape, onClick, enabled, Role.DropdownList).semantics { contentDescription = name; stateDescription = value ?: placeholder }
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(value ?: placeholder, Modifier.weight(1f), style = Cv.type.input, color = if (value != null) c.on else c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Ic.Down, null, Modifier.size(18.dp), tint = c.sub)
    }
}

/** 이름표가 위에 있는 입력란(새 페이지 · 이름 변경). */
@Composable
fun LabeledField(label: String, modifier: Modifier = Modifier, field: @Composable () -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, Modifier.clearAndSetSemantics {}, style = Cv.type.strong, color = Cv.colors.on)
    field()
}

/** 검색 입력란. 글이 있으면 오른쪽에 지우기. */
@Composable
fun CvSearch(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, height: Dp = 48.dp, onSearch: (() -> Unit)? = null) = CvField(
    value, onChange, placeholder, modifier, minHeight = height,
    lead = { RowIcon(Ic.Search, Cv.colors.on) },
    trail = { Box(Modifier.size(48.dp)) { if (value.isNotEmpty()) IconBtn(Ic.Close, "검색어 지우기", { onChange("") }, tint = Cv.colors.sub, size = 18.dp) } },
    options = KeyboardOptions(imeAction = ImeAction.Search), actions = KeyboardActions(onSearch = { onSearch?.invoke() }),
)

/** 칩: 여럿 가운데 하나. 고름은 색만 바뀌고 폭 · 자리는 그대로. */
@Composable
fun CvChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, lead: (@Composable () -> Unit)? = null) {
    val c = Cv.colors
    val bg by animateColorAsState(if (selected) c.on else c.fill, tween(CvMotion.OUT), label = "칩 바탕")
    val fg by animateColorAsState(if (selected) c.inv else c.on, tween(CvMotion.OUT), label = "칩 글")
    Row(
        modifier.alpha(if (enabled) 1f else 0.38f).heightIn(min = 48.dp).background(bg, CircleShape).tap(CircleShape, onClick, enabled, Role.RadioButton, onInk = selected)
            .semantics { this.selected = selected }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        lead?.invoke()
        Text(text, style = Cv.type.item, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 칩의 줄. 넘치면 가로로 스크롤하고, 화면 끝까지 흐른다. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, bleed: Dp = Cv.gutter, content: @Composable RowScope.() -> Unit) = Row(
    modifier.bleed(bleed).horizontalScroll(rememberScrollState()).padding(horizontal = bleed).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

/** 스위치의 모양. 누르는 자리는 줄 전체이므로 [SwitchRow]로 쓴다. */
@Composable
fun CvSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val c = Cv.colors
    val x by animateDpAsState(if (on) 18.dp else 0.dp, CvMotion.quick<Dp>().orSnap(), label = "스위치")
    val bg by animateColorAsState(if (on) c.on else c.bg, tween(CvMotion.OUT), label = "스위치 바탕")
    val line by animateColorAsState(if (on) c.on else c.edge, tween(CvMotion.OUT), label = "스위치 테두리")
    val knob by animateColorAsState(if (on) c.inv else c.edge, tween(CvMotion.OUT), label = "스위치 손잡이")
    Box(modifier.size(44.dp, 26.dp).background(bg, CircleShape).border(2.dp, line, CircleShape).padding(5.dp)) {
        Box(Modifier.offset(x = x).size(16.dp).background(knob, CircleShape))
    }
}

/** 켜고 끄는 줄. 바로 저장되며, 되묻는 일에는 쓰지 않는다. */
@Composable
fun SwitchRow(title: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, desc: String? = null, lead: (@Composable () -> Unit)? = null, enabled: Boolean = true, line: Boolean = false, bleed: Boolean = true) = CvRow(
    title, modifier.semantics { role = Role.Switch; stateDescription = if (on) "켜짐" else "꺼짐" }, { onChange(!on) }, lead, desc, end = { CvSwitch(on) }, enabled = enabled, line = line, role = Role.Switch, bleed = bleed,
)

/** 모드(대사 · 지침 · 장면): 고른 것은 굵게, 밑줄이 옮겨 간다. 칸의 폭은 굵은 글의 폭으로 고정. */
@Composable
fun CvModes(items: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Cv.colors
    Row(modifier.bleed(10.dp, 0.dp).selectableGroup()) {
        items.forEachIndexed { i, m ->
            val on = i == selected
            val a by animateDpAsState(if (on) 2.dp else 0.dp, CvMotion.quick<Dp>().orSnap(), label = "밑줄")
            Box(
                Modifier.heightIn(min = 48.dp).tap(RoundedCornerShape(12.dp), { onSelect(i) }, role = Role.Tab).semantics { this.selected = on }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(m, Modifier.alpha(0f).clearAndSetSemantics {}, style = Cv.type.strong.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                Text(
                    m,
                    Modifier.drawBehind {
                        val h = a.toPx()
                        if (h > 0f) drawRoundRect(c.on, Offset(0f, size.height + 3.dp.toPx()), Size(size.width, h), CornerRadius(h / 2))
                    },
                    style = if (on) Cv.type.strong.copy(fontWeight = FontWeight.Bold) else Cv.type.plain, color = if (on) c.on else c.sub, maxLines = 1,
                )
            }
        }
    }
}
