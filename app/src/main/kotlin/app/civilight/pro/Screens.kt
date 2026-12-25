package app.civilight.pro

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.ui.LocalShared
import app.civilight.pro.feature.settings.api.ThemeKey
import app.civilight.pro.feature.settings.api.FontKey
import app.civilight.pro.feature.settings.api.LinkSettingsKey
import app.civilight.pro.feature.settings.api.AboutKey
import app.civilight.pro.feature.settings.api.LicenseKey
import app.civilight.pro.feature.settings.impl.ThemeScreen
import app.civilight.pro.feature.settings.impl.FontScreen
import app.civilight.pro.feature.settings.impl.LinkSettingsScreen
import app.civilight.pro.feature.settings.impl.AboutScreen
import app.civilight.pro.feature.settings.impl.LicenseScreen
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.home.impl.UnreadScreen
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.CategoryKey
import app.civilight.pro.feature.home.api.CoverSettingsKey
import app.civilight.pro.feature.home.api.FavoritesKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.HourglassColorsKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.ProjectFavoritesKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.home.impl.ArchiveScreen
import app.civilight.pro.feature.home.impl.CategoryScreen
import app.civilight.pro.feature.home.impl.CoverSettingsScreen
import app.civilight.pro.feature.home.impl.FavoritesScreen
import app.civilight.pro.feature.home.impl.HiddenScreen
import app.civilight.pro.feature.home.impl.HomeScreen
import app.civilight.pro.feature.home.impl.HourglassColorsScreen
import app.civilight.pro.feature.home.impl.LibraryScreen
import app.civilight.pro.feature.home.impl.NotesScreen
import app.civilight.pro.feature.home.impl.OverviewScreen
import app.civilight.pro.feature.home.impl.ProjectFavoritesScreen
import app.civilight.pro.feature.home.impl.ProjectSettingsScreen
import app.civilight.pro.feature.home.impl.SearchScreen
import app.civilight.pro.feature.home.impl.TrashScreen
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.mindmap.impl.NodesScreen
import app.civilight.pro.feature.mindmap.impl.NoteMapScreen
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.scenario.impl.ChapterScreen
import app.civilight.pro.feature.scenario.impl.ManuscriptScreen
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.EffectsKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.api.TermsKey
import app.civilight.pro.feature.settings.impl.AppIconScreen
import app.civilight.pro.feature.settings.impl.EffectsScreen
import app.civilight.pro.feature.settings.impl.SettingsScreen
import app.civilight.pro.feature.settings.impl.TermsScreen
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import app.civilight.pro.feature.wiki.impl.NoteScreen
import app.civilight.pro.feature.wiki.impl.PagePeek
import app.civilight.pro.feature.wiki.impl.PageScreen
import app.civilight.pro.feature.wiki.impl.WikiScreen

/** 설정 갈래의 화면인지(사이드바에서 「설정」을 고른 채로). */
internal fun isSettings(key: NavKey): Boolean = key == SettingsKey || key == ThemeKey || key == FontKey || key == AppIconKey || key == TermsKey || key == LinkSettingsKey || key == AboutKey || key == LicenseKey || key == EffectsKey || key is TrashKey

/** 접은 화면에서 종이를 옆으로 쓸어 사이드바를 열 수 있는 첫 화면. 관계도는 끌기와 겹치므로 ≡로만. */
internal fun canSwipe(key: NavKey): Boolean = when (key) {
    HomeKey, LibraryKey, HiddenKey, NotesKey, SettingsKey, is OverviewKey, is ManuscriptKey -> true
    is WikiKey -> key.categoryId == null
    else -> false
}

/** 목록-상세의 오른쪽 칸. 기능 모듈끼리 impl을 부르지 않게 앱이 이어 준다. */
internal val DetailPane: @Composable (NavKey) -> Unit = { key ->
    when (key) {
        is PageKey -> PageScreen(key)
        is NoteKey -> NoteScreen(key)
        is NoteMapKey -> NoteMapScreen(key)
        else -> Unit
    }
}

/** 사이드 보기의 속(읽기만). */
@Composable
internal fun PeekContent(key: NavKey) {
    if (key is PageKey) PagePeek(key)
}

/** 관련 없는 화면끼리는 밀지 않고 바꾼다: 앞 화면이 다 빠진 뒤 새 화면. 이어지는 것은 `Modifier.shared`가 맡는다. */
private fun change(reduced: Boolean): ContentTransform = ContentTransform(
    targetContentEnter = if (reduced) fadeIn(tween(0)) else fadeIn(tween(150, delayMillis = 80, easing = LinearEasing)),
    initialContentExit = if (reduced) fadeOut(tween(0)) else fadeOut(tween(90, easing = LinearEasing)),
    sizeTransform = null,
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Screens(stack: List<NavKey>, nav: Navigator) {
    val reduced = Cv.reducedMotion
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalShared provides this) {
            NavDisplay(
                backStack = stack,
                modifier = Modifier.fillMaxSize(),
                onBack = { nav.back() },
                transitionSpec = { change(reduced) },
                popTransitionSpec = { change(reduced) },
                predictivePopTransitionSpec = { fadeIn(tween(150, delayMillis = 60)) togetherWith fadeOut(tween(150)) },
                entryProvider = entryProvider {
                    entry<HomeKey> { HomeScreen() }
                    entry<LibraryKey> { LibraryScreen() }
                    entry<SearchKey> { SearchScreen(it) }
                    entry<HiddenKey> { HiddenScreen() }
                    entry<TrashKey> { TrashScreen(it) }
                    entry<OverviewKey> { OverviewScreen(it) }
                    entry<ProjectSettingsKey> { ProjectSettingsScreen(it) }
                    entry<ArchiveKey> { ArchiveScreen(it) }
                    entry<UnreadKey> { UnreadScreen(it) }
                    entry<ManuscriptKey> { ManuscriptScreen(it) }
                    entry<ChapterKey> { ChapterScreen(it) }
                    entry<NodesKey> { NodesScreen(it) }
                    entry<WikiKey> { WikiScreen(it) }
                    entry<PageKey> { PageScreen(it) }
                    entry<NotesKey> { NotesScreen() }
                    entry<NoteKey> { NoteScreen(it) }
                    entry<NoteMapKey> { NoteMapScreen(it) }
                    entry<SettingsKey> { SettingsScreen() }
                    entry<AppIconKey> { AppIconScreen() }
                    entry<TermsKey> { TermsScreen() }
                    entry<ThemeKey> { ThemeScreen() }
                    entry<FontKey> { FontScreen() }
                    entry<LinkSettingsKey> { LinkSettingsScreen() }
                    entry<AboutKey> { AboutScreen() }
                    entry<LicenseKey> { LicenseScreen() }
                    // 옛 화면(새 화면으로 다 옮기면 지운다)
                    entry<CategoryKey> { CategoryScreen(it) }
                    entry<FavoritesKey> { FavoritesScreen() }
                    entry<ProjectFavoritesKey> { ProjectFavoritesScreen(it) }
                    entry<HourglassColorsKey> { HourglassColorsScreen(it) }
                    entry<CoverSettingsKey> { CoverSettingsScreen(it) }
                    entry<EffectsKey> { EffectsScreen() }
                },
            )
        }
    }
}
