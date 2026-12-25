package app.civilight.pro.feature.settings.impl

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.designsystem.Crumb
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalCvGutter
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.Spinner
import app.civilight.pro.core.designsystem.orSnap
import app.civilight.pro.core.designsystem.page
import app.civilight.pro.core.designsystem.rowLine
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalDetailPane
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalLinkDoor
import app.civilight.pro.core.ui.LocalPaperBottom
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.PageBar
import app.civilight.pro.core.ui.rememberExporter
import app.civilight.pro.core.ui.trashOf
import app.civilight.pro.feature.home.api.TrashKey

/** 설정의 속 화면. [title] = 위 막대의 이름. 밝기와 테마는 한 화면이라 [Look] 하나로 그린다. */
internal enum class Place(val title: String) {
    Bright("테마"), Font("글꼴"), Theme("테마"), Icon("앱 아이콘"), Terms("용어"), Web("웹 연결"), Trash("휴지통"), About("정보"), License("오픈소스 라이선스");

    /** 같은 화면은 같은 이름(옮겨 가도 다시 그리지 않는다). */
    val face: String get() = if (this == Bright) Theme.name else name
    val up: Place? get() = if (this == License) About else null
}

/**
 * 설정의 뿌리. 좁으면 목록과 속 화면이 번갈아 나오고, 넓으면(840 이상) 목록 옆에 속 화면이 놓인다.
 * 무엇을 보고 있는지는 [at] 하나뿐이고 속 화면은 늘 같은 자리에서 그린다 — 접고 펴도 보던 것 · 열어 둔 시트가 남는다.
 * [start] = 다른 화면에서 바로 온 곳(그러면 뒤로 가기는 온 곳으로).
 */
