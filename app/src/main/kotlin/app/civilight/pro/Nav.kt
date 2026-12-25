package app.civilight.pro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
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
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.settings.api.AboutKey
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.EffectsKey
import app.civilight.pro.feature.settings.api.FontKey
import app.civilight.pro.feature.settings.api.LicenseKey
import app.civilight.pro.feature.settings.api.LinkSettingsKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.api.TermsKey
import app.civilight.pro.feature.settings.api.ThemeKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** 쌓인 화면을 글로 적는 법. 새 화면 키를 만들면 여기에도 더한다(빠지면 그 자리부터 되살아나지 않는다). */
private val PlaceJson = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(HomeKey::class); subclass(LibraryKey::class); subclass(SearchKey::class); subclass(HiddenKey::class); subclass(TrashKey::class)
            subclass(ArchiveKey::class); subclass(NotesKey::class); subclass(OverviewKey::class); subclass(ProjectSettingsKey::class)
            subclass(CategoryKey::class); subclass(FavoritesKey::class); subclass(ProjectFavoritesKey::class); subclass(CoverSettingsKey::class); subclass(HourglassColorsKey::class)
            subclass(ManuscriptKey::class); subclass(ChapterKey::class); subclass(NodesKey::class); subclass(NoteMapKey::class)
            subclass(WikiKey::class); subclass(PageKey::class); subclass(NoteKey::class)
            subclass(SettingsKey::class); subclass(AppIconKey::class); subclass(TermsKey::class); subclass(EffectsKey::class)
            subclass(ThemeKey::class); subclass(FontKey::class); subclass(LinkSettingsKey::class); subclass(AboutKey::class); subclass(LicenseKey::class)
            subclass(UnreadKey::class)
        }
    }
}

private val KeySerializer = kotlinx.serialization.PolymorphicSerializer(NavKey::class)

private val PlaceSaver = listSaver<SnapshotStateList<NavKey>, String>(
    save = { list -> list.map { k -> runCatching { PlaceJson.encodeToString(KeySerializer, k) }.getOrDefault("") } },
    restore = { saved ->
        // 읽지 못하는 자리가 있으면 그 앞까지만.
        val keys = saved.map { s -> runCatching { PlaceJson.decodeFromString(KeySerializer, s) }.getOrNull() }.takeWhile { it != null }.filterNotNull()
        mutableStateListOf<NavKey>().apply { addAll(keys.ifEmpty { listOf(HomeKey) }) }
    },
)

/** 쌓인 화면. 맨 아래는 늘 메인 홈. 시스템이 앱을 거두었다가 되살려도 있던 자리로 돌아온다. */
@Composable
internal fun rememberPlaces(): SnapshotStateList<NavKey> = rememberSaveable(saver = PlaceSaver) { mutableStateListOf(HomeKey) }

internal class StackNavigator(private val stack: MutableList<NavKey>) : Navigator {
    override val current: NavKey get() = stack.last()

    override fun go(key: NavKey) { if (stack.last() != key) stack.add(key) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun replace(key: NavKey) { if (stack.size > 1) stack[stack.lastIndex] = key else stack.add(key) }
    override fun toHome() = keep(1)
    override fun toLibrary() { keep(1); stack.add(LibraryKey) }

    /**
     * 사이드바의 목적지: 뒤로 가면 늘 그 프로젝트의 홈(프로젝트 밖이면 메인 홈)이 나오게 그 위에 하나만 쌓는다.
     */
    override fun switchTo(key: NavKey) {
        if (key == HomeKey) return toHome()
        val project = (key as? ProjectKey)?.projectId ?: project(stack)
        if (project == null) { keep(1); stack.add(key); return }
        val home = OverviewKey(project)
        val at = stack.indexOfFirst { it is OverviewKey && it.projectId == project }
        if (at >= 0) keep(at + 1)
        else {
            val first = stack.indexOfFirst { it is ProjectKey }
            if (first > 0) keep(first)
            else while (stack.size > 1 && stack.last() != LibraryKey) stack.removeAt(stack.lastIndex)
            stack.add(home)
        }
        if (key is OverviewKey) stack[stack.lastIndex] = key else stack.add(key)
    }

    private fun keep(count: Int) { while (stack.size > count) stack.removeAt(stack.lastIndex) }
}

/** 지금 들어와 있는 프로젝트(설정 · 메모처럼 프로젝트 위에 띄운 화면이어도). */
internal fun project(stack: List<NavKey>): String? = (stack.lastOrNull { it is ProjectKey } as? ProjectKey)?.projectId
