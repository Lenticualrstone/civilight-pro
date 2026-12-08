package app.civilight.pro

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import app.civilight.pro.core.brand.InkDropSplash
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.designsystem.isDark
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalProjectChrome
import app.civilight.pro.core.ui.ProjectChrome
import app.civilight.pro.core.ui.WidthClass
import app.civilight.pro.core.ui.rememberWidthClass
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.impl.ArchiveScreen
import app.civilight.pro.feature.home.impl.CategoryScreen
import app.civilight.pro.feature.home.impl.LibraryScreen
import app.civilight.pro.feature.home.impl.OverviewScreen
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.impl.NodesScreen
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.scenario.impl.ChapterScreen
import app.civilight.pro.feature.scenario.impl.ManuscriptScreen
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.impl.AppIconScreen
import app.civilight.pro.feature.settings.impl.SettingsScreen
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import app.civilight.pro.feature.wiki.impl.PageScreen
import app.civilight.pro.feature.wiki.impl.WikiScreen
import kotlinx.coroutines.launch

/** 쌓인 화면. 맨 아래는 늘 서재. */
private class StackNavigator(private val stack: MutableList<NavKey>) : Navigator {
    override val current: NavKey get() = stack.last()
    override fun go(key: NavKey) { if (stack.last() != key) stack.add(key) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun replace(key: NavKey) { if (stack.size > 1) stack[stack.lastIndex] = key else stack.add(key) }
    override fun switchTo(key: ProjectKey) {
        // 같은 프로젝트의 화면을 비우고 목적지 하나만 남긴다.
        while (stack.size > 1 && (stack.last() as? ProjectKey)?.projectId == key.projectId) stack.removeAt(stack.lastIndex)
        stack.add(key)
    }
    override fun toLibrary() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun CivilightRoot(container: AppContainer, playIntro: Boolean, pendingOpen: Uri?, onOpenHandled: () -> Unit) {
    val settings by container.settings.settings.collectAsState()
    val themes by container.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { container.themes.byId(settings.themeId) }
    val dark = isDark(settings.darkMode)

    CivilightTheme(tokens, dark) {
        CompositionLocalProvider(LocalAppContainer provides container) {
            var introDone by rememberSaveable { mutableStateOf(!playIntro) }
            val stack = remember { mutableStateListOf<NavKey>(LibraryKey) }
            val navigator = remember { StackNavigator(stack) }

            // 밖에서 연 .cvlt 파일 → 가져와서 개요로.
            val ctx = LocalContext.current
            LaunchedEffect(pendingOpen) {
                val uri = pendingOpen ?: return@LaunchedEffect
                runCatching { container.projects.importCvlt(uri) }
                    .onSuccess { navigator.toLibrary(); navigator.go(OverviewKey(it.id)) }
                    .onFailure { Toast.makeText(ctx, it.message ?: "파일을 열 수 없습니다", Toast.LENGTH_LONG).show() }
                onOpenHandled()
            }

            CompositionLocalProvider(LocalNavigator provides navigator) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    if (introDone) AppShell(stack, navigator)
                    else InkDropSplash(settings.appIcon, onFinished = { introDone = true }, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** 프로젝트 안이면 사이드 패널을 두르고, 서재 · 설정이면 화면만. */
@Composable
private fun AppShell(stack: List<NavKey>, navigator: Navigator) {
    val top = stack.last()
    val projectKey = top as? ProjectKey
    val width = rememberWidthClass()
    val permanent = width == WidthClass.Expanded
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val chrome = remember(permanent, drawer) { ProjectChrome(permanent) { scope.launch { drawer.open() } } }
    val content: @Composable () -> Unit = {
        CompositionLocalProvider(LocalProjectChrome provides (if (projectKey != null) chrome else null)) {
            Screens(stack, navigator)
            // NavDisplay보다 뒤에 등록해야 뒤로 가기가 패널 닫기를 먼저 한다.
            BackHandler(enabled = !permanent && drawer.isOpen) { scope.launch { drawer.close() } }
        }
    }

    if (permanent) {
        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = projectKey != null,
                enter = if (Cv.reducedMotion) fadeIn(tween(0)) else slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { -it },
                exit = if (Cv.reducedMotion) fadeOut(tween(0)) else slideOutHorizontally(tween(200, easing = CvMotion.EmphasizedAccelerate)) { -it },
            ) {
                val last = remember { mutableStateOf<ProjectKey?>(null) }
                if (projectKey != null) last.value = projectKey
                last.value?.let { k ->
                    Box(Modifier.width(280.dp).fillMaxHeight()) { ProjectPanel(k, navigator, onNavigated = {}) }
                }
            }
            Box(Modifier.weight(1f)) { content() }
        }
    } else {
        // 프로젝트 밖으로 나가면 패널을 닫는다.
        LaunchedEffect(projectKey == null) { if (projectKey == null) drawer.snapTo(DrawerValue.Closed) }
        ModalNavigationDrawer(
            drawerState = drawer,
            gesturesEnabled = projectKey != null,
            drawerContent = {
                // 서재에서도 패널 틀은 늘 둔다: 폭이 0이 되면 닫힘 위치를 잃어 프로젝트에 들어갈 때 패널이 열린 채 시작한다.
                val last = remember { mutableStateOf<ProjectKey?>(null) }
                if (projectKey != null) last.value = projectKey
                ModalDrawerSheet(
                    drawerContainerColor = Cv.colors.band,
                    drawerContentColor = Cv.colors.onBand,
                    modifier = Modifier.width(300.dp),
                ) {
                    last.value?.let { k -> ProjectPanel(k, navigator, onNavigated = { scope.launch { drawer.close() } }) }
                }
            },
            content = content,
        )
    }
}

@Composable
private fun Screens(stack: List<NavKey>, navigator: Navigator) {
    val reduced = Cv.reducedMotion
    NavDisplay(
        backStack = stack,
        onBack = { navigator.back() },
        transitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (slideInHorizontally(tween(CvMotion.Medium, easing = CvMotion.EmphasizedDecelerate)) { it / 8 } + fadeIn(tween(CvMotion.Medium)))
                .togetherWith(fadeOut(tween(CvMotion.Short)))
        },
        popTransitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else fadeIn(tween(CvMotion.Medium)).togetherWith(
                slideOutHorizontally(tween(200, easing = CvMotion.EmphasizedAccelerate)) { it / 8 } + fadeOut(tween(200))
            )
        },
        predictivePopTransitionSpec = {
            fadeIn(tween(CvMotion.Medium)).togetherWith(slideOutHorizontally(tween(200)) { it / 8 } + fadeOut(tween(200)))
        },
        entryProvider = entryProvider {
            entry<LibraryKey> { LibraryScreen() }
            entry<OverviewKey> { OverviewScreen(it) }
            entry<CategoryKey> { CategoryScreen(it) }
            entry<ArchiveKey> { ArchiveScreen(it) }
            entry<ManuscriptKey> { ManuscriptScreen(it) }
            entry<ChapterKey> { ChapterScreen(it) }
            entry<NodesKey> { NodesScreen(it) }
            entry<WikiKey> { WikiScreen(it) }
            entry<PageKey> { PageScreen(it) }
            entry<SettingsKey> { SettingsScreen() }
            entry<AppIconKey> { AppIconScreen() }
        },
    )
}