@Composable
internal fun Settings(start: Place? = null) {
    val nav = LocalNavigator.current
    val wide = LocalShell.current.wide
    var name by rememberSaveable { mutableStateOf(start?.name) }
    val chosen = name?.let { n -> Place.entries.firstOrNull { it.name == n } }
    // 휴지통은 제 위 막대를 가진 화면이라 좁을 때는 그 화면으로 간다. 넓을 때 옆 칸에 열어 둔 채 접으면 보던 것이 이어지게 옮겨 준다.
    val at = chosen.takeIf { wide || it != Place.Trash }
    fun go(p: Place?) { name = p?.name }
    LaunchedEffect(chosen == Place.Trash && !wide) { if (chosen == Place.Trash && !wide) { go(null); nav.go(TrashKey(null)) } }
    val shown = at ?: if (wide) Place.Bright else null
    val steps = if (wide) at?.up != null else at != null && at != start
    fun back() { if (steps) go(at?.up) else nav.back() }
    CvBack(steps) { back() }

    Column(Modifier.fillMaxSize()) {
        CvSwap(if (wide) null else at, key = { it?.face }) { p ->
            val crumbs = if (wide && shown?.up != null) listOf(Crumb(shown.up!!.title) { go(shown.up) }, Crumb(shown.title)) else emptyList()
            PageBar(p?.title.orEmpty(), root = p == null, crumbs = crumbs, onBack = { back() })
        }
        val items = rememberItems(wide) { go(it) }
        val line = Cv.colors.line
        val listScroll = rememberScrollState()
        Row(Modifier.weight(1f)) {
            // 글자를 키운 기기에서는 목록도 조금 넓게.
            if (wide) CompositionLocalProvider(LocalCvGutter provides 32.dp) {
                Page(listScroll, Modifier.width((300 * LocalDensity.current.fontScale.coerceIn(1f, 1.2f)).dp), 12.dp) { SideList(items, shown) }
            }
            CompositionLocalProvider(LocalCvGutter provides if (wide) 32.dp else null, LocalInPane provides wide) {
                Box(Modifier.weight(1f).fillMaxHeight().then(if (wide) Modifier.drawBehind { drawRect(line, size = Size(1.dp.toPx(), size.height)) } else Modifier)) {
                    val holder = rememberSaveableStateHolder()
                    // 다른 화면으로 갈 때와 같은 움직임: 앞의 것이 다 빠진 뒤 새것.
                    val enter = fadeIn(tween<Float>(CvMotion.IN, 80, LinearEasing).orSnap())
                    val exit = fadeOut(tween<Float>(90, easing = LinearEasing).orSnap())
                    AnimatedContent(shown, Modifier.fillMaxSize(), { ContentTransform(enter, exit, sizeTransform = null) }, contentKey = { it?.face }, label = "설정의 속") { p ->
                        when (p) {
                            null -> Page(listScroll, top = 8.dp) { CardList(items) }
                            // 저 혼자 넘기는 목록이라 [Page]에 넣지 않는다.
                            Place.Trash -> holder.SaveableStateProvider(p.face) { LocalDetailPane.current?.invoke(TrashKey(null)) }
                            else -> holder.SaveableStateProvider(p.face) { Page(rememberScrollState(), top = 16.dp) { Content(p) { go(it) } } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Content(p: Place, go: (Place) -> Unit) = when (p) {
    Place.Bright, Place.Theme -> ThemeContent()
    Place.Font -> FontContent()
    Place.Icon -> AppIconContent()
    Place.Terms -> TermsContent()
    Place.Web -> LocalLinkDoor.current?.Settings() ?: Unit
    Place.About -> AboutContent { go(Place.License) }
    Place.License -> LicenseContent()
    Place.Trash -> Unit
}

/** 넘기는 한 단. 아래 여백은 제스처 막대와 떠 있는 웹 연결 막대를 비켜 준다. */
@Composable
private fun Page(scroll: ScrollState, modifier: Modifier = Modifier, top: Dp, content: @Composable () -> Unit) =
    Column(modifier.fillMaxHeight().verticalScroll(scroll).page().padding(top = top, bottom = 48.dp + LocalPaperBottom.current)) { content() }

// ── 목록 ──

/** 목록의 한 줄. [place]가 없으면 누르는 즉시 하는 일이다. */
private class Item(val label: String, val icon: ImageVector, val value: String?, val place: Place?, val busy: Boolean = false, val onClick: () -> Unit)

/** 설정의 줄 아홉, 세 묶음. */
@Composable
private fun rememberItems(wide: Boolean, go: (Place) -> Unit): List<List<Item>> {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val copy = LocalAppCopy.current
    val door = LocalLinkDoor.current
    val settings by app.settings.settings.collectAsState()
    val themes by app.themes.themes.collectAsState()
    val trash by app.projects.trash.collectAsState()
    val exporter = rememberExporter(app)
    val turnsIcon = rememberAppIconTurn() != null
    fun item(p: Place, label: String, icon: ImageVector, value: String?) = Item(label, icon, value, p) { go(p) }
    return listOf(
        listOfNotNull(
            item(Place.Bright, "밝기", Ic.Theme, brightName(settings.darkMode)),
            item(Place.Font, "글꼴", Ic.Text, fontName(settings.scriptFont)),
            item(Place.Theme, "테마", Ic.Drop, (themes.firstOrNull { it.id == settings.themeId } ?: app.themes.default).nameKo),
            if (turnsIcon) item(Place.Icon, "앱 아이콘", Ic.Home, AppIcons.byId(settings.appIcon).label) else null,
            item(Place.Terms, "용어", Ic.Lines, copy.terminologyName),
        ),
        listOfNotNull(
            door?.let { item(Place.Web, it.title, Ic.Globe, it.label ?: "연결 안 됨") },
            Item("모두 내보내기", Ic.Download, null, null, exporter.busy) { exporter.all() },
            // 숨긴 프로젝트의 것은 이 휴지통에 보이지 않으므로 세지 않는다.
            Item("휴지통", Ic.Trash, trashOf(trash, settings.hiddenProjects).size.takeIf { it > 0 }?.toString(), Place.Trash) { if (wide) go(Place.Trash) else nav.go(TrashKey(null)) },
        ),
        listOf(item(Place.About, "정보", Ic.Book, rememberAppVersion().substringBefore('-'))),
    ).let { if (wide) listOf(it.flatten()) else it }
}

internal fun brightName(mode: DarkMode) = when (mode) { DarkMode.System -> "기기 설정"; DarkMode.Light -> "밝게"; DarkMode.Dark -> "어둡게" }

@Composable
private fun Title() = Text("설정", Modifier.semantics { heading() }, style = Cv.type.title, color = Cv.colors.on)

@Composable
private fun CardList(items: List<List<Item>>) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Title()
    for (group in items) FillCard {
        Column(Modifier.padding(4.dp)) {
            group.forEachIndexed { i, x ->
                CvRow(x.label, onClick = x.onClick, lead = { RowIcon(x.icon) }, trail = x.value, line = i > 0, bleed = false, end = if (x.busy) ({ Spinner() }) else null)
            }
        }
    }
}

/** 넓은 화면의 목록. 값은 옆 칸에 보이므로 적지 않는다. */
@Composable
private fun SideList(items: List<List<Item>>, shown: Place?) = Column {
    val rows = items.flatten()
    // 라이선스는 정보 안에 있다.
    val now = rows.indexOfFirst { it.place != null && it.place == (shown?.up ?: shown) }
    Title()
    Spacer(Modifier.height(12.dp))
    rows.forEachIndexed { i, x ->
        CvRow(x.label, onClick = x.onClick, lead = { RowIcon(x.icon) }, selected = i == now, line = rowLine(i, now), end = if (x.busy) ({ Spinner() }) else null)
    }
}
