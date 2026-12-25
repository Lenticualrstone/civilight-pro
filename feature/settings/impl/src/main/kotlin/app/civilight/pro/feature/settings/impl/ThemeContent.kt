package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ThemeFile
import app.civilight.pro.core.data.WebEditLockedException
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvChip
import app.civilight.pro.core.designsystem.CvMenu
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.MenuItem
import app.civilight.pro.core.designsystem.PairButtons
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowIconAction
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.iconSize
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.LightColor
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.plugin.ThemeParser
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.rememberDocPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 밝기 · 테마 · 테마 가져오기 · 배경 빛. 고르는 즉시 앱 전체가 바뀐다. */
@Composable
internal fun ThemeContent() {
    val app = LocalAppContainer.current
    val notice = LocalNotice.current
    val confirm = LocalConfirm.current
    val settings by app.settings.settings.collectAsState()
    val themes by app.themes.themes.collectAsState()
    val now = themes.firstOrNull { it.id == settings.themeId } ?: app.themes.default
    var asked by remember { mutableStateOf<ThemeFile?>(null) }

    fun add(file: ThemeFile) = app.scope.launch {
        try {
            app.settings.setTheme(app.themes.add(file).id)
            notice.show("「${file.tokens.nameKo}」 테마 적용됨")
        } catch (e: CancellationException) { throw e } catch (e: Exception) { notice.show(whyNot(e)) }
    }
    val picker = rememberDocPicker { doc, _ ->
        app.scope.launch {
            try {
                val file = app.themes.read(doc.uri)
                if (dimTexts(file.tokens).isEmpty()) add(file) else asked = file
            } catch (e: CancellationException) { throw e } catch (e: Exception) { notice.show(whyNot(e)) }
        }
    }
    fun remove(t: ThemeTokens) = confirm.ask("「${t.nameKo}」 테마 삭제", if (t.id == now.id) "「${app.themes.default.nameKo}」 테마로 변경 · 복원 불가" else "복원 불가", "삭제", danger = true) {
        app.scope.launch {
            try {
                app.themes.remove(t.id)
                if (app.settings.settings.value.themeId == t.id) app.settings.setTheme(app.themes.default.id)
                notice.show("「${t.nameKo}」 테마 삭제됨")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { notice.show(whyNot(e, "삭제하지 못함 · 다시 시도")) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Chips("밝기", DarkMode.entries, settings.darkMode, ::brightName, app.settings::setDarkMode, line = false)
        Column(Modifier.selectableGroup()) {
            Section("테마")
            themes.forEachIndexed { i, t ->
                ChoiceRow(
                    t.nameKo, if (t.isDefault && t.builtin) "기본" else t.description.takeIf { it.isNotBlank() }, t.id == now.id, i > 0, lead = { Dots(dots(t)) },
                    more = if (t.builtin) null else ({ RemoveMenu(t.nameKo) { remove(t) } }),
                ) { app.settings.setTheme(t.id) }
            }
        }
        QuietButton("테마 가져오기", { if (!picker.open()) notice.show("파일 앱을 열 수 없음") }, icon = Ic.Download, edge = EdgeAlign.Start)
        Chips("배경 빛", LightColor.entries, settings.light, ::lightName, app.settings::setLight)
    }

    // 닫히는 동안에도 글이 남아 있게.
    var last by remember { mutableStateOf<ThemeFile?>(null) }
    if (asked != null) last = asked
    val file = last
    CvSheet(asked != null, { asked = null }, "「${file?.tokens?.nameKo.orEmpty()}」 테마") {
        if (file != null) DimSheet(file.tokens, { asked = null }) { asked = null; add(file) }
    }
}

private fun lightName(l: LightColor) = when (l) { LightColor.Book -> "책의 색"; LightColor.Spectrum -> "일곱 색"; LightColor.Off -> "끄기" }

private fun whyNot(e: Exception, other: String = "파일을 읽지 못함 · 다른 파일 선택") = when (e) {
    is WebEditLockedException -> "웹에서 편집 중 · 연결을 끊은 뒤 가능"
    else -> e.message?.takeIf { e is ThemeParser.InvalidTheme }?.let { "$it · 다른 파일 선택" } ?: other
}

/** 하나를 고르는 칩 셋. 같은 폭이고, 글이 커서 셋이 나란히 못 서면 위아래로 놓는다. 화면의 첫 묶음은 [line] 없이(위 막대의 선과 겹친다). */
@Composable
private fun <T> Chips(title: String, all: List<T>, now: T, name: (T) -> String, pick: (T) -> Unit, line: Boolean = true) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Section(title, line = line)
    EvenRow(Modifier.selectableGroup()) { for (x in all) CvChip(name(x), x == now, { pick(x) }) }
}

/** 테마의 색 셋. */
@Composable
private fun Dots(colors: List<Color>) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val edge = Cv.colors.edge
    for (c in colors) Box(Modifier.size(iconSize()).background(c, CircleShape).border(1.dp, edge, CircleShape))
}

@Composable
private fun RemoveMenu(name: String, onRemove: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    RowIconAction(Ic.More, "「$name」 더 보기", { open = true })
    CvMenu(open, { open = false }, listOf(MenuItem("삭제", Ic.Trash, danger = true, onClick = onRemove)))
}

/** 불러온 테마의 흐린 글자. 알리기만 하고 막지는 않는다. */
@Composable
private fun ColumnScope.DimSheet(t: ThemeTokens, onCancel: () -> Unit, onApply: () -> Unit) {
    val list = remember(t) { dimTexts(t) }
    val c = Cv.colors
    Text("흐리게 보일 수 있는 글자 ${list.size}곳", style = Cv.type.note, color = c.sub)
    Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
        for (d in list) Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(48.dp).background(d.paper, Swatch).border(1.dp, c.edge, Swatch), contentAlignment = Alignment.Center) { Icon(Ic.Lines, null, Modifier.size(22.dp), tint = d.ink) }
            Column(Modifier.weight(1f)) {
                Text(d.name, style = Cv.type.item, color = c.on)
                Text("대비 ${d.shown} · 권장 4.5", style = Cv.type.caption, color = c.sub)
            }
        }
    }
    PairButtons({ m -> SecondaryButton("취소", onCancel, m) }, { m -> PrimaryButton("그대로 적용", onApply, m) })
}

private val Swatch = RoundedCornerShape(16.dp)
